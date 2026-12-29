package com.arca.expressive.ui.model

import android.net.Uri
import com.arca.expressive.data.SortField
import com.arca.expressive.storage.ArchiveContext
import com.arca.expressive.storage.StorageNode

enum class ClipboardMode { COPY, MOVE }
enum class StatusPillIcon { CHECK, DELETE, ARCHIVE, WARNING, ERROR, INFO }

enum class SearchFileType(val label: String) {
    ALL("All"),
    ARCHIVES("Archives"),
    APKS("APKs"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Docs"),
    CODE("Code"),
    FOLDERS("Folders")
}

enum class CleanerGroupKind(val title: String, val subtitle: String, val safeByDefault: Boolean) {
    APP_CACHE("Arca Cache", "Temporary APK inspection & preview cache", true),
    TEMP_JUNK("Temp & Log Files", ".tmp, .log, .bak, Thumbs.db, .DS_Store", true),
    EMPTY_FOLDERS("Empty Folders", "Directories containing no files or subfolders", true),
    OLD_APKS("Installer Packages", "APK, APKS, XAPK & APKM installers", false),
    LARGE_FILES("Large Files (> 50 MB)", "Largest files consuming storage space", false)
}

data class CleanerItem(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val group: CleanerGroupKind
)

data class CleanerScanResult(
    val rootPath: String,
    val items: List<CleanerItem>,
    val appCacheBytes: Long
) {
    val totalReclaimableBytes: Long
        get() = appCacheBytes + items.sumOf { it.sizeBytes }
}

data class StatusPillEvent(
    val id: String = java.util.UUID.randomUUID().toString(),
    val message: String,
    val iconType: StatusPillIcon = StatusPillIcon.INFO,
    val durationMs: Long = 2600L
)

data class ClipboardState(
    val mode: ClipboardMode,
    val items: List<StorageNode>,
    val sourcePath: String
)

data class FolderSizeInfo(
    val totalBytes: Long = 0L,
    val fileCount: Int = 0,
    val folderCount: Int = 0,
    val isCalculating: Boolean = false
)

data class BreadcrumbSegment(
    val label: String,
    val targetPath: String,
    val archiveInternalPrefix: String? = null,
    val isArchiveBoundary: Boolean = false
)

data class PaneState(
    val paneIndex: Int,
    val currentPath: String,
    val safUri: Uri? = null,
    val archiveContext: ArchiveContext? = null,
    val items: List<StorageNode> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val searchQuery: String = "",
    val searchFileType: SearchFileType = SearchFileType.ALL,
    val searchRecursive: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val sortField: SortField = SortField.NAME,
    val sortAscending: Boolean = true,
    val showHidden: Boolean = false,
    val isGrid: Boolean = false
) {
    val isInArchive: Boolean get() = archiveContext != null
    val hasSelection: Boolean get() = selectedIds.isNotEmpty()
    val selectedNodes: List<StorageNode> get() = items.filter { it.id in selectedIds }

    val breadcrumbs: List<BreadcrumbSegment>
        get() {
            val segments = mutableListOf<BreadcrumbSegment>()
            val fsPath = archiveContext?.archivePath ?: currentPath
            val primaryRoot = android.os.Environment.getExternalStorageDirectory().absolutePath

            if (fsPath == primaryRoot || fsPath == "/storage/emulated/0" || fsPath == "/storage/emulated/sdcard") {
                segments.add(
                    BreadcrumbSegment(
                        label = "Internal Storage",
                        targetPath = primaryRoot,
                        archiveInternalPrefix = if (archiveContext != null) "" else null,
                        isArchiveBoundary = archiveContext != null
                    )
                )
            } else if (fsPath.startsWith(primaryRoot)) {
                segments.add(BreadcrumbSegment("Internal Storage", primaryRoot))
                val relPath = fsPath.substring(primaryRoot.length).trimStart('/')
                val parts = relPath.split('/').filter { it.isNotEmpty() }
                var acc = primaryRoot
                for ((idx, part) in parts.withIndex()) {
                    acc += "/$part"
                    val isArc = archiveContext != null && idx == parts.lastIndex
                    segments.add(
                        BreadcrumbSegment(
                            label = part,
                            targetPath = acc,
                            archiveInternalPrefix = if (isArc) "" else null,
                            isArchiveBoundary = isArc
                        )
                    )
                }
            } else if (fsPath.startsWith("/storage/")) {
                val parts = fsPath.trimStart('/').split('/').filter { it.isNotEmpty() }
                if (parts.size >= 2) {
                    val volPath = "/${parts[0]}/${parts[1]}"
                    val volLabel = if (parts[1] == "emulated") "Internal Storage" else "SD Card (${parts[1]})"
                    segments.add(BreadcrumbSegment(volLabel, volPath))
                    var acc = volPath
                    for ((idx, part) in parts.drop(2).withIndex()) {
                        acc += "/$part"
                        val isArc = archiveContext != null && idx == parts.drop(2).lastIndex
                        segments.add(
                            BreadcrumbSegment(
                                label = part,
                                targetPath = acc,
                                archiveInternalPrefix = if (isArc) "" else null,
                                isArchiveBoundary = isArc
                            )
                        )
                    }
                } else {
                    segments.add(BreadcrumbSegment(fsPath, fsPath))
                }
            } else {
                val parts = fsPath.trimStart('/').split('/').filter { it.isNotEmpty() }
                var acc = ""
                for ((idx, part) in parts.withIndex()) {
                    acc += "/$part"
                    val isArc = archiveContext != null && idx == parts.lastIndex
                    segments.add(
                        BreadcrumbSegment(
                            label = part,
                            targetPath = acc,
                            archiveInternalPrefix = if (isArc) "" else null,
                            isArchiveBoundary = isArc
                        )
                    )
                }
            }

            val internal = archiveContext?.internalPrefix?.trim('/') ?: ""
            if (internal.isNotEmpty() && archiveContext != null) {
                var acc = ""
                for (part in internal.split('/').filter { it.isNotEmpty() }) {
                    acc = if (acc.isEmpty()) part else "$acc/$part"
                    segments.add(
                        BreadcrumbSegment(
                            label = part,
                            targetPath = archiveContext.archivePath,
                            archiveInternalPrefix = acc
                        )
                    )
                }
            }
            return segments
        }
}

sealed interface ActiveSheet {
    data class FolderActions(val node: StorageNode) : ActiveSheet
    data class ArchiveActions(val node: StorageNode) : ActiveSheet
    data class CreateArchive(
        val sources: List<StorageNode>,
        val availableItems: List<StorageNode>,
        val destDir: String
    ) : ActiveSheet
    data class FileInfoAndHash(val node: StorageNode) : ActiveSheet
    data class ApkActions(val node: StorageNode) : ActiveSheet
    data class ImageActions(val node: StorageNode) : ActiveSheet
    data class FileActions(val node: StorageNode) : ActiveSheet
    data class BatchRename(val nodes: List<StorageNode>) : ActiveSheet
    data object StorageSwitcher : ActiveSheet
    data object QuickJump : ActiveSheet
    data class Changelog(val latestOnly: Boolean = false) : ActiveSheet
    data class PasswordPrompt(
        val archiveNode: StorageNode,
        val pendingAction: String // "BROWSE", "EXTRACT_HERE", "EXTRACT_SUB", "TEST"
    ) : ActiveSheet
    data class ExtractToPicker(val archiveNode: StorageNode) : ActiveSheet
    data class RenamePrompt(val node: StorageNode) : ActiveSheet
    data class DeleteConfirm(val nodes: List<StorageNode>, val isInArchive: Boolean = false) : ActiveSheet
    data class OverwriteConflict(
        val pendingSources: List<StorageNode>,
        val destDir: String,
        val move: Boolean,
        val conflictingNames: List<String>
    ) : ActiveSheet
}

enum class AppRoute {
    BROWSER,
    SETTINGS,
    CODE_EDITOR,
    STORAGE_ANALYZER,
    IMAGE_VIEWER,
    TRASH,
    PDF_VIEWER,
    DOCX_VIEWER,
    HTML_VIEWER,
    AUDIO_PLAYER,
    VIDEO_PLAYER
}
