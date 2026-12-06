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
        get() = !isDirectory && extension in setOf(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif",
            "svg", "ico", "tiff", "tif", "raw", "dng", "cr2", "nef", "arw"
        )

    val isVideo: Boolean
        get() = !isDirectory && extension in setOf(
            "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v", "flv", "wmv", "ts", "m2ts", "mpeg", "mpg"
        )

    val isAudio: Boolean
        get() = !isDirectory && extension in setOf(
            "mp3", "flac", "wav", "ogg", "opus", "m4a", "aac", "wma", "alac", "aiff", "mid", "midi"
        )

    val isDocument: Boolean
        get() = !isDirectory && extension in setOf(
            "pdf", "epub", "djvu", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "odt", "ods", "odp", "rtf", "cbz", "cbr"
        )

    val isTextOrCode: Boolean
        get() = !isDirectory && extension in setOf(
            "txt", "md", "json", "jsonl", "ndjson", "xml", "yaml", "yml", "toml", "log",
            "ini", "conf", "cfg", "properties", "env", "gitignore", "gitattributes", "editorconfig",
            "kt", "kts", "java", "rs", "py", "pyw", "js", "jsx", "ts", "tsx", "c", "cpp",
            "cc", "h", "hpp", "go", "dart", "swift", "rb", "php", "lua", "zig", "scala",
            "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1", "gradle", "cmake", "makefile",
            "sql", "html", "htm", "css", "scss", "csv", "tsv", "svg", "diff", "patch",
            "proto", "graphql", "tex", "rst", "adoc", "plist", "lock"
        )

    fun mimeType(): String {
        if (isDirectory) return "resource/folder"
        val fromSystem = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        if (!fromSystem.isNullOrBlank()) return fromSystem
        return when (extension) {
            "apk" -> "application/vnd.android.package-archive"
            "zip", "apks", "xapk", "apkm", "cbz" -> "application/zip"
            "7z" -> "application/x-7z-compressed"
            "rar", "cbr" -> "application/vnd.rar"
            "tar" -> "application/x-tar"
            "gz", "tgz" -> "application/gzip"
            "bz2", "tbz2" -> "application/x-bzip2"
            "xz", "txz" -> "application/x-xz"
            "zst", "tzst" -> "application/zstd"
            "iso" -> "application/x-iso9660-image"
            "pdf" -> "application/pdf"
            "epub" -> "application/epub+zip"
            "mkv" -> "video/x-matroska"
            "flac" -> "audio/flac"
            "opus" -> "audio/opus"
            "md", "log", "kt", "kts", "rs", "toml", "yaml", "yml", "ini", "conf", "sh", "py", "ts", "tsx", "jsx", "sql" -> "text/plain"
            "json", "jsonl", "ndjson" -> "application/json"
            else -> "*/*"
        }
    }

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
