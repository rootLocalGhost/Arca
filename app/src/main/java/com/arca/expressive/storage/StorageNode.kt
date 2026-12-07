package com.arca.expressive.storage

import android.net.Uri
import android.os.ParcelFileDescriptor

enum class BackendKind {
    POSIX,
    SHIZUKU,
    SAF,
    ARCHIVE_VIRTUAL,
    ROOT
}

data class StorageNode(
    val id: String,
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val compressedSize: Long = 0L,
    val lastModifiedMillis: Long,
    val permissions: String = "",
    val isSymlink: Boolean = false,
    val isHidden: Boolean = name.startsWith("."),
    val childCount: Int? = null,
    val backend: BackendKind = BackendKind.POSIX,
    val safUri: Uri? = null,
    val archiveContainerPath: String? = null,
    val archiveInternalPath: String? = null,
    val isEncrypted: Boolean = false,
    val compressionMethod: String? = null,
    val crc32: Long = 0L,
    val apkVersionLabel: String? = null
) {
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()

    val isArchive: Boolean
        get() {
            if (isDirectory) return false
            val lower = name.lowercase()
            return ARCHIVE_MULTI_EXTENSIONS.any { lower.endsWith(it) } ||
                ARCHIVE_EXTENSIONS.contains(extension)
        }

    val isApk: Boolean
        get() = !isDirectory && extension in setOf("apk", "apks", "xapk", "apkm")

    val isImage: Boolean
        get() = !isDirectory && extension in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "avif")

    val isVideo: Boolean
        get() = !isDirectory && extension in setOf("mp4", "mkv", "mov", "webm", "avi", "3gp")

    val isTextOrCode: Boolean
        get() = !isDirectory && extension in setOf(
            "txt", "md", "json", "xml", "yaml", "yml", "toml", "log", "ini", "conf",
            "kt", "java", "rs", "py", "js", "ts", "c", "cpp", "h", "hpp", "sh",
            "gradle", "kts", "properties", "sql", "html", "css", "csv", "svg"
        )

    companion object {
        val ARCHIVE_MULTI_EXTENSIONS = listOf(".tar.gz", ".tar.bz2", ".tar.xz", ".tar.zst")
        val ARCHIVE_EXTENSIONS = setOf(
            "zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz",
            "zst", "tzst", "iso", "cab", "deb", "rpm", "cpio", "apk", "apks",
            "xapk", "apkm", "jar", "aab", "cbz", "cbr"
        )
    }
}

interface StorageBackend {
    val kind: BackendKind
    suspend fun list(dirPath: String, uri: Uri? = null): List<StorageNode>
    suspend fun stat(path: String, uri: Uri? = null): StorageNode?
    suspend fun openPfd(path: String, mode: String, uri: Uri? = null): ParcelFileDescriptor?
    suspend fun mkdirs(path: String, parentUri: Uri? = null, name: String? = null): Boolean
    suspend fun createFile(path: String, parentUri: Uri? = null, name: String? = null): Boolean
    suspend fun delete(node: StorageNode): Boolean
    suspend fun rename(node: StorageNode, newName: String): Boolean
    suspend fun exists(path: String, uri: Uri? = null): Boolean
}

data class StorageLocation(
    val id: String,
    val label: String,
    val subtitle: String,
    val path: String,
    val backend: BackendKind,
    val freeBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val safUri: Uri? = null,
    val requiresShizuku: Boolean = false
)
