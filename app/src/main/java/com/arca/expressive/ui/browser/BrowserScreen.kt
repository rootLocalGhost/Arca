package com.arca.expressive.ui.browser

import android.content.ClipDescription
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SubdirectoryArrowLeft
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arca.expressive.data.AppSettings
import com.arca.expressive.data.BackBehavior
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.ui.model.AppRoute
import com.arca.expressive.ui.model.ClipboardMode
import com.arca.expressive.ui.model.PaneState
import com.arca.expressive.ui.model.SearchFileType
import com.arca.expressive.ui.model.StatusPillIcon
import com.arca.expressive.ui.viewmodel.BrowserViewModel
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    onExitApp: () -> Unit
) {
    val panes by viewModel.panes.collectAsStateWithLifecycle()
    val activePaneIdx by viewModel.activePaneIndex.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val opState by viewModel.operationState.collectAsStateWithLifecycle()
    val indexStats by viewModel.searchIndexStats.collectAsStateWithLifecycle()
    val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
    var showOpMenu by remember { mutableStateOf(false) }
    val statusPill by viewModel.statusPill.collectAsStateWithLifecycle()
    val isPullRefreshing by viewModel.isPullRefreshing.collectAsStateWithLifecycle()

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val isTwoTab = settings.twoTabLayout
    val isDualPane = isTwoTab && currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(600)

    var searchActiveByPane by remember { mutableStateOf(mapOf(0 to false, 1 to false)) }
    val searchActive = searchActiveByPane[activePaneIdx] == true
    var newItemDialogType by remember { mutableStateOf<String?>(null) } // "FOLDER" or "FILE"
    var newItemName by remember { mutableStateOf("") }
    var confirmExitDialog by remember { mutableStateOf(false) }

    val activePane = panes.getOrElse(activePaneIdx) { panes.first() }
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = activePaneIdx, pageCount = { 2 })

    LaunchedEffect(pagerState.currentPage) {
        if (!isDualPane) {
            viewModel.setActivePane(pagerState.currentPage)
        }
    }

    LaunchedEffect(activePaneIdx) {
        if (!isDualPane && pagerState.currentPage != activePaneIdx) {
            pagerState.animateScrollToPage(activePaneIdx)
        }
    }

    // Auto-close search when navigating to a new folder on the active pane
    LaunchedEffect(activePaneIdx, activePane.currentPath, activePane.archiveContext?.internalPrefix) {
        if (searchActiveByPane[activePaneIdx] == true &&
            activePane.searchQuery.isEmpty() &&
            activePane.searchFileType == SearchFileType.ALL
        ) {
            searchActiveByPane = searchActiveByPane + (activePaneIdx to false)
        }
    }

    BackHandler {
        when {
            activePane.hasSelection -> viewModel.clearSelection(activePaneIdx)
            searchActive -> {
                searchActiveByPane = searchActiveByPane + (activePaneIdx to false)
                viewModel.clearSearch(activePaneIdx)
            }
            viewModel.navigateUp(activePaneIdx) -> Unit
            settings.backBehavior == BackBehavior.SWITCH_TAB && !isDualPane -> {
                val other = if (activePaneIdx == 0) 1 else 0
                scope.launch { pagerState.animateScrollToPage(other) }
            }
            settings.backBehavior == BackBehavior.CONFIRM_EXIT -> {
                confirmExitDialog = true
            }
            else -> onExitApp()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            val primaryRoot = Environment.getExternalStorageDirectory().absolutePath
            val isAtInternalRoot = !activePane.isInArchive &&
                (activePane.currentPath == primaryRoot ||
                    activePane.currentPath == "/storage/emulated/0" ||
                    activePane.currentPath == "/storage/emulated/sdcard")
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
                TopAppBar(
                    title = {
                        val titleText = if (activePane.isInArchive) {
                            File(activePane.archiveContext?.archivePath.orEmpty()).name
                        } else if (isAtInternalRoot) {
                            "Internal Storage"
                        } else {
                            File(activePane.currentPath).name.ifEmpty { "Internal Storage" }
                        }
                        Text(
                            text = titleText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        if (!isAtInternalRoot) {
                            IconButton(onClick = { viewModel.navigateUp(activePaneIdx) }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    actions = {
                        val titleTint = when (settings.toolbarTintMode) {
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY -> MaterialTheme.colorScheme.onPrimary
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY_CONTAINER -> MaterialTheme.colorScheme.onPrimaryContainer
                            com.arca.expressive.data.ToolbarTintMode.SURFACE -> MaterialTheme.colorScheme.primary
                        }
                        when {
                            opState.isRunning -> {
                                val pct = (opState.progressFraction.coerceIn(0f, 1f) * 100f).toInt()
                                Box(modifier = Modifier.padding(end = 12.dp)) {
                                    Surface(
                                        onClick = { showOpMenu = true },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (opState.progressFraction > 0f && opState.progressFraction < 1f) {
                                                CircularProgressIndicator(
                                                    progress = { opState.progressFraction.coerceIn(0f, 1f) },
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            } else {
                                                CircularProgressIndicator(
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Text(
                                                text = if (opState.isPaused) "Paused" else if (pct > 0) "$pct%" else "Working",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showOpMenu,
                                        onDismissRequest = { showOpMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(opState.title.ifBlank { "Operation in progress" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            onClick = {},
                                            enabled = false
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (opState.isPaused) "Resume" else "Pause") },
                                            onClick = {
                                                showOpMenu = false
                                                viewModel.toggleOperationPause()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Cancel", color = MaterialTheme.colorScheme.error) },
                                            onClick = {
                                                showOpMenu = false
                                                viewModel.cancelOperation()
                                            }
                                        )
                                    }
                                }
                            }
                            indexStats.isIndexing -> {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.padding(end = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "Indexing",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                            isAtInternalRoot -> {
                                Text(
                                    text = "Arca",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = titleTint,
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = when (settings.toolbarTintMode) {
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY_CONTAINER -> MaterialTheme.colorScheme.primaryContainer
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY -> MaterialTheme.colorScheme.primary
                            com.arca.expressive.data.ToolbarTintMode.SURFACE -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        scrolledContainerColor = when (settings.toolbarTintMode) {
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY_CONTAINER -> MaterialTheme.colorScheme.primaryContainer
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY -> MaterialTheme.colorScheme.primary
                            com.arca.expressive.data.ToolbarTintMode.SURFACE -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        titleContentColor = when (settings.toolbarTintMode) {
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY_CONTAINER -> MaterialTheme.colorScheme.onPrimaryContainer
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY -> MaterialTheme.colorScheme.onPrimary
                            com.arca.expressive.data.ToolbarTintMode.SURFACE -> MaterialTheme.colorScheme.onSurface
                        },
                        navigationIconContentColor = when (settings.toolbarTintMode) {
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY_CONTAINER -> MaterialTheme.colorScheme.onPrimaryContainer
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY -> MaterialTheme.colorScheme.onPrimary
                            com.arca.expressive.data.ToolbarTintMode.SURFACE -> MaterialTheme.colorScheme.onSurface
                        },
                        actionIconContentColor = when (settings.toolbarTintMode) {
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY_CONTAINER -> MaterialTheme.colorScheme.onPrimaryContainer
                            com.arca.expressive.data.ToolbarTintMode.PRIMARY -> MaterialTheme.colorScheme.onPrimary
                            com.arca.expressive.data.ToolbarTintMode.SURFACE -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                )

                InteractiveBreadcrumbBar(
                    segments = activePane.breadcrumbs,
                    fullPath = activePane.currentPath,
                    onSegmentClick = { seg -> viewModel.navigateBreadcrumb(seg, activePaneIdx) },
                    onRootClick = { viewModel.openStorageSwitcher() },
                    onPathCopied = { msg -> viewModel.showMessage(msg, StatusPillIcon.CHECK) }
                )

                AnimatedVisibility(
                    visible = searchActive || activePane.searchFileType != SearchFileType.ALL || activePane.searchQuery.isNotBlank()
                ) {
                    SearchFilterStrip(
                        selectedType = activePane.searchFileType,
                        recursive = activePane.searchRecursive,
                        searchInArchives = activePane.searchInArchives,
                        onSelectType = { viewModel.updateSearchFileType(it, activePaneIdx) },
                        onToggleRecursive = { viewModel.toggleSearchRecursive(activePaneIdx) },
                        onToggleSearchInArchives = { viewModel.toggleSearchInArchives(activePaneIdx) }
                    )
                }
            }
        },
        floatingActionButton = {
            if (!activePane.hasSelection && !activePane.isInArchive && !settings.bottomNavigationPill) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (clipboard != null) {
                        ExtendedFloatingActionButton(
                            onClick = { viewModel.pasteClipboard(activePaneIdx) },
                            icon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                            text = { Text("Paste (${clipboard!!.items.size})") },
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    CreateFabMenu(
                        onNewFolder = {
                            newItemName = ""
                            newItemDialogType = "FOLDER"
                        },
                        onNewArchive = { viewModel.openCreateArchiveSheet(activePaneIdx) },
                        onNewFile = {
                            newItemName = ""
                            newItemDialogType = "FILE"
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isTwoTab) {
                    if (isDualPane) {
                        val scaffoldNavigator = rememberListDetailPaneScaffoldNavigator<Unit>()
                        ListDetailPaneScaffold(
                            directive = scaffoldNavigator.scaffoldDirective,
                            value = scaffoldNavigator.scaffoldValue,
                            listPane = {
                                AnimatedPane {
                                    FilePaneContent(
                                        pane = panes[0],
                                        isActive = activePaneIdx == 0,
                                        isPullRefreshing = isPullRefreshing && activePaneIdx == 0,
                                        settings = settings,
                                        dragEnabled = true,
                                        onDropPaths = { srcPane, paths ->
                                            viewModel.moveNodesByIdsToPane(paths, srcPane, 0)
                                        },
                                        onActivate = { viewModel.setActivePane(0) },
                                        onNodeClick = { node ->
                                            viewModel.setActivePane(0)
                                            viewModel.onNodeClicked(node, 0)
                                        },
                                        onNodeLongClick = { node ->
                                            viewModel.setActivePane(0)
                                            viewModel.openNodeLongClick(node, 0)
                                        },
                                        onNodeMoreClick = { node -> viewModel.openNodeLongClick(node, 0) },
                                        onIconClick = { node ->
                                            viewModel.setActivePane(0)
                                            viewModel.toggleSelection(node.id, 0)
                                        },
                                        onNavigateUp = { viewModel.navigateUp(0) },
                                        onSelectSort = { viewModel.setSort(it, 0) },
                                        onToggleSortDir = { viewModel.toggleSortDirection(0) },
                                        onToggleHidden = { viewModel.toggleHiddenFiles(0) },
                                        onToggleGrid = { viewModel.toggleGridLayout(0) },
                                        onRefresh = { viewModel.pullToRefresh(0) },
                                        onOpenStorage = {
                                            viewModel.setActivePane(0)
                                            viewModel.openStorageSwitcher()
                                        }
                                    )
                                }
                            },
                            detailPane = {
                                AnimatedPane {
                                    FilePaneContent(
                                        pane = panes[1],
                                        isActive = activePaneIdx == 1,
                                        isPullRefreshing = isPullRefreshing && activePaneIdx == 1,
                                        settings = settings,
                                        dragEnabled = true,
                                        onDropPaths = { srcPane, paths ->
                                            viewModel.moveNodesByIdsToPane(paths, srcPane, 1)
                                        },
                                        onActivate = { viewModel.setActivePane(1) },
                                        onNodeClick = { node ->
                                            viewModel.setActivePane(1)
                                            viewModel.onNodeClicked(node, 1)
                                        },
                                        onNodeLongClick = { node ->
                                            viewModel.setActivePane(1)
                                            viewModel.openNodeLongClick(node, 1)
                                        },
                                        onNodeMoreClick = { node -> viewModel.openNodeLongClick(node, 1) },
                                        onIconClick = { node ->
                                            viewModel.setActivePane(1)
                                            viewModel.toggleSelection(node.id, 1)
                                        },
                                        onNavigateUp = { viewModel.navigateUp(1) },
                                        onSelectSort = { viewModel.setSort(it, 1) },
                                        onToggleSortDir = { viewModel.toggleSortDirection(1) },
                                        onToggleHidden = { viewModel.toggleHiddenFiles(1) },
                                        onToggleGrid = { viewModel.toggleGridLayout(1) },
                                        onRefresh = { viewModel.pullToRefresh(1) },
                                        onOpenStorage = {
                                            viewModel.setActivePane(1)
                                            viewModel.openStorageSwitcher()
                                        }
                                    )
                                }
                            }
                        )
                    } else {
                        // Phone Dual-Tab Pager with Quick Tab Indicator
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            panes.forEachIndexed { idx, p ->
                                val selected = pagerState.currentPage == idx
                                Surface(
                                    onClick = { scope.launch { pagerState.animateScrollToPage(idx) } },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = File(p.currentPath).name.ifEmpty { "Tab ${idx + 1}" },
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIdx ->
                            val p = panes[pageIdx]
                            FilePaneContent(
                                pane = p,
                                isActive = true,
                                isPullRefreshing = isPullRefreshing && activePaneIdx == pageIdx,
                                settings = settings,
                                onActivate = { viewModel.setActivePane(pageIdx) },
                                onNodeClick = { viewModel.onNodeClicked(it, pageIdx) },
                                onNodeLongClick = { viewModel.openNodeLongClick(it, pageIdx) },
                                onNodeMoreClick = { viewModel.openNodeLongClick(it, pageIdx) },
                                onIconClick = { viewModel.toggleSelection(it.id, pageIdx) },
                                onNavigateUp = { viewModel.navigateUp(pageIdx) },
                                onSelectSort = { viewModel.setSort(it, pageIdx) },
                                onToggleSortDir = { viewModel.toggleSortDirection(pageIdx) },
                                onToggleHidden = { viewModel.toggleHiddenFiles(pageIdx) },
                                onToggleGrid = { viewModel.toggleGridLayout(pageIdx) },
                                onRefresh = { viewModel.pullToRefresh(pageIdx) },
                                onOpenStorage = { viewModel.openStorageSwitcher() }
                            )
                        }
                    }
                } else {
                    FilePaneContent(
                        pane = activePane,
                        isActive = true,
                        isPullRefreshing = isPullRefreshing,
                        settings = settings,
                        onActivate = { },
                        onNodeClick = { viewModel.onNodeClicked(it, activePaneIdx) },
                        onNodeLongClick = { viewModel.openNodeLongClick(it, activePaneIdx) },
                        onNodeMoreClick = { viewModel.openNodeLongClick(it, activePaneIdx) },
                        onIconClick = { viewModel.toggleSelection(it.id, activePaneIdx) },
                        onNavigateUp = { viewModel.navigateUp(activePaneIdx) },
                        onSelectSort = { viewModel.setSort(it, activePaneIdx) },
                        onToggleSortDir = { viewModel.toggleSortDirection(activePaneIdx) },
                        onToggleHidden = { viewModel.toggleHiddenFiles(activePaneIdx) },
                        onToggleGrid = { viewModel.toggleGridLayout(activePaneIdx) },
                        onRefresh = { viewModel.pullToRefresh(activePaneIdx) },
                        onOpenStorage = { viewModel.openStorageSwitcher() }
                    )
                }
            }

            // Custom Zero-Footprint Dynamic Notification & Progress Capsule (Never shifts layout)
            ArcaDynamicCapsule(
                operationState = com.arca.expressive.service.ActiveOperationState(),
                statusEvent = statusPill,
                onTogglePause = { viewModel.toggleOperationPause() },
                onCancelOperation = { viewModel.cancelOperation() },
                onDismissStatus = { viewModel.dismissStatusPill() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .zIndex(30f)
            )

            // Floating Quick-Drop + Paste Pill (top-right of bottom bar) + Selection / Morphing Bottom Pill
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = isTwoTab && activePane.hasSelection,
                    enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 },
                    exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 }
                ) {
                    val otherIdx = if (activePaneIdx == 0) 1 else 0
                    val otherName = File(panes[otherIdx].currentPath).name.ifEmpty { "Tab ${otherIdx + 1}" }
                    FilledTonalButton(
                        onClick = { viewModel.moveSelectedToOtherPane(activePaneIdx) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Quick Drop to \"$otherName\"")
                    }
                }

                // Floating Paste Pill positioned above the bottom bar on the right side
                AnimatedVisibility(
                    visible = clipboard != null && !activePane.hasSelection && settings.bottomNavigationPill,
                    enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 },
                    exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                        slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    clipboard?.let { clip ->
                        FloatingPastePill(
                            clipboard = clip,
                            onPaste = { viewModel.pasteClipboard(activePaneIdx) },
                            onDismiss = { viewModel.clearClipboardAndSelection(activePaneIdx) },
                            semiTransparent = settings.semiTransparentFab,
                            modifier = Modifier.padding(end = 16.dp, bottom = 4.dp)
                        )
                    }
                }

                val barMode = when {
                    activePane.hasSelection -> 1
                    settings.bottomNavigationPill -> 0
                    else -> -1
                }
                val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
                AnimatedContent(
                    targetState = barMode,
                    transitionSpec = {
                        (fadeIn(fastEffects) +
                            scaleIn(initialScale = 0.92f, animationSpec = fastSpatial))
                            .togetherWith(
                                fadeOut(fastEffects) +
                                    scaleOut(targetScale = 0.92f, animationSpec = fastSpatial)
                            )
                            .using(SizeTransform(clip = false))
                    },
                    contentAlignment = Alignment.Center,
                    label = "bottom_bar_switch"
                ) { mode ->
                    when (mode) {
                        1 -> ExpressiveSelectionToolbar(
                            selectedCount = activePane.selectedIds.size,
                            isInArchive = activePane.isInArchive,
                            clipboard = clipboard,
                            onCopy = { viewModel.setClipboard(ClipboardMode.COPY, activePaneIdx) },
                            onMove = { viewModel.setClipboard(ClipboardMode.MOVE, activePaneIdx) },
                            onCompress = { viewModel.openCreateArchiveSheet(activePaneIdx) },
                            onDelete = { viewModel.deleteSelected(activePaneIdx) },
                            onBatchRename = { viewModel.openBatchRenameSheet(activePaneIdx) },
                            onSelectAll = { viewModel.selectAll(activePaneIdx) },
                            onInvertSelection = { viewModel.invertSelection(activePaneIdx) },
                            onComputeHash = {
                                activePane.selectedNodes.firstOrNull()?.let { viewModel.openFileInfoSheet(it) }
                            },
                            onNewFolder = {
                                newItemName = ""
                                newItemDialogType = "FOLDER"
                            },
                            onNewFile = {
                                newItemName = ""
                                newItemDialogType = "FILE"
                            },
                            onNewArchive = { viewModel.openCreateArchiveSheet(activePaneIdx) },
                            onClearSelection = { viewModel.clearSelection(activePaneIdx) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                        0 -> BottomExpressivePill(
                            isInArchive = activePane.isInArchive,
                            searchActive = searchActive,
                            searchQuery = activePane.searchQuery,
                            matchCount = activePane.items.size,
                            onNavigateUp = { viewModel.navigateUp(activePaneIdx) },
                            onOpenQuickJump = { viewModel.openQuickJump() },
                            onOpenSearch = {
                                searchActiveByPane = searchActiveByPane + (activePaneIdx to true)
                                viewModel.activateSearch(activePaneIdx)
                            },
                            onSearchQueryChange = { viewModel.updateSearchQuery(it, activePaneIdx) },
                            onCloseSearch = {
                                searchActiveByPane = searchActiveByPane + (activePaneIdx to false)
                                viewModel.clearSearch(activePaneIdx)
                            },
                            onNewFolder = {
                                newItemName = ""
                                newItemDialogType = "FOLDER"
                            },
                            onNewFile = {
                                newItemName = ""
                                newItemDialogType = "FILE"
                            },
                            onNewArchive = { viewModel.openCreateArchiveSheet(activePaneIdx) },
                            semiTransparent = settings.semiTransparentFab,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                        else -> Spacer(Modifier.height(0.dp))
                    }
                }
            }
        }
    }

    if (newItemDialogType != null) {
        val isFolder = newItemDialogType == "FOLDER"
        ArcaCustomInputDialog(
            title = if (isFolder) "New Folder" else "New File",
            icon = if (isFolder) Icons.Rounded.CreateNewFolder else Icons.AutoMirrored.Rounded.NoteAdd,
            label = if (isFolder) "Folder name" else "File name",
            value = newItemName,
            onValueChange = { newItemName = it },
            onDismiss = { newItemDialogType = null },
            onConfirm = {
                val name = newItemName.trim()
                if (name.isNotEmpty()) {
                    if (isFolder) viewModel.createNewFolder(name, activePaneIdx)
                    else viewModel.createNewFile(name, activePaneIdx)
                }
                newItemDialogType = null
            }
        )
    }

    if (confirmExitDialog) {
        ArcaCustomWarningDialog(
            title = "Exit Arca?",
            message = "Any active operations will stop if you close the app.",
            confirmLabel = "Exit",
            dismissLabel = "Stay",
            isDestructive = false,
            onConfirm = {
                confirmExitDialog = false
                onExitApp()
            },
            onDismiss = { confirmExitDialog = false }
        )
    }
}

@Composable
private fun FilePaneContent(
    pane: PaneState,
    isActive: Boolean,
    isPullRefreshing: Boolean,
    settings: AppSettings,
    dragEnabled: Boolean = false,
    onDropPaths: ((sourcePaneIndex: Int, paths: List<String>) -> Unit)? = null,
    onActivate: () -> Unit,
    onNodeClick: (StorageNode) -> Unit,
    onNodeLongClick: (StorageNode) -> Unit,
    onNodeMoreClick: (StorageNode) -> Unit,
    onIconClick: (StorageNode) -> Unit,
    onNavigateUp: () -> Unit,
    onSelectSort: (com.arca.expressive.data.SortField) -> Unit,
    onToggleSortDir: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleGrid: () -> Unit,
    onRefresh: () -> Unit,
    onOpenStorage: () -> Unit
) {
    var isDragHovered by remember { mutableStateOf(false) }

    val dropTarget = remember(pane.paneIndex, onDropPaths) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                isDragHovered = true
            }

            override fun onExited(event: DragAndDropEvent) {
                isDragHovered = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                isDragHovered = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                isDragHovered = false
                val clip = event.toAndroidDragEvent().clipData ?: return false
                if (clip.itemCount == 0) return false
                val raw = clip.getItemAt(0).text?.toString() ?: return false
                val lines = raw.lines()
                if (lines.size < 2) return false
                val sourcePane = lines.first().toIntOrNull() ?: return false
                if (sourcePane == pane.paneIndex) return false
                val paths = lines.drop(1).filter { it.isNotBlank() }
                if (paths.isEmpty()) return false
                onDropPaths?.invoke(sourcePane, paths)
                return true
            }
        }
    }

    val targetModifier = if (dragEnabled && onDropPaths != null) {
        Modifier.dragAndDropTarget(
            shouldStartDragAndDrop = { event ->
                event.mimeTypes().contains(ClipDescription.MIMETYPE_TEXT_PLAIN)
            },
            target = dropTarget
        )
    } else {
        Modifier
    }

    Surface(
        color = if (isActive) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = if (isDragHovered) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxSize()
            .then(targetModifier)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SortAndFilterHeader(
                sortField = pane.sortField,
                sortAscending = pane.sortAscending,
                showHidden = pane.showHidden,
                isGrid = pane.isGrid,
                itemCount = pane.items.size,
                onSelectSortField = onSelectSort,
                onToggleSortDirection = onToggleSortDir,
                onToggleHidden = onToggleHidden,
                onToggleGrid = onToggleGrid
            )

            PullToRefreshBox(
                isRefreshing = isPullRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    pane.isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ContainedLoadingIndicator()
                        }
                    }
                    pane.error != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                shape = MaterialShapes.SoftBoom.toShape(),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(34.dp),
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = pane.error,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                FilledTonalButton(onClick = onRefresh) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry")
                                }
                                Button(onClick = onOpenStorage) {
                                    Text("Switch Storage")
                                }
                            }
                        }
                    }
                    pane.items.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                shape = MaterialShapes.Ghostish.toShape(),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(34.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = if (pane.searchQuery.isNotBlank() || pane.searchFileType != SearchFileType.ALL) {
                                    "No matching items"
                                } else {
                                    "This folder is empty"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (settings.showParentRow || pane.isInArchive) {
                                Spacer(Modifier.height(12.dp))
                                TextButton(onClick = onNavigateUp) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Go up")
                                }
                            }
                        }
                    }
                    pane.isGrid -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = pane.items,
                                key = { it.id },
                                contentType = { if (it.isDirectory) 0 else 1 }
                            ) { node ->
                                val dragProvider: (() -> String?)? = if (dragEnabled) {
                                    {
                                        val nodesToDrag = if (node.id in pane.selectedIds) {
                                            pane.selectedNodes
                                        } else {
                                            listOf(node)
                                        }
                                        "${pane.paneIndex}\n" + nodesToDrag.joinToString("\n") { it.path }
                                    }
                                } else null
                                FileGridCard(
                                    node = node,
                                    selected = node.id in pane.selectedIds,
                                    settings = settings,
                                    dragPayloadProvider = dragProvider,
                                    onClick = {
                                        onActivate()
                                        onNodeClick(node)
                                    },
                                    onLongClick = {
                                        onActivate()
                                        onNodeLongClick(node)
                                    },
                                    onIconClick = {
                                        onActivate()
                                        onIconClick(node)
                                    }
                                )
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (settings.showParentRow && pane.currentPath != "/") {
                                item(key = "__parent__") {
                                    SegmentedListItem(
                                        onClick = onNavigateUp,
                                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = pane.items.size + 1),
                                        colors = ListItemDefaults.colors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                        ),
                                        leadingContent = {
                                            Icon(Icons.Rounded.SubdirectoryArrowLeft, contentDescription = "Parent folder")
                                        },
                                        content = {
                                            Text("..", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                    )
                                }
                            }
                            val offset = if (settings.showParentRow && pane.currentPath != "/") 1 else 0
                            val totalCount = pane.items.size + offset
                            itemsIndexed(
                                items = pane.items,
                                key = { _, item -> item.id },
                                contentType = { _, item -> if (item.isDirectory) 0 else 1 }
                            ) { index, node ->
                                val dragProvider: (() -> String?)? = if (dragEnabled) {
                                    {
                                        val nodesToDrag = if (node.id in pane.selectedIds) {
                                            pane.selectedNodes
                                        } else {
                                            listOf(node)
                                        }
                                        "${pane.paneIndex}\n" + nodesToDrag.joinToString("\n") { it.path }
                                    }
                                } else null
                                val isDeepSearching = pane.searchRecursive &&
                                    (pane.searchQuery.isNotBlank() || pane.searchFileType != SearchFileType.ALL)
                                SegmentedFileRow(
                                    node = node,
                                    index = index + offset,
                                    count = totalCount,
                                    selected = node.id in pane.selectedIds,
                                    settings = settings,
                                    showLocationHint = isDeepSearching,
                                    dragPayloadProvider = dragProvider,
                                    onClick = {
                                        onActivate()
                                        onNodeClick(node)
                                    },
                                    onLongClick = {
                                        onActivate()
                                        onNodeLongClick(node)
                                    },
                                    onMoreClick = {
                                        onActivate()
                                        onNodeMoreClick(node)
                                    },
                                    onIconClick = {
                                        onActivate()
                                        onIconClick(node)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
