package com.arca.expressive.installer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import com.arca.expressive.core.NativeArchiveEngine
import com.arca.expressive.storage.ShizukuBackend
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class ApkMetadata(
    val fileName: String,
    val filePath: String,
    val appLabel: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val sha256Cert: String,
    val permissions: List<String>,
    val isSplitBundle: Boolean,
    val splitEntries: List<String>,
    val icon: Drawable?
)

@Singleton
class ApkInstallerManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val nativeEngine: NativeArchiveEngine,
    private val shizukuBackend: ShizukuBackend
) {
    suspend fun inspect(path: String, fd: Int): ApkMetadata = withContext(Dispatchers.IO) {
        val file = File(path)
        val lower = file.name.lowercase()
        val isSplit = lower.endsWith(".apks") || lower.endsWith(".xapk") || lower.endsWith(".apkm")

        if (!isSplit) {
            return@withContext inspectSingleApk(path)
        }

        // Inspect split bundle by listing entries and extracting base.apk into cache temporarily
        val listing = nativeEngine.listArchiveFd(fd, file.name)
        val apkEntries = listing.entries.filter { it.name.endsWith(".apk", ignoreCase = true) }
        val baseEntry = apkEntries.firstOrNull { it.name.equals("base.apk", ignoreCase = true) }
            ?: apkEntries.firstOrNull()

        val tempDir = File(context.cacheDir, "apk_inspect_${file.name.hashCode()}")
        tempDir.deleteRecursively()
        tempDir.mkdirs()

        var singleMeta = ApkMetadata(
            fileName = file.name,
            filePath = path,
            appLabel = file.nameWithoutExtension,
            packageName = "Split Bundle (${apkEntries.size} APKs)",
            versionName = "-",
            versionCode = 0L,
            minSdk = 0,
            targetSdk = 0,
            sha256Cert = "-",
            permissions = emptyList(),
            isSplitBundle = true,
            splitEntries = apkEntries.map { it.path },
            icon = null
        )

        if (baseEntry != null) {
            try {
                val pfd = runCatching {
                    android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
                }.getOrNull() ?: shizukuBackend.openFileSync(path, "r")
                if (pfd != null) {
                    val bytes = nativeEngine.readEntryBytesFd(pfd.detachFd(), file.name, baseEntry.path, maxBytes = 64 * 1024 * 1024)
                    val tmpBase = File(tempDir, "base.apk")
                    tmpBase.writeBytes(bytes)
                    val parsed = inspectSingleApk(tmpBase.absolutePath)
                    singleMeta = parsed.copy(
                        fileName = file.name,
                        filePath = path,
                        isSplitBundle = true,
                        splitEntries = apkEntries.map { it.path }
                    )
                }
            } finally {
                tempDir.deleteRecursively()
            }
        } else {
            tempDir.deleteRecursively()
        }
        singleMeta
    }

    private fun inspectSingleApk(apkPath: String): ApkMetadata {
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
            else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

        val info: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkPath, flags)
        }

        val appInfo = info?.applicationInfo?.apply {
            sourceDir = apkPath
            publicSourceDir = apkPath
        }
        val label = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: File(apkPath).nameWithoutExtension
        val icon = appInfo?.let { runCatching { pm.getApplicationIcon(it) }.getOrNull() }
        val versionCode = if (info == null) 0L else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

        val certHash = extractSigningSha256(info)
        return ApkMetadata(
            fileName = File(apkPath).name,
            filePath = apkPath,
            appLabel = label,
            packageName = info?.packageName ?: "Unknown",
            versionName = info?.versionName ?: "?",
            versionCode = versionCode,
            minSdk = appInfo?.minSdkVersion ?: 0,
            targetSdk = appInfo?.targetSdkVersion ?: 0,
            sha256Cert = certHash,
            permissions = info?.requestedPermissions?.toList() ?: emptyList(),
            isSplitBundle = false,
            splitEntries = emptyList(),
            icon = icon
        )
    }

    private fun extractSigningSha256(info: PackageInfo?): String {
        if (info == null) return "-"
        val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return "-"
        val digest = MessageDigest.getInstance("SHA-256").digest(sigBytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    suspend fun installPackage(path: String, preferShizuku: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val file = File(path)
            val lower = file.name.lowercase()
            val isSplit = lower.endsWith(".apks") || lower.endsWith(".xapk") || lower.endsWith(".apkm")

            var stageDir: File? = null
            try {
                val apkFiles: List<File> = if (isSplit) {
                    val dir = File(context.cacheDir, "split_install_${System.currentTimeMillis()}").also {
                        it.mkdirs()
                        stageDir = it
                    }
                    val opId = nativeEngine.createOperation()
                    val pfd = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
                    nativeEngine.extractArchiveFd(opId, pfd.detachFd(), file.name, dir.absolutePath)
                    nativeEngine.releaseOperation(opId)
                    dir.walkTopDown().filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }.toList()
                } else {
                    listOf(file)
                }

                if (apkFiles.isEmpty()) return@withContext false

                if (preferShizuku && shizukuBackend.status.value.isReady) {
                    val ok = shizukuBackend.installApkSession(apkFiles.map { it.absolutePath })
                    if (ok) return@withContext true
                }

                // Standard Android PackageInstaller session (supports single + split APKs)
                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                val totalSize = apkFiles.sumOf { it.length() }
                params.setSize(totalSize)

                val sessionId = installer.createSession(params)
                val session = installer.openSession(sessionId)
                try {
                    apkFiles.forEachIndexed { index, apk ->
                        session.openWrite("split_$index.apk", 0, apk.length()).use { out ->
                            apk.inputStream().use { input -> input.copyTo(out, 128 * 1024) }
                            session.fsync(out)
                        }
                    }

                    val callbackIntent = Intent(context, InstallResultReceiver::class.java)
                    val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    } else {
                        PendingIntent.FLAG_UPDATE_CURRENT
                    }
                    val pending = PendingIntent.getBroadcast(context, sessionId, callbackIntent, pendingFlags)
                    session.commit(pending.intentSender)
                } finally {
                    session.close()
                }
                true
            } finally {
                stageDir?.deleteRecursively()
            }
        }
}
