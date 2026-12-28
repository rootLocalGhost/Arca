package com.arca.expressive.storage

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import com.arca.expressive.data.OverwritePolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileBackend @Inject constructor(
    @param:ApplicationContext private val context: Context
) : StorageBackend {

    override val kind: BackendKind = BackendKind.POSIX

    override suspend fun list(dirPath: String, uri: Uri?): List<StorageNode> =
        withContext(Dispatchers.IO) {
            val dir = File(dirPath)
            val files = dir.listFiles() ?: return@withContext emptyList()
            val pm = context.packageManager

            files.map { file ->
                val isDir = file.isDirectory
                val lstat = runCatching { Os.lstat(file.absolutePath) }.getOrNull()
                val isSymlink = lstat != null && OsConstants.S_ISLNK(lstat.st_mode)
                val perms = lstat?.let { formatMode(it.st_mode) }
                    ?: if (isDir) "drwxr-xr-x" else "-rw-r--r--"

                val apkVersion = if (!isDir && file.extension.equals("apk", ignoreCase = true)) {
                    readApkVersionLabel(pm, file.absolutePath)
                } else null

                StorageNode(
                    id = file.absolutePath,
                    name = file.name,
                    path = file.absolutePath,
                    isDirectory = isDir,
                    size = if (isDir) 0L else file.length(),
                    lastModifiedMillis = file.lastModified(),
                    permissions = perms,
                    isSymlink = isSymlink,
                    isHidden = file.name.startsWith("."),
                    childCount = null,
                    backend = BackendKind.POSIX,
                    apkVersionLabel = apkVersion
                )
            }
        }

    override suspend fun stat(path: String, uri: Uri?): StorageNode? =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext null
            val isDir = file.isDirectory
            val perms = runCatching {
                formatMode(Os.lstat(path).st_mode)
            }.getOrDefault("")
            StorageNode(
                id = file.absolutePath,
                name = file.name.ifEmpty { "/" },
                path = file.absolutePath,
                isDirectory = isDir,
                size = if (isDir) 0L else file.length(),
                lastModifiedMillis = file.lastModified(),
                permissions = perms,
                childCount = if (isDir) file.list()?.size else null,
                backend = BackendKind.POSIX
            )
        }

    override suspend fun openPfd(path: String, mode: String, uri: Uri?): ParcelFileDescriptor? =
        withContext(Dispatchers.IO) {
            val flags = when {
                mode.contains("w") -> ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE
                else -> ParcelFileDescriptor.MODE_READ_ONLY
            }
            ParcelFileDescriptor.open(File(path), flags)
        }

    override suspend fun mkdirs(path: String, parentUri: Uri?, name: String?): Boolean =
        withContext(Dispatchers.IO) {
            File(path).mkdirs()
        }

    override suspend fun createFile(path: String, parentUri: Uri?, name: String?): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val f = File(path)
                f.parentFile?.mkdirs()
                f.createNewFile()
            }.getOrDefault(false)
        }

    override suspend fun delete(node: StorageNode): Boolean = withContext(Dispatchers.IO) {
        File(node.path).deleteRecursively()
    }

    override suspend fun rename(node: StorageNode, newName: String): Boolean =
        withContext(Dispatchers.IO) {
            val src = File(node.path)
            val dst = File(src.parentFile, newName)
            src.renameTo(dst)
        }

    override suspend fun exists(path: String, uri: Uri?): Boolean =
        withContext(Dispatchers.IO) {
            File(path).exists()
        }

    suspend fun copyOrMove(
        sources: List<StorageNode>,
        destDir: String,
        move: Boolean,
        bufferSize: Int = 128 * 1024,
        overwritePolicy: OverwritePolicy = OverwritePolicy.OVERWRITE,
        isCancelled: () -> Boolean = { false },
        onProgress: (processed: Long, total: Long, currentName: String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val total = sources.sumOf { computeTotalSize(File(it.path)) }
        var done = 0L
        val buf = ByteArray(bufferSize.coerceIn(64 * 1024, 512 * 1024))

        for (srcNode in sources) {
            if (isCancelled()) return@withContext false
            val srcFile = File(srcNode.path)
            var dstFile = File(destDir, srcFile.name)

            val srcCanon = runCatching { srcFile.canonicalPath }.getOrDefault(srcFile.absolutePath)
            val dstCanon = runCatching { dstFile.canonicalPath }.getOrDefault(dstFile.absolutePath)

            // Guard against copying/moving a folder into itself
            if (srcFile.isDirectory && dstCanon.startsWith("$srcCanon/")) {
                continue
            }

            if (dstFile.exists() || srcCanon == dstCanon) {
                when (overwritePolicy) {
                    OverwritePolicy.SKIP -> {
                        done += computeTotalSize(srcFile)
                        onProgress(done, total, srcFile.name)
                        continue
                    }
                    OverwritePolicy.AUTO_RENAME -> {
                        dstFile = uniqueDestination(File(destDir), srcFile.name, srcFile.isDirectory)
                    }
                    OverwritePolicy.OVERWRITE, OverwritePolicy.ASK -> {
                        if (srcCanon == dstCanon) {
                            if (move) {
                                done += computeTotalSize(srcFile)
                                onProgress(done, total, srcFile.name)
                                continue
                            } else {
                                // Same-directory copy: auto-rename instead of truncating self
                                dstFile = uniqueDestination(File(destDir), srcFile.name, srcFile.isDirectory)
                            }
                        }
                    }
                }
            }

            if (move && !dstFile.exists() && srcFile.renameTo(dstFile)) {
                val sz = computeTotalSize(dstFile)
                done += sz
                onProgress(done, total, srcFile.name)
                continue
            }
            copyRecursive(srcFile, dstFile, buf, overwritePolicy, isCancelled) { delta, name ->
                done += delta
                onProgress(done, total, name)
            }
            if (isCancelled()) return@withContext false
            if (move && srcCanon != dstFile.canonicalPath) {
                srcFile.deleteRecursively()
            }
        }
        true
    }

    private fun uniqueDestination(dir: File, name: String, isDir: Boolean): File {
        val stem = if (isDir || '.' !in name) name else name.substringBeforeLast('.')
        val ext = if (isDir || '.' !in name) "" else ".${name.substringAfterLast('.')}"
        var idx = 1
        while (true) {
            val candidate = File(dir, "$stem ($idx)$ext")
            if (!candidate.exists()) return candidate
            idx++
        }
    }

    private fun copyRecursive(
        src: File,
        dst: File,
        buf: ByteArray,
        overwritePolicy: OverwritePolicy,
        isCancelled: () -> Boolean,
        onBytes: (Long, String) -> Unit
    ) {
        if (isCancelled()) return
        if (src.isDirectory) {
            dst.mkdirs()
            src.listFiles()?.forEach { child ->
                if (isCancelled()) return
                copyRecursive(child, File(dst, child.name), buf, overwritePolicy, isCancelled, onBytes)
            }
        } else {
            var target = dst
            if (target.exists()) {
                when (overwritePolicy) {
                    OverwritePolicy.SKIP -> {
                        onBytes(src.length(), src.name)
                        return
                    }
                    OverwritePolicy.AUTO_RENAME -> {
                        target = uniqueDestination(target.parentFile ?: File("."), target.name, false)
                    }
                    OverwritePolicy.OVERWRITE, OverwritePolicy.ASK -> Unit
                }
            }
            target.parentFile?.mkdirs()
            src.inputStream().use { input ->
                target.outputStream().use { output ->
                    while (!isCancelled()) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        onBytes(n.toLong(), src.name)
                    }
                }
            }
        }
    }

    private fun computeTotalSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(file)
        while (stack.isNotEmpty()) {
            val dir = stack.removeFirst()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    val isSymlink = runCatching {
                        java.nio.file.Files.isSymbolicLink(child.toPath())
                    }.getOrDefault(false)
                    if (!isSymlink) stack.addLast(child)
                } else {
                    total += child.length().coerceAtLeast(0L)
                }
            }
        }
        return total
    }

    private fun readApkVersionLabel(pm: PackageManager, path: String): String? = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, 0)
        } ?: return@runCatching null
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        "v${info.versionName ?: "?"} ($code)"
    }.getOrNull()

    private fun formatMode(mode: Int): String {
        val type = when {
            OsConstants.S_ISDIR(mode) -> 'd'
            OsConstants.S_ISLNK(mode) -> 'l'
            else -> '-'
        }
        val chars = charArrayOf(
            type,
            if ((mode and OsConstants.S_IRUSR) != 0) 'r' else '-',
            if ((mode and OsConstants.S_IWUSR) != 0) 'w' else '-',
            if ((mode and OsConstants.S_IXUSR) != 0) 'x' else '-',
            if ((mode and OsConstants.S_IRGRP) != 0) 'r' else '-',
            if ((mode and OsConstants.S_IWGRP) != 0) 'w' else '-',
            if ((mode and OsConstants.S_IXGRP) != 0) 'x' else '-',
            if ((mode and OsConstants.S_IROTH) != 0) 'r' else '-',
            if ((mode and OsConstants.S_IWOTH) != 0) 'w' else '-',
            if ((mode and OsConstants.S_IXOTH) != 0) 'x' else '-'
        )
        return String(chars)
    }
}
