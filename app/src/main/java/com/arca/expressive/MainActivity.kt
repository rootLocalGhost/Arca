package com.arca.expressive

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arca.expressive.storage.BackendKind
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.strata.PathProtectionPolicy
import com.arca.expressive.ui.browser.BrowserScreen
import com.arca.expressive.ui.model.ActiveSheet
import com.arca.expressive.ui.model.AppRoute
import com.arca.expressive.ui.model.ClipboardMode
import com.arca.expressive.ui.settings.SettingsHubScreen
import com.arca.expressive.ui.sheets.ApkInspectorSheet
import com.arca.expressive.ui.sheets.ArchiveActionSheet
import com.arca.expressive.ui.sheets.BatchRenameSheet
import com.arca.expressive.ui.sheets.ChangelogSheet
import com.arca.expressive.ui.sheets.CreateArchiveSheet
import com.arca.expressive.ui.sheets.ExtractToDialog
import com.arca.expressive.ui.sheets.FileActionSheet
import com.arca.expressive.ui.sheets.FileInfoHashSheet
import com.arca.expressive.ui.sheets.FolderActionSheet
import com.arca.expressive.ui.sheets.ImageActionSheet
import com.arca.expressive.ui.sheets.PasswordPromptDialog
import com.arca.expressive.ui.sheets.QuickJumpSheet
import com.arca.expressive.ui.sheets.StorageSwitcherSheet
import com.arca.expressive.ui.screens.ArcaSplashScreen
import com.arca.expressive.ui.screens.TrashScreen
import com.arca.expressive.ui.strata.StrataScreen
import com.arca.expressive.ui.theme.ArcaTheme
import com.arca.expressive.ui.viewers.AudioPlayerScreen
import com.arca.expressive.ui.viewers.CodeEditorScreen
import com.arca.expressive.ui.viewers.DocxViewerScreen
import com.arca.expressive.ui.viewers.HtmlViewerScreen
import com.arca.expressive.ui.viewers.ImageViewerScreen
import com.arca.expressive.ui.viewers.PdfViewerScreen
import com.arca.expressive.ui.viewers.VideoPlayerScreen
import com.arca.expressive.ui.viewmodel.BrowserViewModel
import com.arca.expressive.ui.viewmodel.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var storageRepository: com.arca.expressive.storage.StorageRepository

    private val browserViewModel: BrowserViewModel by viewModels()
    private var hasStoragePermission by mutableStateOf(false)

    private val legacyPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        checkStoragePermission()
        if (hasStoragePermission) browserViewModel.refreshPane()
    }

    private val manageStorageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        checkStoragePermission()
        if (hasStoragePermission) browserViewModel.refreshPane()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        hideSystemStatusBar()
        checkStoragePermission()
        handleIncomingIntent(intent)

        setContent {
            val settings by browserViewModel.settings.collectAsStateWithLifecycle()
            var showSplash by remember { mutableStateOf(true) }

            ArcaTheme(settings = settings) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (showSplash) {
                        ArcaSplashScreen(
                            animationsEnabled = settings.animationsEnabled,
                            onSplashFinished = { showSplash = false }
                        )
                    } else if (!hasStoragePermission) {
                        StoragePermissionGate(
                            onGrantClick = { requestStoragePermission() },
                            onContinueSaf = { hasStoragePermission = true }
                        )
                    } else {
                        MainAppHost(
                            browserViewModel = browserViewModel,
                            storageRepository = storageRepository,
                            onExit = { finish() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        hideSystemStatusBar()
        checkStoragePermission()
        browserViewModel.refreshShizuku()
        if (hasStoragePermission) {
            browserViewModel.silentRefreshAllPanes()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemStatusBar()
    }

    private fun hideSystemStatusBar() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    private fun checkStoragePermission() {
        hasStoragePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            manageStorageLauncher.launch(intent)
        } else {
            legacyPermLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val dataUri = intent?.data ?: return
        val filePath = if (dataUri.scheme == "file") dataUri.path else null
        val name = filePath?.let { File(it).name } ?: dataUri.lastPathSegment ?: "external_archive"
        val node = StorageNode(
            id = dataUri.toString(),
            name = name,
            path = filePath ?: name,
            isDirectory = false,
            size = filePath?.let { File(it).length() } ?: 0L,
            lastModifiedMillis = System.currentTimeMillis(),
            backend = if (filePath != null) BackendKind.POSIX else BackendKind.SAF,
            safUri = if (filePath == null) dataUri else null
        )
        if (node.isApk) {
            browserViewModel.openApkInspector(node)
        } else {
            when (browserViewModel.settings.value.externalArchiveAction) {
                com.arca.expressive.data.ExternalArchiveAction.OPEN_IN_PLACE -> browserViewModel.openArchiveInPlace(node)
                com.arca.expressive.data.ExternalArchiveAction.SHOW_MENU -> browserViewModel.onNodeClicked(node)
                com.arca.expressive.data.ExternalArchiveAction.EXTRACT_HERE -> browserViewModel.extractHere(node)
                com.arca.expressive.data.ExternalArchiveAction.EXTRACT_SUBFOLDER -> browserViewModel.extractToSubfolder(node)
            }
        }
    }
}

@Composable
private fun MainAppHost(
    browserViewModel: BrowserViewModel,
    storageRepository: com.arca.expressive.storage.StorageRepository,
    onExit: () -> Unit
) {
    val route by browserViewModel.currentRoute.collectAsStateWithLifecycle()
    val sheet by browserViewModel.activeSheet.collectAsStateWithLifecycle()
    val settings by browserViewModel.settings.collectAsStateWithLifecycle()
    val shizukuStatus by browserViewModel.shizukuStatus.collectAsStateWithLifecycle()
    val panes by browserViewModel.panes.collectAsStateWithLifecycle()
    val activePaneIdx by browserViewModel.activePaneIndex.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    var showChangelogOverlay by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(settings.lastSeenVersionCode) {
        if (settings.lastSeenVersionCode > 0 && settings.lastSeenVersionCode < BuildConfig.VERSION_CODE) {
            showChangelogOverlay = true
        } else if (settings.lastSeenVersionCode == 0) {
            // First install: record current version so "What's New" only pops on future updates
            browserViewModel.markVersionSeen(BuildConfig.VERSION_CODE)
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.arca.expressive.installer.InstallResultReceiver.events.collect { outcome ->
            val confirm = outcome.confirmationIntent
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirm) }.onFailure {
                    browserViewModel.showMessage(
                        "Unable to open system installer: ${it.message}",
                        com.arca.expressive.ui.model.StatusPillIcon.ERROR
                    )
                }
            } else {
                browserViewModel.showMessage(
                    outcome.message,
                    if (outcome.success) com.arca.expressive.ui.model.StatusPillIcon.CHECK
                    else com.arca.expressive.ui.model.StatusPillIcon.ERROR
                )
            }
        }
    }

    when (route) {
        AppRoute.BROWSER -> {
            BrowserScreen(
                viewModel = browserViewModel,
                onExitApp = onExit
            )
        }
        AppRoute.SETTINGS -> {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            SettingsHubScreen(
                viewModel = settingsViewModel,
                onBackToBrowser = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
            )
        }
        AppRoute.CODE_EDITOR -> {
            val title by browserViewModel.editorTitle.collectAsStateWithLifecycle()
            val content by browserViewModel.editorContent.collectAsStateWithLifecycle()
            val readOnly by browserViewModel.editorReadOnly.collectAsStateWithLifecycle()
            CodeEditorScreen(
                title = title,
                initialContent = content,
                readOnly = readOnly,
                onSave = { browserViewModel.saveEditorContent(it) },
                onBack = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
            )
        }
        AppRoute.STORAGE_ANALYZER -> {
            val exploreStack by browserViewModel.strataExploreStack.collectAsStateWithLifecycle()
            val analysis by browserViewModel.strataAnalysis.collectAsStateWithLifecycle()
            val reclaimResult by browserViewModel.strataReclaimResult.collectAsStateWithLifecycle()
            val duplicates by browserViewModel.strataDuplicates.collectAsStateWithLifecycle()
            val isExploring by browserViewModel.isStrataExploring.collectAsStateWithLifecycle()
            val isScanningReclaim by browserViewModel.isStrataScanningReclaim.collectAsStateWithLifecycle()
            val isScanningDuplicates by browserViewModel.isStrataScanningDuplicates.collectAsStateWithLifecycle()
            val primaryRoot = Environment.getExternalStorageDirectory().absolutePath
            StrataScreen(
                primaryRoot = primaryRoot,
                exploreStack = exploreStack,
                analysis = analysis,
                reclaimResult = reclaimResult,
                duplicates = duplicates,
                isExploring = isExploring,
                isScanningReclaim = isScanningReclaim,
                isScanningDuplicates = isScanningDuplicates,
                protectedPaths = settings.protectedPaths,
                excludedScanPaths = settings.excludedScanPaths,
                staleDaysThreshold = settings.staleFileDaysThreshold,
                includeProtectedInCleaner = settings.includeProtectedInCleaner,
                onExploreDrillDown = { path -> browserViewModel.exploreStrataPath(path, pushToStack = true) },
                onExplorePopTo = { index -> browserViewModel.popStrataExploreTo(index) },
                onExplorePop = { browserViewModel.popStrataExplorePath() },
                onRefreshExplore = { path -> browserViewModel.exploreStrataPath(path, pushToStack = false) },
                onScanReclaim = { path -> browserViewModel.runStrataReclaimScan(path) },
                onScanDuplicates = { path -> browserViewModel.runStrataDuplicateScan(path) },
                onChangeStaleDays = { days, path -> browserViewModel.updateStrataStaleDays(days, path) },
                onToggleIncludeProtected = { include, path -> browserViewModel.setIncludeProtectedInCleaner(include, path) },
                onExecuteDeletePlan = { plan, path -> browserViewModel.executeStrataDeletePlan(plan, path) },
                onToggleProtectPath = { path -> browserViewModel.toggleProtectedPath(path) },
                onToggleExcludePath = { path -> browserViewModel.toggleExcludedScanPath(path) },
                onOpenInBrowser = { path ->
                    browserViewModel.navigateToPath(path, null, activePaneIdx)
                    browserViewModel.navigateToRoute(AppRoute.BROWSER)
                },
                onBack = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
            )
        }
        AppRoute.IMAGE_VIEWER -> {
            val images by browserViewModel.imageViewerNodes.collectAsStateWithLifecycle()
            val startIdx by browserViewModel.imageViewerIndex.collectAsStateWithLifecycle()
            ImageViewerScreen(
                images = images,
                initialIndex = startIdx,
                onOpenWith = { browserViewModel.openFileWithChooser(it) },
                onShare = { browserViewModel.shareNode(it) },
                onBack = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
            )
        }
        AppRoute.TRASH -> {
            val trashItems by browserViewModel.trashItems.collectAsStateWithLifecycle()
            TrashScreen(
                items = trashItems,
                onRestore = { browserViewModel.restoreTrashItem(it) },
                onDeleteForever = { browserViewModel.deleteTrashForever(it) },
                onEmptyTrash = { browserViewModel.emptyTrash() },
                onBack = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
            )
        }
        AppRoute.PDF_VIEWER -> {
            val node by browserViewModel.activeViewerNode.collectAsStateWithLifecycle()
            node?.let {
                PdfViewerScreen(
                    node = it,
                    onOpenWith = { n -> browserViewModel.openFileWithChooser(n) },
                    onShare = { n -> browserViewModel.shareNode(n) },
                    onBack = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
                )
            } ?: browserViewModel.navigateToRoute(AppRoute.BROWSER)
        }
        AppRoute.DOCX_VIEWER -> {
            val node by browserViewModel.activeViewerNode.collectAsStateWithLifecycle()
            node?.let {
                DocxViewerScreen(
                    node = it,
                    onOpenWith = { n -> browserViewModel.openFileWithChooser(n) },
                    onShare = { n -> browserViewModel.shareNode(n) },
                    onBack = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
                )
            } ?: browserViewModel.navigateToRoute(AppRoute.BROWSER)
        }
        AppRoute.HTML_VIEWER -> {
            val node by browserViewModel.activeViewerNode.collectAsStateWithLifecycle()
            node?.let {
                HtmlViewerScreen(
                    node = it,
                    onViewSource = { n -> browserViewModel.openCodeEditor(n) },
                    onOpenWith = { n -> browserViewModel.openFileWithChooser(n) },
                    onShare = { n -> browserViewModel.shareNode(n) },
                    onBack = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
                )
            } ?: browserViewModel.navigateToRoute(AppRoute.BROWSER)
        }
        AppRoute.AUDIO_PLAYER -> {
            val node by browserViewModel.activeViewerNode.collectAsStateWithLifecycle()
            node?.let {
                AudioPlayerScreen(
                    node = it,
                    onOpenWith = { n -> browserViewModel.openFileWithChooser(n) },
                    onShare = { n -> browserViewModel.shareNode(n) },
                    onBack = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
                )
            } ?: browserViewModel.navigateToRoute(AppRoute.BROWSER)
        }
        AppRoute.VIDEO_PLAYER -> {
            val videos by browserViewModel.videoViewerNodes.collectAsStateWithLifecycle()
            val startIdx by browserViewModel.videoViewerIndex.collectAsStateWithLifecycle()
            VideoPlayerScreen(
                videos = videos,
                initialIndex = startIdx,
                onOpenWith = { n -> browserViewModel.openFileWithChooser(n) },
                onShare = { n -> browserViewModel.shareNode(n) },
                onBack = { browserViewModel.navigateToRoute(AppRoute.BROWSER) }
            )
        }
    }

    when (val s = sheet) {
        is ActiveSheet.FolderActions -> {
            val primaryRoot = Environment.getExternalStorageDirectory().absolutePath
            FolderActionSheet(
                node = s.node,
                isBookmarked = s.node.path in settings.pinnedBookmarks,
                onDismiss = { browserViewModel.dismissSheet() },
                onCompressZip = { browserViewModel.compressNodeQuick(s.node, "zip") },
                onCompress7z = { browserViewModel.compressNodeQuick(s.node, "7z") },
                onCompressCustom = { browserViewModel.openCreateArchiveSheetForNodes(listOf(s.node)) },
                onCopy = {
                    browserViewModel.setClipboard(ClipboardMode.COPY, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onCut = {
                    browserViewModel.setClipboard(ClipboardMode.MOVE, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onDelete = { browserViewModel.deleteSingleNode(s.node) },
                onRename = { browserViewModel.openRenamePrompt(s.node) },
                onInfo = { browserViewModel.openFileInfoSheet(s.node) },
                onToggleFavorite = { browserViewModel.toggleBookmark(s.node.path) },
                isProtectedPath = s.node.path in settings.protectedPaths ||
                    PathProtectionPolicy.isProtected(s.node.path, settings.protectedPaths, primaryRoot),
                isExcludedPath = s.node.path in settings.excludedScanPaths,
                onToggleProtectPath = { path -> browserViewModel.toggleProtectedPath(path) },
                onToggleExcludePath = { path -> browserViewModel.toggleExcludedScanPath(path) }
            )
        }
        is ActiveSheet.ApkActions -> {
            val meta by browserViewModel.apkMetadata.collectAsStateWithLifecycle()
            ApkInspectorSheet(
                node = s.node,
                metadata = meta,
                onInstall = { path ->
                    browserViewModel.dismissSheet()
                    browserViewModel.installApk(path)
                },
                onBrowseArchive = { browserViewModel.openArchiveInPlace(s.node) },
                onExtractHere = { browserViewModel.extractHere(s.node) },
                onExtractSubfolder = { browserViewModel.extractToSubfolder(s.node) },
                onExtractToCustom = { browserViewModel.openExtractToPicker(s.node) },
                onTestIntegrity = { browserViewModel.testArchive(s.node) },
                onCompressZip = { browserViewModel.compressNodeQuick(s.node, "zip") },
                onCompress7z = { browserViewModel.compressNodeQuick(s.node, "7z") },
                onCompressCustom = { browserViewModel.openCreateArchiveSheetForNodes(listOf(s.node)) },
                onCopy = {
                    browserViewModel.setClipboard(ClipboardMode.COPY, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onCut = {
                    browserViewModel.setClipboard(ClipboardMode.MOVE, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onDelete = { browserViewModel.deleteSingleNode(s.node) },
                onRename = { browserViewModel.openRenamePrompt(s.node) },
                onInfo = { browserViewModel.openFileInfoSheet(s.node) },
                onShare = {
                    browserViewModel.dismissSheet()
                    browserViewModel.shareNode(s.node)
                },
                onDismiss = { browserViewModel.dismissSheet() }
            )
        }
        is ActiveSheet.ImageActions -> {
            ImageActionSheet(
                node = s.node,
                onDismiss = { browserViewModel.dismissSheet() },
                onOpen = {
                    browserViewModel.dismissSheet()
                    browserViewModel.openImageViewer(s.node)
                },
                onOpenWith = {
                    browserViewModel.dismissSheet()
                    browserViewModel.openFileWithChooser(s.node)
                },
                onCopy = {
                    browserViewModel.setClipboard(ClipboardMode.COPY, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onCut = {
                    browserViewModel.setClipboard(ClipboardMode.MOVE, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onDelete = { browserViewModel.deleteSingleNode(s.node) },
                onRename = { browserViewModel.openRenamePrompt(s.node) },
                onInfo = { browserViewModel.openFileInfoSheet(s.node) },
                onShare = {
                    browserViewModel.dismissSheet()
                    browserViewModel.shareNode(s.node)
                },
                onCompressZip = { browserViewModel.compressNodeQuick(s.node, "zip") },
                onCompress7z = { browserViewModel.compressNodeQuick(s.node, "7z") },
                onCompressCustom = { browserViewModel.openCreateArchiveSheetForNodes(listOf(s.node)) }
            )
        }
        is ActiveSheet.FileActions -> {
            val primaryRoot = Environment.getExternalStorageDirectory().absolutePath
            FileActionSheet(
                node = s.node,
                isBookmarked = s.node.path in settings.pinnedBookmarks,
                onDismiss = { browserViewModel.dismissSheet() },
                onOpen = {
                    browserViewModel.dismissSheet()
                    if (s.node.isTextOrCode) {
                        browserViewModel.openCodeEditor(s.node)
                    } else {
                        browserViewModel.openFileExternally(s.node)
                    }
                },
                onOpenWith = {
                    browserViewModel.dismissSheet()
                    browserViewModel.openFileWithChooser(s.node)
                },
                onCompressZip = { browserViewModel.compressNodeQuick(s.node, "zip") },
                onCompress7z = { browserViewModel.compressNodeQuick(s.node, "7z") },
                onCompressCustom = { browserViewModel.openCreateArchiveSheetForNodes(listOf(s.node)) },
                onCopy = {
                    browserViewModel.setClipboard(ClipboardMode.COPY, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onCut = {
                    browserViewModel.setClipboard(ClipboardMode.MOVE, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onDelete = { browserViewModel.deleteSingleNode(s.node) },
                onRename = { browserViewModel.openRenamePrompt(s.node) },
                onInfo = { browserViewModel.openFileInfoSheet(s.node) },
                onShare = {
                    browserViewModel.dismissSheet()
                    browserViewModel.shareNode(s.node)
                },
                onToggleFavorite = { browserViewModel.toggleBookmark(s.node.path) },
                isProtectedPath = s.node.path in settings.protectedPaths ||
                    PathProtectionPolicy.isProtected(s.node.path, settings.protectedPaths, primaryRoot),
                isExcludedPath = s.node.path in settings.excludedScanPaths,
                onToggleProtectPath = { path -> browserViewModel.toggleProtectedPath(path) },
                onToggleExcludePath = { path -> browserViewModel.toggleExcludedScanPath(path) }
            )
        }
        is ActiveSheet.ArchiveActions -> {
            ArchiveActionSheet(
                node = s.node,
                storageRepository = storageRepository,
                encoding = settings.zipFilenameEncoding,
                onDismiss = { browserViewModel.dismissSheet() },
                onBrowse = { browserViewModel.openArchiveInPlace(s.node) },
                onExtractHere = { browserViewModel.extractHere(s.node) },
                onExtractSubfolder = { browserViewModel.extractToSubfolder(s.node) },
                onExtractToCustom = {
                    browserViewModel.openExtractToPicker(s.node)
                },
                onTestIntegrity = { browserViewModel.testArchive(s.node) },
                onRecompress = {
                    browserViewModel.dismissSheet()
                    browserViewModel.enqueueJob(
                        com.arca.expressive.service.ArchiveJobSpec.Compress(
                            title = "Re-compressing ${s.node.name}",
                            outputPath = "${s.node.path}.recompressed.7z",
                            sourcePaths = listOf(s.node.path),
                            format = "7z",
                            level = settings.default7zLevel,
                            method = "LZMA2",
                            solid = true,
                            threads = settings.workerThreads
                        )
                    )
                },
                onCopy = {
                    browserViewModel.setClipboard(ClipboardMode.COPY, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onCut = {
                    browserViewModel.setClipboard(ClipboardMode.MOVE, explicitNodes = listOf(s.node))
                    browserViewModel.dismissSheet()
                },
                onDelete = { browserViewModel.deleteSingleNode(s.node) },
                onRename = { browserViewModel.openRenamePrompt(s.node) },
                onInfo = { browserViewModel.openFileInfoSheet(s.node) },
                onShare = {
                    browserViewModel.dismissSheet()
                    browserViewModel.shareNode(s.node)
                }
            )
        }
        is ActiveSheet.CreateArchive -> {
            CreateArchiveSheet(
                sources = s.sources,
                availableItems = s.availableItems,
                destDir = s.destDir,
                settings = settings,
                onDismiss = { browserViewModel.dismissSheet() },
                onCreate = { spec ->
                    browserViewModel.dismissSheet()
                    browserViewModel.clearSelection()
                    browserViewModel.enqueueJob(spec)
                }
            )
        }
        is ActiveSheet.FileInfoAndHash -> {
            val hashResult by browserViewModel.hashResult.collectAsStateWithLifecycle()
            val isComputing by browserViewModel.isComputingHash.collectAsStateWithLifecycle()
            val folderSizeInfo by browserViewModel.folderSizeInfo.collectAsStateWithLifecycle()
            FileInfoHashSheet(
                node = s.node,
                hashResult = hashResult,
                isComputing = isComputing,
                folderSizeInfo = folderSizeInfo,
                onComputeHash = { browserViewModel.computeHashes(s.node) },
                onCopied = { msg -> browserViewModel.showMessage(msg, com.arca.expressive.ui.model.StatusPillIcon.CHECK) },
                onDismiss = { browserViewModel.dismissSheet() }
            )
        }
        is ActiveSheet.BatchRename -> {
            BatchRenameSheet(
                nodes = s.nodes,
                onDismiss = { browserViewModel.dismissSheet() },
                onApply = { renames -> browserViewModel.applyBatchRename(renames) }
            )
        }
        ActiveSheet.StorageSwitcher -> {
            StorageSwitcherSheet(
                locations = browserViewModel.getStorageLocations(),
                bookmarks = settings.pinnedBookmarks,
                shizukuStatus = shizukuStatus,
                onSelectPath = { path -> browserViewModel.navigateToPath(path) },
                onRequestShizuku = { browserViewModel.requestShizukuPermission() },
                onDismiss = { browserViewModel.dismissSheet() }
            )
        }
        ActiveSheet.QuickJump -> {
            val recentPaths by browserViewModel.recentPaths.collectAsStateWithLifecycle()
            val trashItems by browserViewModel.trashItems.collectAsStateWithLifecycle()
            val primaryRoot = Environment.getExternalStorageDirectory().absolutePath
            val curPath = panes.getOrNull(activePaneIdx)?.currentPath ?: primaryRoot
            val isUserProtected = curPath in settings.protectedPaths
            val isSystemProtected = !isUserProtected &&
                PathProtectionPolicy.isProtected(curPath, settings.protectedPaths, primaryRoot)
            QuickJumpSheet(
                currentPath = curPath,
                recentPaths = recentPaths,
                bookmarks = settings.pinnedBookmarks,
                showFavoritesPanel = settings.showFavoritesPanel,
                trashCount = trashItems.size,
                isCurrentProtected = isUserProtected,
                isCurrentSystemProtected = isSystemProtected,
                shizukuReady = shizukuStatus.isReady,
                onSelectPath = { path -> browserViewModel.navigateToPath(path) },
                onToggleBookmark = { path -> browserViewModel.toggleBookmark(path) },
                onToggleProtect = { path -> browserViewModel.toggleProtectedPath(path) },
                onClearRecentPaths = { browserViewModel.clearRecentPaths() },
                onOpenTrash = { browserViewModel.openTrash() },
                onOpenAnalyzer = { browserViewModel.openStrata(activePaneIdx) },
                onOpenSettings = { browserViewModel.navigateToRoute(AppRoute.SETTINGS) },
                onDismiss = { browserViewModel.dismissSheet() }
            )
        }
        is ActiveSheet.PasswordPrompt -> {
            PasswordPromptDialog(
                archiveName = s.archiveNode.name,
                onDismiss = { browserViewModel.dismissSheet() },
                onSubmit = { pwd ->
                    when (s.pendingAction) {
                        "BROWSE" -> browserViewModel.openArchiveInPlace(s.archiveNode, pwd)
                        "EXTRACT_HERE" -> browserViewModel.extractHere(s.archiveNode, pwd)
                        "EXTRACT_SUB" -> browserViewModel.extractToSubfolder(s.archiveNode, pwd)
                        "TEST" -> browserViewModel.testArchive(s.archiveNode, pwd)
                    }
                }
            )
        }
        is ActiveSheet.ExtractToPicker -> {
            val otherPaneDest = panes.getOrElse(if (activePaneIdx == 0) 1 else 0) { panes.first() }.currentPath
            ExtractToDialog(
                archiveNode = s.archiveNode,
                initialDest = panes.getOrNull(activePaneIdx)?.currentPath.orEmpty(),
                otherPaneDest = otherPaneDest,
                onDismiss = { browserViewModel.dismissSheet() },
                onConfirm = { dest, pwd -> browserViewModel.extractToCustomPath(s.archiveNode, dest, pwd) }
            )
        }
        is ActiveSheet.RenamePrompt -> {
            val stemLength = remember(s.node.name) {
                if (s.node.isDirectory) s.node.name.length else s.node.name.substringBeforeLast('.', s.node.name).length
            }
            var textValue by remember(s.node.name) {
                mutableStateOf(
                    TextFieldValue(
                        text = s.node.name,
                        selection = TextRange(0, stemLength)
                    )
                )
            }
            var errorMsg by remember { mutableStateOf<String?>(null) }

            Dialog(onDismissRequest = { browserViewModel.dismissSheet() }) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Rename ${if (s.node.isDirectory) "Folder" else "File"}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = textValue,
                            onValueChange = {
                                textValue = it
                                val t = it.text
                                errorMsg = when {
                                    t.isBlank() -> "Name cannot be empty"
                                    t.contains("/") || t.contains("\\") || t.contains(":") || t.contains("*") || t.contains("?") || t.contains("\"") || t.contains("<") || t.contains(">") || t.contains("|") -> "Invalid character in filename"
                                    else -> null
                                }
                            },
                            label = { Text("New Name") },
                            isError = errorMsg != null,
                            supportingText = errorMsg?.let { err -> { Text(err, color = MaterialTheme.colorScheme.error) } },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { browserViewModel.dismissSheet() }) { Text("Cancel") }
                            Button(
                                onClick = {
                                    val name = textValue.text.trim()
                                    if (name.isNotEmpty() && errorMsg == null) {
                                        browserViewModel.renameNodeSingle(s.node, name)
                                    }
                                },
                                enabled = textValue.text.isNotBlank() && errorMsg == null,
                                shape = RoundedCornerShape(16.dp)
                            ) { Text("Rename") }
                        }
                    }
                }
            }
        }
        is ActiveSheet.DeleteConfirm -> {
            val totalBytes = s.nodes.sumOf { it.size }
            val label = if (s.nodes.size == 1) {
                "\"${s.nodes.first().name}\""
            } else {
                "${s.nodes.size} items (${com.arca.expressive.ui.util.formatBytes(totalBytes)})"
            }
            val canTrash = !s.isInArchive && s.nodes.all { it.backend == BackendKind.POSIX }
            com.arca.expressive.ui.browser.ArcaCustomWarningDialog(
                title = when {
                    s.isInArchive -> "Remove from Archive?"
                    canTrash -> "Move to Recycle Bin?"
                    else -> "Delete Permanently?"
                },
                message = if (canTrash) {
                    "Move $label to the Recycle Bin? You can restore it anytime from Super → Recycle Bin."
                } else {
                    "Are you sure you want to delete $label? This cannot be undone."
                },
                confirmLabel = if (canTrash) "Move to Trash" else "Delete",
                dismissLabel = "Cancel",
                isDestructive = true,
                onConfirm = { browserViewModel.confirmDelete(s.nodes, activePaneIdx, permanent = !canTrash) },
                onDismiss = { browserViewModel.dismissSheet() }
            )
        }
        is ActiveSheet.OverwriteConflict -> {
            Dialog(onDismissRequest = { browserViewModel.dismissSheet() }) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "File Conflict (${s.conflictingNames.size})",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Destination already contains: ${s.conflictingNames.take(3).joinToString(", ")}" +
                                if (s.conflictingNames.size > 3) " and ${s.conflictingNames.size - 3} more." else ".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { browserViewModel.resolveOverwriteConflict(com.arca.expressive.data.OverwritePolicy.AUTO_RENAME, activePaneIdx) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Keep Both (Auto-Rename)") }
                            androidx.compose.material3.FilledTonalButton(
                                onClick = { browserViewModel.resolveOverwriteConflict(com.arca.expressive.data.OverwritePolicy.SKIP, activePaneIdx) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Skip Existing") }
                            TextButton(
                                onClick = { browserViewModel.resolveOverwriteConflict(com.arca.expressive.data.OverwritePolicy.OVERWRITE, activePaneIdx) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Overwrite All", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
        is ActiveSheet.Changelog -> {
            ChangelogSheet(
                latestOnlyInitial = s.latestOnly,
                onDismiss = { browserViewModel.dismissSheet() }
            )
        }
        null -> Unit
    }

    if (showChangelogOverlay) {
        ChangelogSheet(
            latestOnlyInitial = true,
            onDismiss = {
                showChangelogOverlay = false
                browserViewModel.markVersionSeen(BuildConfig.VERSION_CODE)
            }
        )
    }
}

@Composable
private fun StoragePermissionGate(
    onGrantClick: () -> Unit,
    onContinueSaf: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "All Files Access Needed",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Arca streams multi-gigabyte archives directly via zero-copy POSIX file descriptors. Grant All Files Access for full internal storage, SD card, and USB OTG support.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onContinueSaf) {
                        Text("Use SAF Only")
                    }
                    Button(onClick = onGrantClick, shape = RoundedCornerShape(16.dp)) {
                        Text("Grant Access")
                    }
                }
            }
        }
    }
}
