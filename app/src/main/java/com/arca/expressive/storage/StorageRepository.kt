package com.arca.expressive.storage

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import com.arca.expressive.core.ArchiveEntryNative
import com.arca.expressive.core.ArchiveListingResult
import com.arca.expressive.core.NativeArchiveEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class ArchiveContext(
    val archivePath: String,
    val internalPrefix: String = "",
    val format: String = "",
    val password: String? = null,
    val safUri: Uri? = null,
    val allEntries: List<ArchiveEntryNative> = emptyList()
)

@Singleton
class StorageRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    val fileBackend: FileBackend,
    val shizukuBackend: ShizukuBackend,
    val safBackend: SafBackend,
    val fdBridge: FdBridge,
    private val nativeEngine: NativeArchiveEngine
) {
    private val internalRoot: String
        get() = Environment.getExternalStorageDirectory().absolutePath

    fun isRestrictedAndroidSubpath(path: String): Boolean {
        val dataRoot = "$internalRoot/Android/data"
        val obbRoot = "$internalRoot/Android/obb"
        return path == dataRoot || path.startsWith("$dataRoot/") ||
            path == obbRoot || path.startsWith("$obbRoot/")
    }

    fun resolveBackendForPath(path: String, safUri: Uri? = null): BackendKind {
        if (safUri != null) return BackendKind.SAF
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && isRestrictedAndroidSubpath(path)) {
            if (shizukuBackend.status.value.isReady) {
                return BackendKind.SHIZUKU
            }
            return BackendKind.SAF
        }
        val f = File(path)
        if (!f.canRead() && path.startsWith("/")) {
            if (shizukuBackend.status.value.isReady) return BackendKind.SHIZUKU
            return BackendKind.ROOT
        }
        return BackendKind.POSIX
    }

    suspend fun listDirectory(
        path: String,
        safUri: Uri? = null,
        useRootFallback: Boolean = false
    ): List<StorageNode> = withContext(Dispatchers.IO) {
        val backend = resolveBackendForPath(path, safUri)
        when (backend) {
            BackendKind.POSIX -> {
                val list = fileBackend.list(path)
                if (list.isEmpty() && isRestrictedAndroidSubpath(path) && shizukuBackend.status.value.isReady) {
                    shizukuBackend.list(path)
                } else {
                    list
                }
            }
            BackendKind.SHIZUKU -> shizukuBackend.list(path)
            BackendKind.SAF -> safBackend.list(path, safUri)
            BackendKind.ROOT -> {
                if (useRootFallback) listViaRootSu(path) else fileBackend.list(path)
            }
            BackendKind.ARCHIVE_VIRTUAL -> emptyList()
        }
    }

    suspend fun openArchiveContext(
        archivePath: String,
        password: String? = null,
        encoding: String = "UTF-8",
        safUri: Uri? = null
    ): ArchiveListingResult = withContext(Dispatchers.IO) {
        val detachedFd = fdBridge.openDetachedReadFdForPath(archivePath, safUri, shizukuBackend)
        val hintName = File(archivePath).name.ifEmpty { archivePath }
        nativeEngine.listArchiveFd(detachedFd, hintName, password, encoding)
    }

    fun listVirtualArchiveLevel(
        context: ArchiveContext,
        prefix: String
    ): List<StorageNode> {
        val normalizedPrefix = prefix.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        val seenDirs = HashSet<String>()
        val result = ArrayList<StorageNode>()

        for (ent in context.allEntries) {
            val clean = ent.path.replace('\\', '/').trimStart('/')
            if (!clean.startsWith(normalizedPrefix)) continue
            val remainder = clean.removePrefix(normalizedPrefix).trimEnd('/')
            if (remainder.isEmpty()) continue

            val slashIdx = remainder.indexOf('/')
            if (slashIdx >= 0) {
                // Direct child directory inside archive
                val dirName = remainder.substring(0, slashIdx)
                val fullInternal = "$normalizedPrefix$dirName"
                if (seenDirs.add(fullInternal)) {
                    result.add(
                        StorageNode(
                            id = "arc:${context.archivePath}::$fullInternal",
                            name = dirName,
                            path = "${context.archivePath}/$fullInternal",
                            isDirectory = true,
                            size = 0L,
                            lastModifiedMillis = ent.modifiedSeconds * 1000L,
                            backend = BackendKind.ARCHIVE_VIRTUAL,
                            archiveContainerPath = context.archivePath,
                            archiveInternalPath = fullInternal,
                            isEncrypted = ent.isEncrypted
                        )
                    )
                }
            } else {
                // Direct child file or explicit directory entry
                if (ent.isDir) {
                    val fullInternal = "$normalizedPrefix$remainder"
                    if (seenDirs.add(fullInternal)) {
                        result.add(
                            StorageNode(
                                id = "arc:${context.archivePath}::$fullInternal",
                                name = remainder,
                                path = "${context.archivePath}/$fullInternal",
                                isDirectory = true,
                                size = 0L,
                                lastModifiedMillis = ent.modifiedSeconds * 1000L,
                                backend = BackendKind.ARCHIVE_VIRTUAL,
                                archiveContainerPath = context.archivePath,
                                archiveInternalPath = fullInternal,
                                isEncrypted = ent.isEncrypted
                            )
                        )
                    }
                } else {
                    result.add(
                        StorageNode(
                            id = "arc:${context.archivePath}::$clean",
                            name = remainder,
                            path = "${context.archivePath}/$clean",
                            isDirectory = false,
                            size = ent.size,
                            compressedSize = ent.compressedSize,
                            lastModifiedMillis = ent.modifiedSeconds * 1000L,
                            backend = BackendKind.ARCHIVE_VIRTUAL,
                            archiveContainerPath = context.archivePath,
                            archiveInternalPath = clean,
                            isEncrypted = ent.isEncrypted,
                            compressionMethod = ent.method,
                            crc32 = ent.crc32
                        )
                    )
                }
            }
        }
        return result
    }

    suspend fun readArchiveEntryBytes(
        archivePath: String,
        internalPath: String,
        password: String? = null,
        safUri: Uri? = null,
        maxBytes: Int = 4 * 1024 * 1024
    ): ByteArray = withContext(Dispatchers.IO) {
        val fd = fdBridge.openDetachedReadFdForPath(archivePath, safUri, shizukuBackend)
        nativeEngine.readEntryBytesFd(fd, File(archivePath).name, internalPath, password, maxBytes)
    }

    suspend fun createFolder(path: String, parentUri: Uri? = null, name: String? = null): Boolean {
        return when (resolveBackendForPath(path, parentUri)) {
            BackendKind.SHIZUKU -> shizukuBackend.mkdirs(path)
            BackendKind.SAF -> safBackend.mkdirs(path, parentUri, name)
            else -> fileBackend.mkdirs(path)
        }
    }

    suspend fun createFile(path: String, parentUri: Uri? = null, name: String? = null): Boolean {
        return when (resolveBackendForPath(path, parentUri)) {
            BackendKind.SHIZUKU -> shizukuBackend.createFile(path)
            BackendKind.SAF -> safBackend.createFile(path, parentUri, name)
            else -> fileBackend.createFile(path)
        }
    }

    suspend fun deleteNodes(nodes: List<StorageNode>): Boolean {
        var allOk = true
        for (node in nodes) {
            val ok = when (node.backend) {
                BackendKind.SHIZUKU -> shizukuBackend.delete(node)
                BackendKind.SAF -> safBackend.delete(node)
                BackendKind.POSIX -> fileBackend.delete(node)
                BackendKind.ROOT -> deleteViaRootSu(node.path)
                BackendKind.ARCHIVE_VIRTUAL -> false
            }
            if (!ok) allOk = false
        }
        return allOk
    }

    suspend fun renameNode(node: StorageNode, newName: String): Boolean {
        return when (node.backend) {
            BackendKind.SHIZUKU -> shizukuBackend.rename(node, newName)
            BackendKind.SAF -> safBackend.rename(node, newName)
            BackendKind.POSIX -> fileBackend.rename(node, newName)
            BackendKind.ROOT -> renameViaRootSu(node.path, newName)
            BackendKind.ARCHIVE_VIRTUAL -> false
        }
    }

    fun getAvailableStorageLocations(): List<StorageLocation> {
        val locations = mutableListOf<StorageLocation>()
        val internal = Environment.getExternalStorageDirectory()
        val statInternal = runCatching { StatFs(internal.absolutePath) }.getOrNull()
        locations.add(
            StorageLocation(
                id = "internal",
                label = "Internal Storage",
                subtitle = internal.absolutePath,
                path = internal.absolutePath,
                backend = BackendKind.POSIX,
                freeBytes = statInternal?.availableBytes ?: 0L,
                totalBytes = statInternal?.totalBytes ?: 0L
            )
        )

        // Discover SD Cards & USB OTG mounted volumes
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sm != null) {
            sm.storageVolumes.forEachIndexed { idx, vol ->
                val dir = vol.directory
                if (dir != null && dir.absolutePath != internal.absolutePath) {
                    val st = runCatching { StatFs(dir.absolutePath) }.getOrNull()
                    val isRemovable = vol.isRemovable
                    val label = vol.getDescription(context) ?: if (isRemovable) "USB / SD Volume" else "Volume $idx"
                    locations.add(
                        StorageLocation(
                            id = "vol_$idx",
                            label = label,
                            subtitle = dir.absolutePath,
                            path = dir.absolutePath,
                            backend = BackendKind.POSIX,
                            freeBytes = st?.availableBytes ?: 0L,
                            totalBytes = st?.totalBytes ?: 0L
                        )
                    )
                }
            }
        }

        // Privileged Android/data & Android/obb shortcuts
        locations.add(
            StorageLocation(
                id = "android_data",
                label = "Android / data",
                subtitle = "App private data (Shizuku / SAF)",
                path = "${internal.absolutePath}/Android/data",
                backend = BackendKind.SHIZUKU,
                requiresShizuku = true
            )
        )
        locations.add(
            StorageLocation(
                id = "android_obb",
                label = "Android / obb",
                subtitle = "Game expansion files (Shizuku / SAF)",
                path = "${internal.absolutePath}/Android/obb",
                backend = BackendKind.SHIZUKU,
                requiresShizuku = true
            )
        )
        locations.add(
            StorageLocation(
                id = "download",
                label = "Downloads",
                subtitle = "${internal.absolutePath}/Download",
                path = "${internal.absolutePath}/Download",
                backend = BackendKind.POSIX
            )
        )
        locations.add(
            StorageLocation(
                id = "root",
                label = "Root (/)",
                subtitle = "System partition (read-only / su)",
                path = "/",
                backend = BackendKind.ROOT
            )
        )

        return locations
    }

    private fun shQuote(arg: String): String = "'${arg.replace("'", "'\\''")}'"

    private suspend fun listViaRootSu(path: String): List<StorageNode> = withContext(Dispatchers.IO) {
        if ('\u0000' in path) return@withContext emptyList()
        runCatching {
            val proc = ProcessBuilder("su", "-c", "ls -la -- ${shQuote(path)}").start()
            val lines = proc.inputStream.bufferedReader().readLines()
            proc.waitFor()
            lines.drop(1).mapNotNull { line ->
                val parts = line.trim().split(Regex("\\s+"), limit = 8)
                if (parts.size < 8) return@mapNotNull null
                val perms = parts[0]
                val name = parts.last().substringBefore(" -> ")
                if (name == "." || name == "..") return@mapNotNull null
                val isDir = perms.startsWith('d')
                val full = if (path == "/") "/$name" else "$path/$name"
                StorageNode(
                    id = "root:$full",
                    name = name,
                    path = full,
                    isDirectory = isDir,
                    size = parts[4].toLongOrNull() ?: 0L,
                    lastModifiedMillis = 0L,
                    permissions = perms,
                    isSymlink = perms.startsWith('l'),
                    backend = BackendKind.ROOT
                )
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun deleteViaRootSu(path: String): Boolean = withContext(Dispatchers.IO) {
        if ('\u0000' in path || path == "/") return@withContext false
        runCatching {
            ProcessBuilder("su", "-c", "rm -rf -- ${shQuote(path)}").start().waitFor() == 0
        }.getOrDefault(false)
    }

    private suspend fun renameViaRootSu(path: String, newName: String): Boolean =
        withContext(Dispatchers.IO) {
            if ('\u0000' in path || '\u0000' in newName || '/' in newName || newName == "." || newName == "..") {
                return@withContext false
            }
            val parent = File(path).parent ?: return@withContext false
            val target = if (parent == "/") "/$newName" else "$parent/$newName"
            runCatching {
                ProcessBuilder("su", "-c", "mv -- ${shQuote(path)} ${shQuote(target)}").start().waitFor() == 0
            }.getOrDefault(false)
        }
}
