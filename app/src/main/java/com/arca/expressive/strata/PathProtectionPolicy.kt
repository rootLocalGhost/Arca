package com.arca.expressive.strata

object PathProtectionPolicy {

    val CRITICAL_FOLDER_NAMES: Set<String> = setOf(
        "DCIM",
        "Pictures",
        "Documents",
        "Music",
        "Movies",
        "Recordings",
        "Audiobooks",
        "Podcasts",
        "Alarms",
        "Ringtones",
        "Notifications",
        ".arca_trash"
    )

    private val CRITICAL_FOLDER_NAMES_LOWER: Set<String> =
        CRITICAL_FOLDER_NAMES.map { it.lowercase() }.toSet()

    private val SYSTEM_ROOTS: Set<String> = setOf(
        "/",
        "/system",
        "/vendor",
        "/data",
        "/storage",
        "/storage/emulated",
        "/storage/emulated/0",
        "/storage/emulated/sdcard",
        "/proc",
        "/sys",
        "/dev",
        "/etc",
        "/mnt",
        "/apex",
        "/product",
        "/odm"
    )

    val PERSONAL_MEDIA_AND_DOC_EXTENSIONS: Set<String> = setOf(
        // Documents & books
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "odt", "ods", "odp", "rtf", "epub", "txt", "md",
        // Personal images & RAW
        "jpg", "jpeg", "png", "heic", "heif", "webp", "raw", "dng",
        // Personal video
        "mp4", "mov", "mkv",
        // Personal audio
        "mp3", "flac", "wav", "m4a"
    )

    fun normalizePath(path: String): String {
        if (path.isEmpty()) return ""
        val forward = path.replace('\\', '/')
        val collapsed = StringBuilder(forward.length)
        var prevSlash = false
        for (ch in forward) {
            if (ch == '/') {
                if (!prevSlash) {
                    collapsed.append('/')
                    prevSlash = true
                }
            } else {
                collapsed.append(ch)
                prevSlash = false
            }
        }
        if (collapsed.length > 1 && collapsed[collapsed.length - 1] == '/') {
            collapsed.setLength(collapsed.length - 1)
        }
        return collapsed.toString()
    }

    fun isOrDescendantOf(path: String, root: String): Boolean {
        val normPath = normalizePath(path)
        val normRoot = normalizePath(root)
        if (normPath.isEmpty() || normRoot.isEmpty()) return false
        if (normRoot == "/") return normPath.startsWith("/")
        return normPath == normRoot || normPath.startsWith("$normRoot/")
    }

    fun isProtected(
        path: String,
        userProtectedPaths: Set<String> = emptySet(),
        primaryRoot: String = ""
    ): Boolean {
        val normPath = normalizePath(path)
        if (normPath.isEmpty()) return false

        // System roots and well-known primary root paths
        if (normPath in SYSTEM_ROOTS) return true

        // .arca_trash anywhere in hierarchy is protected from secondary cleanup/deletion
        if (hasPathSegment(normPath, ".arca_trash")) return true

        // Primary root itself and direct critical subdirectories under primaryRoot
        val normPrimary = normalizePath(primaryRoot)
        if (normPrimary.isNotEmpty()) {
            if (normPath == normPrimary) return true
            val prefix = if (normPrimary == "/") "/" else "$normPrimary/"
            if (normPath.startsWith(prefix)) {
                val rel = normPath.substring(prefix.length)
                val topSeg = rel.substringBefore('/').lowercase()
                if (topSeg in CRITICAL_FOLDER_NAMES_LOWER) return true
            }
        }

        // Standard Android primary / removable storage critical folders even when primaryRoot is omitted
        if (normPath.startsWith("/storage/")) {
            val parts = normPath.split('/').filter { it.isNotEmpty() }
            // e.g. /storage/emulated/0/<Critical>/... -> parts = ["storage", "emulated", "0", "<Critical>", ...]
            if (parts.size >= 4 && parts[1] == "emulated") {
                if (parts[3].lowercase() in CRITICAL_FOLDER_NAMES_LOWER) return true
            } else if (parts.size >= 3 && parts[1] != "emulated") {
                // e.g. /storage/ABCD-1234/<Critical>/...
                if (parts[2].lowercase() in CRITICAL_FOLDER_NAMES_LOWER) return true
            }
        }

        // User-configured protected paths (exact or descendant)
        for (protectedRoot in userProtectedPaths) {
            if (isOrDescendantOf(normPath, protectedRoot)) return true
        }

        return false
    }

    fun isExcluded(
        path: String,
        excludedScanPaths: Set<String> = emptySet()
    ): Boolean {
        val normPath = normalizePath(path)
        if (normPath.isEmpty()) return false
        if (hasPathSegment(normPath, ".arca_trash")) return true
        for (excludedRoot in excludedScanPaths) {
            if (isOrDescendantOf(normPath, excludedRoot)) return true
        }
        return false
    }

    fun isPersonalMediaOrDocument(pathOrName: String): Boolean {
        val norm = normalizePath(pathOrName)
        if (norm.isEmpty()) return false
        val name = norm.substringAfterLast('/')
        if (name.isEmpty() || '.' !in name) return false
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext.isNotEmpty() && ext in PERSONAL_MEDIA_AND_DOC_EXTENSIONS
    }

    private fun hasPathSegment(normPath: String, targetLower: String): Boolean {
        var start = 0
        val len = normPath.length
        while (start < len) {
            val slash = normPath.indexOf('/', start)
            val end = if (slash < 0) len else slash
            if (end > start && normPath.substring(start, end).equals(targetLower, ignoreCase = true)) {
                return true
            }
            if (slash < 0) break
            start = slash + 1
        }
        return false
    }
}
