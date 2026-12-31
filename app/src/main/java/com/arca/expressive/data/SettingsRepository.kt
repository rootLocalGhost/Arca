package com.arca.expressive.data

import android.content.Context
import android.os.Environment
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "arca_prefs")

enum class ContrastLevel { STANDARD, MEDIUM, HIGH }
enum class ListDensity { COMPACT, COMFORTABLE, SPACIOUS }
enum class OverwritePolicy { ASK, OVERWRITE, SKIP, AUTO_RENAME }
enum class BackBehavior { UP_DIRECTORY, SWITCH_TAB, CONFIRM_EXIT }
enum class ArchiveTapBehavior { OPEN_IN_PLACE, SHOW_MENU, EXTRACT_HERE }
enum class SortField { NAME, SIZE, DATE, EXTENSION, TYPE }
enum class FolderStyle { ROUNDED_TONAL, CLASSIC_OUTLINED, EXPRESSIVE_PILL }
enum class SearchBarPosition { TOP, BOTTOM }

data class AppSettings(
    // General
    val homeFolder: String = Environment.getExternalStorageDirectory().absolutePath,
    val archiveTapBehavior: ArchiveTapBehavior = ArchiveTapBehavior.SHOW_MENU,
    val overwritePolicy: OverwritePolicy = OverwritePolicy.ASK,
    val backBehavior: BackBehavior = BackBehavior.UP_DIRECTORY,
    val confirmAbort: Boolean = true,
    val deleteAfterCompressionDefault: Boolean = false,

    // Appearance (M3 Expressive — Signature Arca Lime by default)
    val dynamicColor: Boolean = false,
    val seedColorArgb: Long = 0xFFB8F229L,
    val contrastLevel: ContrastLevel = ContrastLevel.STANDARD,
    val darkModeOverride: Int = 0, // 0=System, 1=Light, 2=Dark, 3=Black (AMOLED)
    val folderStyle: FolderStyle = FolderStyle.ROUNDED_TONAL,
    val folderTintArgb: Long = 0xFFB8F229L,
    val matchThemeFolderColor: Boolean = true,
    val listDensity: ListDensity = ListDensity.COMFORTABLE,
    val showThumbnails: Boolean = true,
    val showApkIcons: Boolean = true,
    val animationsEnabled: Boolean = true,

    // File List
    val defaultSortField: SortField = SortField.NAME,
    val sortAscending: Boolean = true,
    val foldersFirst: Boolean = true,
    val showParentRow: Boolean = false,
    val showHiddenFiles: Boolean = false,
    val showSizeMeta: Boolean = true,
    val showDateMeta: Boolean = true,
    val showTimeMeta: Boolean = false,
    val showPermissionsMeta: Boolean = false,
    val gridLayout: Boolean = false,

    // Archive Engine & Performance
    val directStreamThresholdMb: Int = 32,
    val default7zLevel: Int = 5,
    val defaultZipLevel: Int = 5,
    val zipFilenameEncoding: String = "UTF-8",
    val workerThreads: Int = 4,
    val ioBufferSizeKb: Int = 128,

    // Privileged Access
    val shizukuBridgeEnabled: Boolean = true,
    val rootFallbackEnabled: Boolean = false,
    val allowRootTraversal: Boolean = false,

    // Interface & Navigation
    val showFullSystemPaths: Boolean = false,
    val bottomNavigationPill: Boolean = true,
    val twoTabLayout: Boolean = false,
    val searchBarPosition: SearchBarPosition = SearchBarPosition.TOP,

    // Bookmarks
    val pinnedBookmarks: Set<String> = emptySet(),

    // Search Pre-Indexing
    val searchIndexEnabled: Boolean = true,

    // Strata & Safeguards
    val protectedPaths: Set<String> = emptySet(),
    val excludedScanPaths: Set<String> = emptySet(),
    val staleFileDaysThreshold: Int = 90,
    val includeProtectedInCleaner: Boolean = false,

    // App Version Tracking (for in-app What's New sheet)
    val lastSeenVersionCode: Int = 0
)

@Singleton
class SettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private object Keys {
        val HOME_FOLDER = stringPreferencesKey("home_folder")
        val ARCHIVE_TAP = stringPreferencesKey("archive_tap")
        val OVERWRITE_POLICY = stringPreferencesKey("overwrite_policy")
        val BACK_BEHAVIOR = stringPreferencesKey("back_behavior")
        val CONFIRM_ABORT = booleanPreferencesKey("confirm_abort")
        val DELETE_AFTER_COMP = booleanPreferencesKey("delete_after_comp")

        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SEED_COLOR = longPreferencesKey("seed_color")
        val CONTRAST_LEVEL = stringPreferencesKey("contrast_level")
        val DARK_MODE = intPreferencesKey("dark_mode")
        val FOLDER_STYLE = stringPreferencesKey("folder_style")
        val FOLDER_TINT = longPreferencesKey("folder_tint")
        val MATCH_THEME_FOLDER_COLOR = booleanPreferencesKey("match_theme_folder_color")
        val LIST_DENSITY = stringPreferencesKey("list_density")
        val SHOW_THUMBNAILS = booleanPreferencesKey("show_thumbnails")
        val SHOW_APK_ICONS = booleanPreferencesKey("show_apk_icons")

        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ASC = booleanPreferencesKey("sort_asc")
        val FOLDERS_FIRST = booleanPreferencesKey("folders_first")
        val SHOW_PARENT = booleanPreferencesKey("show_parent")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val SHOW_SIZE = booleanPreferencesKey("show_size")
        val SHOW_DATE = booleanPreferencesKey("show_date")
        val SHOW_TIME = booleanPreferencesKey("show_time")
        val SHOW_PERMS = booleanPreferencesKey("show_perms")
        val GRID_LAYOUT = booleanPreferencesKey("grid_layout")

        val STREAM_THRESHOLD_MB = intPreferencesKey("stream_threshold_mb")
        val DEFAULT_7Z_LEVEL = intPreferencesKey("default_7z_level")
        val DEFAULT_ZIP_LEVEL = intPreferencesKey("default_zip_level")
        val ZIP_ENCODING = stringPreferencesKey("zip_encoding")
        val WORKER_THREADS = intPreferencesKey("worker_threads")
        val IO_BUFFER_KB = intPreferencesKey("io_buffer_kb")

        val SHIZUKU_ENABLED = booleanPreferencesKey("shizuku_enabled")
        val ROOT_FALLBACK = booleanPreferencesKey("root_fallback")
        val ALLOW_ROOT_TRAVERSAL = booleanPreferencesKey("allow_root_traversal")
        val SHOW_FULL_PATHS = booleanPreferencesKey("show_full_paths")
        val BOTTOM_NAV_PILL = booleanPreferencesKey("bottom_nav_pill")
        val TWO_TAB_LAYOUT = booleanPreferencesKey("two_tab_layout")
        val SEARCH_BAR_POS = stringPreferencesKey("search_bar_pos")
        val BOOKMARKS = stringSetPreferencesKey("bookmarks")
        val SEARCH_INDEX_ENABLED = booleanPreferencesKey("search_index_enabled")
        val PROTECTED_PATHS = stringSetPreferencesKey("protected_paths")
        val EXCLUDED_SCAN_PATHS = stringSetPreferencesKey("excluded_scan_paths")
        val STALE_FILE_DAYS_THRESHOLD = intPreferencesKey("stale_file_days_threshold")
        val INCLUDE_PROTECTED_IN_CLEANER = booleanPreferencesKey("include_protected_in_cleaner")
        val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
    }

    private fun decodeSettings(prefs: Preferences): AppSettings = AppSettings(
        homeFolder = prefs[Keys.HOME_FOLDER] ?: Environment.getExternalStorageDirectory().absolutePath,
        archiveTapBehavior = prefs[Keys.ARCHIVE_TAP]?.let { runCatching { ArchiveTapBehavior.valueOf(it) }.getOrNull() } ?: ArchiveTapBehavior.SHOW_MENU,
        overwritePolicy = prefs[Keys.OVERWRITE_POLICY]?.let { runCatching { OverwritePolicy.valueOf(it) }.getOrNull() } ?: OverwritePolicy.ASK,
        backBehavior = prefs[Keys.BACK_BEHAVIOR]?.let { runCatching { BackBehavior.valueOf(it) }.getOrNull() } ?: BackBehavior.UP_DIRECTORY,
        confirmAbort = prefs[Keys.CONFIRM_ABORT] ?: true,
        deleteAfterCompressionDefault = prefs[Keys.DELETE_AFTER_COMP] ?: false,

        dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
        seedColorArgb = prefs[Keys.SEED_COLOR] ?: 0xFFB8F229L,
        contrastLevel = prefs[Keys.CONTRAST_LEVEL]?.let { runCatching { ContrastLevel.valueOf(it) }.getOrNull() } ?: ContrastLevel.STANDARD,
        darkModeOverride = prefs[Keys.DARK_MODE] ?: 0,
        folderStyle = prefs[Keys.FOLDER_STYLE]?.let { runCatching { FolderStyle.valueOf(it) }.getOrNull() } ?: FolderStyle.ROUNDED_TONAL,
        folderTintArgb = prefs[Keys.FOLDER_TINT] ?: 0xFFB8F229L,
        matchThemeFolderColor = prefs[Keys.MATCH_THEME_FOLDER_COLOR] ?: true,
        listDensity = prefs[Keys.LIST_DENSITY]?.let { runCatching { ListDensity.valueOf(it) }.getOrNull() } ?: ListDensity.COMFORTABLE,
        showThumbnails = prefs[Keys.SHOW_THUMBNAILS] ?: true,
        showApkIcons = prefs[Keys.SHOW_APK_ICONS] ?: true,
        animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,

        defaultSortField = prefs[Keys.SORT_FIELD]?.let { runCatching { SortField.valueOf(it) }.getOrNull() } ?: SortField.NAME,
        sortAscending = prefs[Keys.SORT_ASC] ?: true,
        foldersFirst = prefs[Keys.FOLDERS_FIRST] ?: true,
        showParentRow = prefs[Keys.SHOW_PARENT] ?: false,
        showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
        showSizeMeta = prefs[Keys.SHOW_SIZE] ?: true,
        showDateMeta = prefs[Keys.SHOW_DATE] ?: true,
        showTimeMeta = prefs[Keys.SHOW_TIME] ?: false,
        showPermissionsMeta = prefs[Keys.SHOW_PERMS] ?: false,
        gridLayout = prefs[Keys.GRID_LAYOUT] ?: false,

        directStreamThresholdMb = prefs[Keys.STREAM_THRESHOLD_MB] ?: 32,
        default7zLevel = prefs[Keys.DEFAULT_7Z_LEVEL] ?: 5,
        defaultZipLevel = prefs[Keys.DEFAULT_ZIP_LEVEL] ?: 5,
        zipFilenameEncoding = prefs[Keys.ZIP_ENCODING] ?: "UTF-8",
        workerThreads = prefs[Keys.WORKER_THREADS] ?: 4,
        ioBufferSizeKb = prefs[Keys.IO_BUFFER_KB] ?: 128,

        shizukuBridgeEnabled = prefs[Keys.SHIZUKU_ENABLED] ?: true,
        rootFallbackEnabled = prefs[Keys.ROOT_FALLBACK] ?: false,
        allowRootTraversal = prefs[Keys.ALLOW_ROOT_TRAVERSAL] ?: false,
        showFullSystemPaths = prefs[Keys.SHOW_FULL_PATHS] ?: false,
        bottomNavigationPill = prefs[Keys.BOTTOM_NAV_PILL] ?: true,
        twoTabLayout = prefs[Keys.TWO_TAB_LAYOUT] ?: false,
        searchBarPosition = prefs[Keys.SEARCH_BAR_POS]?.let { runCatching { SearchBarPosition.valueOf(it) }.getOrNull() } ?: SearchBarPosition.TOP,
        pinnedBookmarks = prefs[Keys.BOOKMARKS] ?: emptySet(),
        searchIndexEnabled = prefs[Keys.SEARCH_INDEX_ENABLED] ?: true,
        protectedPaths = prefs[Keys.PROTECTED_PATHS] ?: emptySet(),
        excludedScanPaths = prefs[Keys.EXCLUDED_SCAN_PATHS] ?: emptySet(),
        staleFileDaysThreshold = (prefs[Keys.STALE_FILE_DAYS_THRESHOLD] ?: 90).coerceIn(1, 3650),
        includeProtectedInCleaner = prefs[Keys.INCLUDE_PROTECTED_IN_CLEANER] ?: false,
        lastSeenVersionCode = prefs[Keys.LAST_SEEN_VERSION_CODE] ?: 0
    )

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs -> decodeSettings(prefs) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = decodeSettings(prefs)
            val updated = transform(current)
            prefs[Keys.HOME_FOLDER] = updated.homeFolder
            prefs[Keys.ARCHIVE_TAP] = updated.archiveTapBehavior.name
            prefs[Keys.OVERWRITE_POLICY] = updated.overwritePolicy.name
            prefs[Keys.BACK_BEHAVIOR] = updated.backBehavior.name
            prefs[Keys.CONFIRM_ABORT] = updated.confirmAbort
            prefs[Keys.DELETE_AFTER_COMP] = updated.deleteAfterCompressionDefault
            prefs[Keys.DYNAMIC_COLOR] = updated.dynamicColor
            prefs[Keys.SEED_COLOR] = updated.seedColorArgb
            prefs[Keys.CONTRAST_LEVEL] = updated.contrastLevel.name
            prefs[Keys.DARK_MODE] = updated.darkModeOverride
            prefs[Keys.FOLDER_STYLE] = updated.folderStyle.name
            prefs[Keys.FOLDER_TINT] = updated.folderTintArgb
            prefs[Keys.MATCH_THEME_FOLDER_COLOR] = updated.matchThemeFolderColor
            prefs[Keys.LIST_DENSITY] = updated.listDensity.name
            prefs[Keys.SHOW_THUMBNAILS] = updated.showThumbnails
            prefs[Keys.SHOW_APK_ICONS] = updated.showApkIcons
            prefs[Keys.ANIMATIONS_ENABLED] = updated.animationsEnabled
            prefs[Keys.SORT_FIELD] = updated.defaultSortField.name
            prefs[Keys.SORT_ASC] = updated.sortAscending
            prefs[Keys.FOLDERS_FIRST] = updated.foldersFirst
            prefs[Keys.SHOW_PARENT] = updated.showParentRow
            prefs[Keys.SHOW_HIDDEN] = updated.showHiddenFiles
            prefs[Keys.SHOW_SIZE] = updated.showSizeMeta
            prefs[Keys.SHOW_DATE] = updated.showDateMeta
            prefs[Keys.SHOW_TIME] = updated.showTimeMeta
            prefs[Keys.SHOW_PERMS] = updated.showPermissionsMeta
            prefs[Keys.GRID_LAYOUT] = updated.gridLayout
            prefs[Keys.STREAM_THRESHOLD_MB] = updated.directStreamThresholdMb
            prefs[Keys.DEFAULT_7Z_LEVEL] = updated.default7zLevel
            prefs[Keys.DEFAULT_ZIP_LEVEL] = updated.defaultZipLevel
            prefs[Keys.ZIP_ENCODING] = updated.zipFilenameEncoding
            prefs[Keys.WORKER_THREADS] = updated.workerThreads
            prefs[Keys.IO_BUFFER_KB] = updated.ioBufferSizeKb
            prefs[Keys.SHIZUKU_ENABLED] = updated.shizukuBridgeEnabled
            prefs[Keys.ROOT_FALLBACK] = updated.rootFallbackEnabled
            prefs[Keys.ALLOW_ROOT_TRAVERSAL] = updated.allowRootTraversal
            prefs[Keys.SHOW_FULL_PATHS] = updated.showFullSystemPaths
            prefs[Keys.BOTTOM_NAV_PILL] = updated.bottomNavigationPill
            prefs[Keys.TWO_TAB_LAYOUT] = updated.twoTabLayout
            prefs[Keys.SEARCH_BAR_POS] = updated.searchBarPosition.name
            prefs[Keys.BOOKMARKS] = updated.pinnedBookmarks
            prefs[Keys.SEARCH_INDEX_ENABLED] = updated.searchIndexEnabled
            prefs[Keys.PROTECTED_PATHS] = updated.protectedPaths
            prefs[Keys.EXCLUDED_SCAN_PATHS] = updated.excludedScanPaths
            prefs[Keys.STALE_FILE_DAYS_THRESHOLD] = updated.staleFileDaysThreshold.coerceIn(1, 3650)
            prefs[Keys.INCLUDE_PROTECTED_IN_CLEANER] = updated.includeProtectedInCleaner
            prefs[Keys.LAST_SEEN_VERSION_CODE] = updated.lastSeenVersionCode
        }
    }

    suspend fun toggleBookmark(path: String) {
        update { cur ->
            val next = if (path in cur.pinnedBookmarks) cur.pinnedBookmarks - path else cur.pinnedBookmarks + path
            cur.copy(pinnedBookmarks = next)
        }
    }

    suspend fun addProtectedPath(path: String) {
        val normalized = path.trim()
        if (normalized.isEmpty()) return
        update { cur -> cur.copy(protectedPaths = cur.protectedPaths + normalized) }
    }

    suspend fun removeProtectedPath(path: String) {
        update { cur -> cur.copy(protectedPaths = cur.protectedPaths - path) }
    }

    suspend fun toggleProtectedPath(path: String) {
        val normalized = path.trim()
        if (normalized.isEmpty()) return
        update { cur ->
            val next = if (normalized in cur.protectedPaths) cur.protectedPaths - normalized else cur.protectedPaths + normalized
            cur.copy(protectedPaths = next)
        }
    }

    suspend fun addExcludedScanPath(path: String) {
        val normalized = path.trim()
        if (normalized.isEmpty()) return
        update { cur -> cur.copy(excludedScanPaths = cur.excludedScanPaths + normalized) }
    }

    suspend fun removeExcludedScanPath(path: String) {
        update { cur -> cur.copy(excludedScanPaths = cur.excludedScanPaths - path) }
    }

    suspend fun toggleExcludedScanPath(path: String) {
        val normalized = path.trim()
        if (normalized.isEmpty()) return
        update { cur ->
            val next = if (normalized in cur.excludedScanPaths) cur.excludedScanPaths - normalized else cur.excludedScanPaths + normalized
            cur.copy(excludedScanPaths = next)
        }
    }

    suspend fun setStaleFileDaysThreshold(days: Int) {
        val clamped = days.coerceIn(1, 3650)
        update { cur -> cur.copy(staleFileDaysThreshold = clamped) }
    }

    suspend fun setIncludeProtectedInCleaner(include: Boolean) {
        update { cur -> cur.copy(includeProtectedInCleaner = include) }
    }

    suspend fun setSearchIndexEnabled(enabled: Boolean) {
        update { cur -> cur.copy(searchIndexEnabled = enabled) }
    }
}
