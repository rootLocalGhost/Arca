package com.arca.expressive.strata

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.arca.expressive.storage.BackendKind
import com.arca.expressive.storage.StorageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidApkClassifier @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ApkClassifier {

    private val ageFallback = DefaultApkClassifier(staleApkDays = STALE_APK_DAYS)

    override fun classify(apkFile: File, nowMillis: Long): ApkInspectionInfo {
        if (!apkFile.exists() || !apkFile.isFile) {
            return ApkInspectionInfo(ApkClassification.UNKNOWN, "Installer package")
        }
        if (!apkFile.extension.equals("apk", ignoreCase = true)) {
            return ageFallback.classify(apkFile, nowMillis)
        }

        val pm = context.packageManager
        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
        }.getOrNull() ?: return ageFallback.classify(apkFile, nowMillis)

        val pkgName = archiveInfo.packageName.ifBlank { return ageFallback.classify(apkFile, nowMillis) }
        val apkVersionCode = extractVersionCode(archiveInfo)
        val apkVersionName = archiveInfo.versionName

        val installedInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkgName, 0)
            }
        }.getOrNull()

        if (installedInfo != null) {
            val installedCode = extractVersionCode(installedInfo)
            val installedLabel = installedInfo.versionName ?: installedCode.toString()
            return if (apkVersionCode <= installedCode) {
                ApkInspectionInfo(
                    classification = ApkClassification.ALREADY_INSTALLED_SAME_OR_OLDER,
                    reason = "Installed ($installedLabel) is same or newer",
                    packageName = pkgName,
                    versionName = apkVersionName,
                    versionCode = apkVersionCode
                )
            } else {
                ApkInspectionInfo(
                    classification = ApkClassification.UNINSTALLED_OR_NEWER,
                    reason = "Newer than installed ($installedLabel)",
                    packageName = pkgName,
                    versionName = apkVersionName,
                    versionCode = apkVersionCode
                )
            }
        }

        val ageMs = nowMillis - apkFile.lastModified()
        val staleThresholdMs = STALE_APK_DAYS * 24L * 3600L * 1000L
        return if (apkFile.lastModified() > 0L && ageMs >= staleThresholdMs) {
            ApkInspectionInfo(
                classification = ApkClassification.STALE_AGE,
                reason = "Not installed • older than $STALE_APK_DAYS days",
                packageName = pkgName,
                versionName = apkVersionName,
                versionCode = apkVersionCode
            )
        } else {
            ApkInspectionInfo(
                classification = ApkClassification.UNINSTALLED_OR_NEWER,
                reason = "Not currently installed",
                packageName = pkgName,
                versionName = apkVersionName,
                versionCode = apkVersionCode
            )
        }
    }

    private fun extractVersionCode(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    companion object {
        private const val STALE_APK_DAYS = 30
    }
}

@Singleton
class AndroidInstalledPackageProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val storageRepository: StorageRepository
) : InstalledPackageProvider {

    override fun getInstalledPackages(): Set<String> {
        val pm = context.packageManager
        val packages = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }
        }.getOrDefault(emptyList())
        return packages.mapNotNull { it.packageName }.toSet()
    }

    override suspend fun listPackageDirs(parentDir: String): List<StrataLeftoverCandidate> =
        withContext(Dispatchers.IO) {
            val backend = storageRepository.resolveBackendForPath(parentDir)
            if (backend == BackendKind.SHIZUKU) {
                if (!storageRepository.shizukuBackend.status.value.isReady) {
                    return@withContext emptyList()
                }
                val nodes = runCatching { storageRepository.shizukuBackend.list(parentDir) }
                    .getOrDefault(emptyList())
                val results = ArrayList<StrataLeftoverCandidate>(nodes.size)
                for (node in nodes) {
                    currentCoroutineContext().ensureActive()
                    if (!node.isDirectory || node.isSymlink) continue
                    val size = computeDirSizeBoundedShizuku(node.path).coerceAtLeast(node.size)
                    results.add(
                        StrataLeftoverCandidate(
                            path = node.path,
                            packageName = node.name,
                            sizeBytes = size,
                            lastModifiedMillis = node.lastModifiedMillis,
                            requiresDirectRemoval = true
                        )
                    )
                }
                return@withContext results
            }

            if (backend == BackendKind.SAF) {
                return@withContext emptyList()
            }

            val dir = File(parentDir)
            val posixChildren = if (dir.exists() && dir.isDirectory && dir.canRead()) {
                dir.listFiles()?.toList()
            } else {
                null
            }

            if (!posixChildren.isNullOrEmpty()) {
                val results = ArrayList<StrataLeftoverCandidate>(posixChildren.size)
                for (child in posixChildren) {
                    currentCoroutineContext().ensureActive()
                    val isSym = runCatching { Files.isSymbolicLink(child.toPath()) }.getOrDefault(false)
                    if (isSym || !child.isDirectory) continue
                    val size = computeDirSizeBoundedPosix(child)
                    results.add(
                        StrataLeftoverCandidate(
                            path = child.absolutePath,
                            packageName = child.name,
                            sizeBytes = size,
                            lastModifiedMillis = child.lastModified(),
                            requiresDirectRemoval = false
                        )
                    )
                }
                return@withContext results
            }

            emptyList()
        }

    private suspend fun computeDirSizeBoundedPosix(root: File, maxEntries: Int = 4000): Long {
        var total = 0L
        var visitedCount = 0
        val visitedCanon = HashSet<String>()
        visitedCanon.add(runCatching { root.canonicalPath }.getOrDefault(root.absolutePath))
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        while (stack.isNotEmpty() && visitedCount < maxEntries) {
            currentCoroutineContext().ensureActive()
            val current = stack.removeFirst()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (visitedCount >= maxEntries) break
                visitedCount++
                val isSym = runCatching { Files.isSymbolicLink(child.toPath()) }.getOrDefault(false)
                if (isSym) continue
                if (child.isDirectory) {
                    val canon = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                    if (visitedCanon.add(canon)) {
                        stack.addLast(child)
                    }
                } else {
                    total += child.length().coerceAtLeast(0L)
                }
            }
        }
        return total
    }

    private suspend fun computeDirSizeBoundedShizuku(rootPath: String, maxDirs: Int = 32): Long {
        var total = 0L
        var dirsVisited = 0
        val queue = ArrayDeque<String>()
        queue.addLast(rootPath)
        while (queue.isNotEmpty() && dirsVisited < maxDirs) {
            currentCoroutineContext().ensureActive()
            val dir = queue.removeFirst()
            dirsVisited++
            val children = runCatching { storageRepository.shizukuBackend.list(dir) }
                .getOrDefault(emptyList())
            for (child in children) {
                if (child.isSymlink) continue
                if (child.isDirectory) {
                    if (dirsVisited + queue.size < maxDirs) {
                        queue.addLast(child.path)
                    }
                } else {
                    total += child.size.coerceAtLeast(0L)
                }
            }
        }
        return total
    }
}

@Singleton
class AndroidAppCacheProvider @Inject constructor(
    @param:ApplicationContext private val context: Context
) : AppCacheProvider {

    override suspend fun measureCacheBytes(): Long = withContext(Dispatchers.IO) {
        val cacheRoot = context.cacheDir ?: return@withContext 0L
        if (!cacheRoot.exists()) return@withContext 0L
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(cacheRoot)
        while (stack.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val dir = stack.removeFirst()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                val isSym = runCatching { Files.isSymbolicLink(child.toPath()) }.getOrDefault(false)
                if (isSym) continue
                if (child.isDirectory) {
                    stack.addLast(child)
                } else {
                    total += child.length().coerceAtLeast(0L)
                }
            }
        }
        total
    }

    override suspend fun clearCache(): Int = withContext(Dispatchers.IO) {
        val cacheRoot = context.cacheDir ?: return@withContext 0
        val children = cacheRoot.listFiles() ?: return@withContext 0
        var cleared = 0
        for (child in children) {
            currentCoroutineContext().ensureActive()
            if (deleteSafely(child)) {
                cleared++
            }
        }
        cleared
    }

    private fun deleteSafely(file: File): Boolean {
        val isSym = runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)
        if (isSym) {
            return runCatching { Files.deleteIfExists(file.toPath()) }.getOrDefault(file.delete())
        }
        if (!file.exists()) return true
        if (file.isDirectory) {
            val children = file.listFiles() ?: return false
            for (child in children) {
                if (!deleteSafely(child)) return false
            }
        }
        return file.delete()
    }
}
