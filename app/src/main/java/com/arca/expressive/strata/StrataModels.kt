package com.arca.expressive.strata

import java.io.File

data class StrataDrillItem(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val fileCount: Long,
    val dirCount: Long,
    val lastModifiedMillis: Long = 0L
)

data class StrataFolderAnalysis(
    val currentPath: String,
    val totalBytes: Long,
    val fileCount: Long,
    val dirCount: Long,
    val archivesBytes: Long,
    val mediaBytes: Long,
    val apksBytes: Long,
    val documentsBytes: Long,
    val codeBytes: Long,
    val otherBytes: Long,
    val immediateChildren: List<StrataDrillItem>,
    val largestFiles: List<StrataDrillItem>,
    val largestFolders: List<StrataDrillItem>
)

enum class StrataReclaimCategory(
    val title: String,
    val subtitle: String,
    val safeByDefault: Boolean
) {
    APP_CACHE("Arca Cache", "Temporary APK inspection & preview cache", true),
    EMPTY_FOLDERS("Empty Folders", "Topmost recursively-empty directories", true),
    TEMP_JUNK("Temp & Log Files", ".tmp, .log, .bak, Thumbs.db, .DS_Store", true),
    STALE_APKS("Stale & Installer APKs", "APK, APKS, XAPK & APKM installers", false),
    APP_LEFTOVERS("Uninstalled App Leftovers", "Orphaned Android/data & Android/obb folders", false),
    STALE_FILES("Old & Unused Files", "Untouched files older than threshold", false),
    LARGE_FILES("Large Files (> 50 MB)", "Largest files consuming storage space", false)
}

enum class ApkClassification {
    ALREADY_INSTALLED_SAME_OR_OLDER,
    UNINSTALLED_OR_NEWER,
    STALE_AGE,
    UNKNOWN
}

data class ApkInspectionInfo(
    val classification: ApkClassification,
    val reason: String,
    val packageName: String? = null,
    val versionName: String? = null,
    val versionCode: Long? = null
)

interface ApkClassifier {
    fun classify(apkFile: File, nowMillis: Long): ApkInspectionInfo
}

class DefaultApkClassifier(
    private val staleApkDays: Int = 30
) : ApkClassifier {
    override fun classify(apkFile: File, nowMillis: Long): ApkInspectionInfo {
        val modified = apkFile.lastModified()
        val thresholdMs = staleApkDays.coerceAtLeast(1) * 24L * 3600L * 1000L
        return if (modified > 0L && nowMillis - modified >= thresholdMs) {
            ApkInspectionInfo(
                classification = ApkClassification.STALE_AGE,
                reason = "Older than $staleApkDays days"
            )
        } else {
            ApkInspectionInfo(
                classification = ApkClassification.UNKNOWN,
                reason = "Installer package"
            )
        }
    }
}

data class StrataLeftoverCandidate(
    val path: String,
    val packageName: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val requiresDirectRemoval: Boolean = false
)

interface InstalledPackageProvider {
    fun getInstalledPackages(): Set<String>
    suspend fun listPackageDirs(parentDir: String): List<StrataLeftoverCandidate>
}

interface AppCacheProvider {
    suspend fun measureCacheBytes(): Long
    suspend fun clearCache(): Int
}

data class StrataReclaimItem(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val lastModifiedMillis: Long,
    val category: StrataReclaimCategory,
    val reason: String = "",
    val isProtected: Boolean = false,
    val isAutoSelected: Boolean = false,
    val requiresDirectRemoval: Boolean = false
)

data class StrataReclaimResult(
    val rootPath: String,
    val items: List<StrataReclaimItem>,
    val appCacheBytes: Long,
    val staleDaysThreshold: Int
) {
    val totalReclaimableBytes: Long
        get() = appCacheBytes + items.sumOf { it.sizeBytes }
}

data class StrataDuplicateEntry(
    val path: String,
    val name: String,
    val parentPath: String,
    val lastModifiedMillis: Long,
    val isProtected: Boolean
)

data class StrataDuplicateGroup(
    val sha256: String,
    val fileSize: Long,
    val entries: List<StrataDuplicateEntry>
) {
    val reclaimableBytes: Long
        get() = if (entries.size > 1) fileSize * (entries.size - 1) else 0L

    val paths: List<String>
        get() = entries.map { it.path }
}

enum class DuplicateKeepStrategy(val label: String) {
    KEEP_NEWEST("Keep Newest"),
    KEEP_OLDEST("Keep Oldest"),
    KEEP_SHORTEST_PATH("Keep Shortest Path"),
    KEEP_IN_PRIMARY_FOLDER("Keep in Primary Folder")
}

object DuplicateKeepHelper {

    private val DEFAULT_PRIMARY_FOLDER_NAMES = setOf(
        "dcim", "pictures", "documents", "music", "movies", "recordings", "download"
    )

    fun selectForDeletion(
        groups: List<StrataDuplicateGroup>,
        strategy: DuplicateKeepStrategy,
        userProtectedPaths: Set<String> = emptySet(),
        primaryRoot: String = "",
        primaryFolders: Set<String> = emptySet()
    ): Set<String> {
        val selected = LinkedHashSet<String>()
        val normalizedPrimaryFolders = primaryFolders
            .map { PathProtectionPolicy.normalizePath(it) }
            .filter { it.isNotEmpty() }
            .toSet()

        for (group in groups) {
            if (group.entries.size <= 1) continue

            val keeper = pickKeeper(
                entries = group.entries,
                strategy = strategy,
                userProtectedPaths = userProtectedPaths,
                primaryRoot = primaryRoot,
                normalizedPrimaryFolders = normalizedPrimaryFolders
            )

            for (entry in group.entries) {
                if (entry.path == keeper.path) continue
                val protectedEntry = entry.isProtected ||
                    PathProtectionPolicy.isProtected(
                        path = entry.path,
                        userProtectedPaths = userProtectedPaths,
                        primaryRoot = primaryRoot
                    )
                if (!protectedEntry) {
                    selected.add(entry.path)
                }
            }
        }
        return selected
    }

    private fun pickKeeper(
        entries: List<StrataDuplicateEntry>,
        strategy: DuplicateKeepStrategy,
        userProtectedPaths: Set<String>,
        primaryRoot: String,
        normalizedPrimaryFolders: Set<String>
    ): StrataDuplicateEntry {
        val comparator = when (strategy) {
            DuplicateKeepStrategy.KEEP_NEWEST -> compareByDescending<StrataDuplicateEntry> { it.lastModifiedMillis }
                .thenBy { it.path.length }
                .thenBy { it.path }

            DuplicateKeepStrategy.KEEP_OLDEST -> compareBy<StrataDuplicateEntry> { it.lastModifiedMillis }
                .thenBy { it.path.length }
                .thenBy { it.path }

            DuplicateKeepStrategy.KEEP_SHORTEST_PATH -> compareBy<StrataDuplicateEntry> { it.path.length }
                .thenByDescending { it.lastModifiedMillis }
                .thenBy { it.path }

            DuplicateKeepStrategy.KEEP_IN_PRIMARY_FOLDER -> compareByDescending<StrataDuplicateEntry> { entry ->
                isInPrimaryFolder(
                    entry = entry,
                    userProtectedPaths = userProtectedPaths,
                    primaryRoot = primaryRoot,
                    normalizedPrimaryFolders = normalizedPrimaryFolders
                )
            }
                .thenByDescending { it.lastModifiedMillis }
                .thenBy { it.path.length }
                .thenBy { it.path }
        }
        return entries.sortedWith(comparator).first()
    }

    private fun isInPrimaryFolder(
        entry: StrataDuplicateEntry,
        userProtectedPaths: Set<String>,
        primaryRoot: String,
        normalizedPrimaryFolders: Set<String>
    ): Boolean {
        if (entry.isProtected || PathProtectionPolicy.isProtected(entry.path, userProtectedPaths, primaryRoot)) {
            return true
        }
        val normPath = PathProtectionPolicy.normalizePath(entry.path)
        for (pf in normalizedPrimaryFolders) {
            if (PathProtectionPolicy.isOrDescendantOf(normPath, pf)) {
                return true
            }
        }
        val normPrimary = PathProtectionPolicy.normalizePath(primaryRoot)
        if (normPrimary.isNotEmpty()) {
            val prefix = if (normPrimary == "/") "/" else "$normPrimary/"
            if (normPath.startsWith(prefix)) {
                val topSeg = normPath.substring(prefix.length).substringBefore('/').lowercase()
                if (topSeg in DEFAULT_PRIMARY_FOLDER_NAMES) return true
            }
        }
        return false
    }
}

data class StrataDeleteTarget(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val categoryLabel: String,
    val isProtected: Boolean = false,
    val requiresDirectRemoval: Boolean = false
)

data class StrataDeletePlan(
    val items: List<StrataDeleteTarget>,
    val clearAppCache: Boolean = false,
    val deletePermanently: Boolean = false,
    val appCacheBytes: Long = 0L
) {
    val totalCount: Int
        get() = items.size + if (clearAppCache) 1 else 0

    val totalBytes: Long
        get() = items.sumOf { it.sizeBytes } + if (clearAppCache) appCacheBytes else 0L
}
