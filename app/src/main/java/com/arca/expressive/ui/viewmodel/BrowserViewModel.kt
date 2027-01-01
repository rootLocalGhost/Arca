package com.arca.expressive.ui.viewmodel

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.FileObserver
import android.os.IBinder
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arca.expressive.data.AppSettings
import com.arca.expressive.data.ArchiveTapBehavior
import com.arca.expressive.data.OverwritePolicy
import com.arca.expressive.data.SettingsRepository
import com.arca.expressive.data.SortField
import com.arca.expressive.installer.ApkInstallerManager
import com.arca.expressive.installer.ApkMetadata
import com.arca.expressive.core.HashResultNative
import com.arca.expressive.core.NativeArchiveEngine
import com.arca.expressive.search.DeepSearchEngine
import com.arca.expressive.search.DeepSearchQuery
import com.arca.expressive.search.FuzzyMatcher
import com.arca.expressive.search.NativeArchiveEntryProvider
import com.arca.expressive.search.SearchIndexStore
import com.arca.expressive.service.ActiveOperationState
import com.arca.expressive.service.ArchiveJobSpec
import com.arca.expressive.service.ArchiveOperationService
import com.arca.expressive.storage.ArchiveContext
import com.arca.expressive.storage.BackendKind
import com.arca.expressive.storage.StorageLocation
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.storage.StorageRepository
import com.arca.expressive.storage.TrashEntry
import com.arca.expressive.storage.TrashManager
import com.arca.expressive.strata.AndroidApkClassifier
import com.arca.expressive.strata.AndroidAppCacheProvider
import com.arca.expressive.strata.AndroidInstalledPackageProvider
import com.arca.expressive.strata.StrataDeletePlan
import com.arca.expressive.strata.StrataDuplicateGroup
import com.arca.expressive.strata.StrataEngine
import com.arca.expressive.strata.StrataFolderAnalysis
import com.arca.expressive.strata.StrataReclaimResult
import com.arca.expressive.ui.model.ActiveSheet
import com.arca.expressive.ui.model.AppRoute
import com.arca.expressive.ui.model.BreadcrumbSegment
import com.arca.expressive.ui.model.ClipboardMode
import com.arca.expressive.ui.model.ClipboardState
import com.arca.expressive.ui.model.FolderSizeInfo
import com.arca.expressive.ui.model.PaneState
import com.arca.expressive.ui.model.SearchFileType
import com.arca.expressive.ui.model.StatusPillEvent
import com.arca.expressive.ui.model.StatusPillIcon
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import javax.inject.Inject

@HiltViewModel
class BrowserViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val storageRepository: StorageRepository,
    private val settingsRepository: SettingsRepository,
    private val nativeEngine: NativeArchiveEngine,
    private val apkInstallerManager: ApkInstallerManager,
    private val trashManager: TrashManager,
    private val nativeArchiveEntryProvider: NativeArchiveEntryProvider,
    private val androidApkClassifier: AndroidApkClassifier,
    private val androidInstalledPackageProvider: AndroidInstalledPackageProvider,
    private val androidAppCacheProvider: AndroidAppCacheProvider,
    private val searchIndexStore: SearchIndexStore
) : ViewModel() {

    private val deepSearchEngine = DeepSearchEngine(nativeArchiveEntryProvider)
    private val strataEngine = StrataEngine(
        apkClassifier = androidApkClassifier,
        installedPackageProvider = androidInstalledPackageProvider,
        appCacheProvider = androidAppCacheProvider
    )

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val operationState: StateFlow<ActiveOperationState> = ArchiveOperationService.operationState

    val searchIndexStats = searchIndexStore.stats

    val shizukuStatus = storageRepository.shizukuBackend.status

    private val defaultRoot = Environment.getExternalStorageDirectory().absolutePath
    private val defaultDownload = "$defaultRoot/Download"

    private val _panes = MutableStateFlow(
        listOf(
            PaneState(paneIndex = 0, currentPath = defaultRoot),
            PaneState(paneIndex = 1, currentPath = if (File(defaultDownload).exists()) defaultDownload else defaultRoot)
        )
    )
    val panes: StateFlow<List<PaneState>> = _panes.asStateFlow()

    private val _activePaneIndex = MutableStateFlow(0)
    val activePaneIndex: StateFlow<Int> = _activePaneIndex.asStateFlow()

    private val _clipboard = MutableStateFlow<ClipboardState?>(null)
    val clipboard: StateFlow<ClipboardState?> = _clipboard.asStateFlow()

    private val _activeSheet = MutableStateFlow<ActiveSheet?>(null)
    val activeSheet: StateFlow<ActiveSheet?> = _activeSheet.asStateFlow()

    private val _currentRoute = MutableStateFlow(AppRoute.BROWSER)
    val currentRoute: StateFlow<AppRoute> = _currentRoute.asStateFlow()

    private val _statusPill = MutableStateFlow<StatusPillEvent?>(null)
    val statusPill: StateFlow<StatusPillEvent?> = _statusPill.asStateFlow()

    private val _isPullRefreshing = MutableStateFlow(false)
    val isPullRefreshing: StateFlow<Boolean> = _isPullRefreshing.asStateFlow()

    private var pillDismissJob: Job? = null
    private val refreshJobs = arrayOfNulls<Job>(2)
    private val searchJobs = arrayOfNulls<Job>(2)
    private val dirWatchers = arrayOfNulls<FileObserver>(2)
    private val watchedPaths = arrayOfNulls<String>(2)
    private val watchDebounceJobs = arrayOfNulls<Job>(2)

    fun showStatusPill(
        msg: String,
        icon: StatusPillIcon = StatusPillIcon.INFO,
        durationMs: Long = if (icon == StatusPillIcon.ERROR || icon == StatusPillIcon.WARNING) 3400L else 2400L
    ) {
        val event = StatusPillEvent(message = msg, iconType = icon, durationMs = durationMs)
        _statusPill.value = event
        pillDismissJob?.cancel()
        pillDismissJob = viewModelScope.launch {
            delay(durationMs)
            if (_statusPill.value?.id == event.id) {
                _statusPill.value = null
            }
        }
    }

    fun dismissStatusPill() {
        pillDismissJob?.cancel()
        _statusPill.value = null
    }

    // Code viewer / editor state
    private val _editorTitle = MutableStateFlow("")
    val editorTitle: StateFlow<String> = _editorTitle.asStateFlow()
    private val _editorPath = MutableStateFlow<String?>(null)
    val editorPath: StateFlow<String?> = _editorPath.asStateFlow()
    private val _editorContent = MutableStateFlow("")
    val editorContent: StateFlow<String> = _editorContent.asStateFlow()
    private val _editorReadOnly = MutableStateFlow(false)
    val editorReadOnly: StateFlow<Boolean> = _editorReadOnly.asStateFlow()

    // Image viewer state
    private val _imageViewerNodes = MutableStateFlow<List<StorageNode>>(emptyList())
    val imageViewerNodes: StateFlow<List<StorageNode>> = _imageViewerNodes.asStateFlow()
    private val _imageViewerIndex = MutableStateFlow(0)
    val imageViewerIndex: StateFlow<Int> = _imageViewerIndex.asStateFlow()

    private val _videoViewerNodes = MutableStateFlow<List<StorageNode>>(emptyList())
    val videoViewerNodes: StateFlow<List<StorageNode>> = _videoViewerNodes.asStateFlow()
    private val _videoViewerIndex = MutableStateFlow(0)
    val videoViewerIndex: StateFlow<Int> = _videoViewerIndex.asStateFlow()

    // File Info & Hash state
    private val _hashResult = MutableStateFlow<HashResultNative?>(null)
    val hashResult: StateFlow<HashResultNative?> = _hashResult.asStateFlow()
    private val _isComputingHash = MutableStateFlow(false)
    val isComputingHash: StateFlow<Boolean> = _isComputingHash.asStateFlow()
    private val _folderSizeInfo = MutableStateFlow<FolderSizeInfo?>(null)
    val folderSizeInfo: StateFlow<FolderSizeInfo?> = _folderSizeInfo.asStateFlow()
    private var folderSizeJob: Job? = null

    // APK Inspector state
    private val _apkMetadata = MutableStateFlow<ApkMetadata?>(null)
    val apkMetadata: StateFlow<ApkMetadata?> = _apkMetadata.asStateFlow()

    // Strata Storage Explore, Reclaim & Duplicate state
    private val _strataExploreStack = MutableStateFlow<List<String>>(emptyList())
    val strataExploreStack: StateFlow<List<String>> = _strataExploreStack.asStateFlow()
    private val _strataAnalysis = MutableStateFlow<StrataFolderAnalysis?>(null)
    val strataAnalysis: StateFlow<StrataFolderAnalysis?> = _strataAnalysis.asStateFlow()
    private val _strataReclaimResult = MutableStateFlow<StrataReclaimResult?>(null)
    val strataReclaimResult: StateFlow<StrataReclaimResult?> = _strataReclaimResult.asStateFlow()
    private val _strataDuplicates = MutableStateFlow<List<StrataDuplicateGroup>>(emptyList())
    val strataDuplicates: StateFlow<List<StrataDuplicateGroup>> = _strataDuplicates.asStateFlow()
    private val _isStrataExploring = MutableStateFlow(false)
    val isStrataExploring: StateFlow<Boolean> = _isStrataExploring.asStateFlow()
    private val _isStrataScanningReclaim = MutableStateFlow(false)
    val isStrataScanningReclaim: StateFlow<Boolean> = _isStrataScanningReclaim.asStateFlow()
    private val _isStrataScanningDuplicates = MutableStateFlow(false)
    val isStrataScanningDuplicates: StateFlow<Boolean> = _isStrataScanningDuplicates.asStateFlow()
    private var strataExploreJob: Job? = null
    private var strataReclaimJob: Job? = null
    private var strataDupJob: Job? = null

    // Fast Navigation: Recent visited paths
    private val _recentPaths = MutableStateFlow<List<String>>(emptyList())
    val recentPaths: StateFlow<List<String>> = _recentPaths.asStateFlow()

    // Trash / Recycle Bin & Built-in Viewer Node
    private val _trashItems = MutableStateFlow<List<TrashEntry>>(emptyList())
    val trashItems: StateFlow<List<TrashEntry>> = _trashItems.asStateFlow()
    private val _activeViewerNode = MutableStateFlow<StorageNode?>(null)
    val activeViewerNode: StateFlow<StorageNode?> = _activeViewerNode.asStateFlow()

    fun clearRecentPaths() {
        _recentPaths.value = emptyList()
        showStatusPill("Cleared recent locations", StatusPillIcon.CHECK)
    }

    fun loadTrash() {
        viewModelScope.launch {
            _trashItems.value = trashManager.listItems()
        }
    }

    fun openTrash() {
        loadTrash()
        _currentRoute.value = AppRoute.TRASH
    }

    fun restoreTrashItem(entry: TrashEntry) {
        viewModelScope.launch {
            val ok = trashManager.restore(entry)
            _trashItems.value = trashManager.listItems()
            silentRefreshAllPanes()
            showStatusPill(
                if (ok) "Restored ${entry.displayName}" else "Failed to restore item",
                if (ok) StatusPillIcon.CHECK else StatusPillIcon.ERROR
            )
        }
    }

    fun deleteTrashForever(entry: TrashEntry) {
        viewModelScope.launch {
            val ok = trashManager.deletePermanently(entry)
            _trashItems.value = trashManager.listItems()
            showStatusPill(
                if (ok) "Deleted permanently" else "Failed to delete item",
                if (ok) StatusPillIcon.DELETE else StatusPillIcon.ERROR
            )
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            val count = trashManager.emptyTrash()
            _trashItems.value = emptyList()
            showStatusPill("Emptied $count item(s) from Trash", StatusPillIcon.DELETE)
        }
    }

    private var boundService: ArchiveOperationService? = null
    private val pendingQueue = ArrayDeque<ArchiveJobSpec>()

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? ArchiveOperationService.LocalBinder ?: return
            boundService = binder.getService()
            while (pendingQueue.isNotEmpty()) {
                boundService?.enqueue(pendingQueue.removeFirst())
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            boundService = null
        }
    }

    init {
        bindOperationService()
        viewModelScope.launch {
            val prefs = settingsRepository.settings.first()
            if (prefs.searchIndexEnabled) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { searchIndexStore.refreshIndex(defaultRoot, forceFull = false) }
                }
            }
            _panes.value = listOf(
                PaneState(
                    paneIndex = 0,
                    currentPath = prefs.homeFolder,
                    sortField = prefs.defaultSortField,
                    sortAscending = prefs.sortAscending,
                    showHidden = prefs.showHiddenFiles,
                    isGrid = prefs.gridLayout
                ),
                PaneState(
                    paneIndex = 1,
                    currentPath = if (File(defaultDownload).exists()) defaultDownload else prefs.homeFolder,
                    sortField = prefs.defaultSortField,
                    sortAscending = prefs.sortAscending,
                    showHidden = prefs.showHiddenFiles,
                    isGrid = prefs.gridLayout
                )
            )
            refreshPane(0)
            refreshPane(1)
            updateDirectoryWatcher(0)
            updateDirectoryWatcher(1)
        }

        viewModelScope.launch {
            ArchiveOperationService.completionEvents.collect {
                silentRefreshAllPanes()
                val op = ArchiveOperationService.operationState.value
                val err = op.lastError
                val msg = op.lastCompletionMessage
                if (!err.isNullOrBlank()) {
                    showStatusPill(err, StatusPillIcon.ERROR)
                    clearOperationBanner()
                } else if (!msg.isNullOrBlank()) {
                    showStatusPill(msg, StatusPillIcon.CHECK)
                    clearOperationBanner()
                }
            }
        }
    }

    private fun bindOperationService() {
        val intent = Intent(context, ArchiveOperationService::class.java)
        context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    fun enqueueJob(spec: ArchiveJobSpec) {
        val svc = boundService
        if (svc != null) {
            svc.enqueue(spec)
        } else {
            pendingQueue.addLast(spec)
            bindOperationService()
        }
    }

    fun setActivePane(index: Int) {
        _activePaneIndex.value = index.coerceIn(0, 1)
    }

    fun navigateToRoute(route: AppRoute) {
        _currentRoute.value = route
    }

    fun dismissSheet() {
        folderSizeJob?.cancel()
        folderSizeJob = null
        _activeSheet.value = null
    }

    fun openStorageSwitcher() {
        _activeSheet.value = ActiveSheet.StorageSwitcher
    }

    fun openQuickJump() {
        loadTrash()
        _activeSheet.value = ActiveSheet.QuickJump
    }

    fun getStorageLocations(): List<StorageLocation> = storageRepository.getAvailableStorageLocations()

    fun showMessage(msg: String, icon: StatusPillIcon = StatusPillIcon.INFO) {
        showStatusPill(msg, icon)
    }

    fun silentRefreshAllPanes() {
        refreshPane(0, silent = true)
        refreshPane(1, silent = true)
    }

    fun pullToRefresh(paneIndex: Int = _activePaneIndex.value) {
        viewModelScope.launch {
            _isPullRefreshing.value = true
            refreshPane(paneIndex, silent = true)
            delay(250)
            _isPullRefreshing.value = false
        }
    }

    fun rescanStorage(paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val path = pane.currentPath
            val targets = buildList {
                add(path)
                File(path).listFiles()?.take(64)?.forEach { add(it.absolutePath) }
            }.toTypedArray()
            runCatching {
                MediaScannerConnection.scanFile(context, targets, null, null)
            }.getOrNull()
            withContext(Dispatchers.Main) {
                refreshPane(paneIndex, silent = true)
            }
        }
    }

    private fun notifyMediaScanner(path: String) {
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
        }.getOrNull()
    }

    private fun updateDirectoryWatcher(paneIndex: Int) {
        if (paneIndex !in 0..1) return
        val pane = _panes.value.getOrNull(paneIndex)
        val targetPath = if (pane != null && pane.archiveContext == null && pane.safUri == null) {
            pane.currentPath
        } else null

        if (watchedPaths[paneIndex] == targetPath && dirWatchers[paneIndex] != null) {
            return
        }

        dirWatchers[paneIndex]?.stopWatching()
        dirWatchers[paneIndex] = null
        watchedPaths[paneIndex] = null

        if (targetPath == null) return
        val dir = File(targetPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return

        val mask = FileObserver.CREATE or
            FileObserver.DELETE or
            FileObserver.MOVED_FROM or
            FileObserver.MOVED_TO or
            FileObserver.CLOSE_WRITE or
            FileObserver.ATTRIB

        val observer = object : FileObserver(dir, mask) {
            override fun onEvent(event: Int, path: String?) {
                if ((event and mask) == 0) return
                watchDebounceJobs[paneIndex]?.cancel()
                watchDebounceJobs[paneIndex] = viewModelScope.launch {
                    delay(180L)
                    refreshPane(paneIndex, silent = true)
                }
            }
        }
        runCatching {
            observer.startWatching()
            dirWatchers[paneIndex] = observer
            watchedPaths[paneIndex] = targetPath
        }.getOrNull()
    }

    fun refreshPane(
        paneIndex: Int = _activePaneIndex.value,
        silent: Boolean = false,
        debounceSearchMs: Long = 0L
    ) {
        if (paneIndex !in 0..1) return
        val current = _panes.value.getOrNull(paneIndex) ?: return
        refreshJobs[paneIndex]?.cancel()
        searchJobs[paneIndex]?.cancel()

        val prefs = settings.value
        val isSearching = current.searchQuery.isNotBlank() || current.searchFileType != SearchFileType.ALL

        if (current.archiveContext == null && current.searchRecursive && isSearching) {
            val resolvedBackend = storageRepository.resolveBackendForPath(current.currentPath, current.safUri)
            if (resolvedBackend == BackendKind.SAF || resolvedBackend == BackendKind.SHIZUKU) {
                searchJobs[paneIndex] = viewModelScope.launch {
                    if (debounceSearchMs > 0L) delay(debounceSearchMs)
                    if (!silent) {
                        updatePane(paneIndex) { it.copy(isLoading = true, error = null) }
                    }
                    try {
                        val results = searchSafOrShizukuRecursive(
                            rootPath = current.currentPath,
                            rootSafUri = current.safUri,
                            query = current.searchQuery,
                            fileType = current.searchFileType,
                            useRootFallback = prefs.rootFallbackEnabled,
                            foldersFirst = prefs.foldersFirst,
                            pane = current
                        )
                        updatePane(paneIndex) { it.copy(items = results, isLoading = false, error = null) }
                    } catch (t: Throwable) {
                        if (t is kotlinx.coroutines.CancellationException) throw t
                        updatePane(paneIndex) {
                            it.copy(isLoading = false, error = t.message ?: "Search failed")
                        }
                    }
                }
                return
            }

            // Local POSIX DeepSearchEngine (unlimited depth, hidden .dot, typo-tolerant, archive-aware)
            searchJobs[paneIndex] = viewModelScope.launch {
                if (debounceSearchMs > 0L) delay(debounceSearchMs)
                if (!silent) {
                    updatePane(paneIndex) { it.copy(isLoading = true, error = null) }
                }
                try {
                    val hasQuery = current.searchQuery.isNotBlank()
                    if (prefs.searchIndexEnabled && searchIndexStore.hasEntries()) {
                        val candidates = searchIndexStore.queryCandidates(
                            rootPath = current.currentPath,
                            query = current.searchQuery,
                            fileType = current.searchFileType,
                            includeHidden = true,
                            maxResults = 600
                        )
                        if (candidates.isNotEmpty()) {
                            val indexedNodes = if (hasQuery) {
                                candidates
                                    .mapNotNull { entry ->
                                        val res = FuzzyMatcher.scoreMatch(
                                            query = current.searchQuery,
                                            candidateName = entry.name,
                                            candidatePath = entry.path
                                        )
                                        if (res.matched) entry to res.score else null
                                    }
                                    .sortedByDescending { it.second }
                                    .map { (entry, _) ->
                                        StorageNode(
                                            id = "posix:${entry.path}",
                                            name = entry.name,
                                            path = entry.path,
                                            isDirectory = entry.isDirectory,
                                            size = entry.size,
                                            lastModifiedMillis = entry.lastModifiedMillis,
                                            backend = BackendKind.POSIX
                                        )
                                    }
                            } else {
                                sortNodesForPane(
                                    items = candidates.map { entry ->
                                        StorageNode(
                                            id = "posix:${entry.path}",
                                            name = entry.name,
                                            path = entry.path,
                                            isDirectory = entry.isDirectory,
                                            size = entry.size,
                                            lastModifiedMillis = entry.lastModifiedMillis,
                                            backend = BackendKind.POSIX
                                        )
                                    },
                                    pane = current,
                                    foldersFirst = prefs.foldersFirst
                                )
                            }
                            if (indexedNodes.isNotEmpty()) {
                                updatePane(paneIndex) {
                                    it.copy(items = indexedNodes, isLoading = false, error = null)
                                }
                                if (!current.searchInArchives) {
                                    return@launch
                                }
                            }
                        }
                    }

                    val request = DeepSearchQuery(
                        rootPath = current.currentPath,
                        query = current.searchQuery,
                        fileType = current.searchFileType,
                        recursive = true,
                        includeHidden = true,
                        searchInArchives = current.searchInArchives
                    )
                    deepSearchEngine.search(request).collect { batch ->
                        val nodes = if (hasQuery) {
                            batch.hits.map { it.node }
                        } else {
                            sortNodesForPane(
                                items = batch.hits.map { it.node },
                                pane = current,
                                foldersFirst = prefs.foldersFirst
                            )
                        }
                        updatePane(paneIndex) {
                            it.copy(
                                items = nodes,
                                isLoading = false,
                                error = null
                            )
                        }
                    }
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                    updatePane(paneIndex) {
                        it.copy(isLoading = false, error = t.message ?: "Search failed")
                    }
                }
            }
            return
        }

        refreshJobs[paneIndex] = viewModelScope.launch {
            if (!silent) {
                updatePane(paneIndex) { it.copy(isLoading = true, error = null) }
            }
            try {
                val rawItems = if (current.archiveContext != null) {
                    if (current.searchRecursive && isSearching) {
                        current.archiveContext.allEntries.map { ent ->
                            val cleanPath = ent.path.replace('\\', '/').trimStart('/')
                            StorageNode(
                                id = "arc:${current.archiveContext.archivePath}::$cleanPath",
                                name = ent.name,
                                path = "${current.archiveContext.archivePath}/$cleanPath",
                                isDirectory = ent.isDir,
                                size = ent.size,
                                compressedSize = ent.compressedSize,
                                lastModifiedMillis = ent.modifiedSeconds * 1000L,
                                isHidden = ent.name.startsWith("."),
                                backend = BackendKind.ARCHIVE_VIRTUAL,
                                archiveContainerPath = current.archiveContext.archivePath,
                                archiveInternalPath = cleanPath,
                                isEncrypted = ent.isEncrypted,
                                compressionMethod = ent.method,
                                crc32 = ent.crc32
                            )
                        }
                    } else {
                        storageRepository.listVirtualArchiveLevel(
                            current.archiveContext,
                            current.archiveContext.internalPrefix
                        )
                    }
                } else {
                    storageRepository.listDirectory(
                        path = current.currentPath,
                        safUri = current.safUri,
                        useRootFallback = prefs.rootFallbackEnabled
                    )
                }
                val filtered = applyFilterAndSort(rawItems, current, prefs.foldersFirst)
                updatePane(paneIndex) { it.copy(items = filtered, isLoading = false, error = null) }
                updateDirectoryWatcher(paneIndex)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                updatePane(paneIndex) {
                    it.copy(isLoading = false, error = t.message ?: "Failed to read directory")
                }
            }
        }
    }

    private suspend fun searchSafOrShizukuRecursive(
        rootPath: String,
        rootSafUri: Uri?,
        query: String,
        fileType: SearchFileType,
        useRootFallback: Boolean,
        foldersFirst: Boolean,
        pane: PaneState
    ): List<StorageNode> = withContext(Dispatchers.IO) {
        val queue = ArrayDeque<Pair<String, Uri?>>()
        val visited = HashSet<String>()
        queue.addLast(rootPath to rootSafUri)
        visited.add(rootPath)

        val scored = ArrayList<Pair<StorageNode, Int>>(128)
        var dirsVisited = 0
        val maxDirs = 240
        val maxHits = 6000
        val trimmedQuery = query.trim()

        while (queue.isNotEmpty() && dirsVisited < maxDirs && scored.size < maxHits) {
            val (dirPath, dirUri) = queue.removeFirst()
            dirsVisited++
            val children = runCatching {
                storageRepository.listDirectory(
                    path = dirPath,
                    safUri = dirUri,
                    useRootFallback = useRootFallback
                )
            }.getOrDefault(emptyList())

            for (child in children) {
                if (scored.size >= maxHits) break
                if (matchesFileType(child, fileType)) {
                    val matchPath = child.archiveInternalPath ?: child.path
                    val match = FuzzyMatcher.scoreMatch(trimmedQuery, child.name, matchPath)
                    if (match.matched) {
                        scored.add(child to match.score)
                    }
                }
                if (child.isDirectory && !child.isSymlink && visited.add(child.path)) {
                    queue.addLast(child.path to child.safUri)
                }
            }
        }

        if (trimmedQuery.isNotEmpty()) {
            scored.sortedWith(
                compareByDescending<Pair<StorageNode, Int>> { it.second }
                    .thenBy { !it.first.isDirectory }
                    .thenBy { it.first.name.lowercase() }
            ).map { it.first }
        } else {
            sortNodesForPane(scored.map { it.first }, pane, foldersFirst)
        }
    }

    private fun applyFilterAndSort(
        items: List<StorageNode>,
        pane: PaneState,
        foldersFirst: Boolean
    ): List<StorageNode> {
        val q = pane.searchQuery.trim()
        val isSearching = q.isNotEmpty() || pane.searchFileType != SearchFileType.ALL
        val scored = ArrayList<Pair<StorageNode, Int>>(items.size)

        for (node in items) {
            if (!isSearching && !pane.showHidden && node.isHidden) continue
            if (!matchesFileType(node, pane.searchFileType)) continue
            val matchPath = node.archiveInternalPath ?: node.path
            val res = FuzzyMatcher.scoreMatch(q, node.name, matchPath)
            if (res.matched) {
                scored.add(node to res.score)
            }
        }

        if (q.isNotEmpty()) {
            return scored.sortedWith(
                compareByDescending<Pair<StorageNode, Int>> { it.second }
                    .thenBy { !it.first.isDirectory }
                    .thenBy { it.first.name.lowercase() }
            ).map { it.first }
        }

        return sortNodesForPane(scored.map { it.first }, pane, foldersFirst)
    }

    private fun sortNodesForPane(
        items: List<StorageNode>,
        pane: PaneState,
        foldersFirst: Boolean
    ): List<StorageNode> {
        val comparator = Comparator<StorageNode> { a, b ->
            if (foldersFirst && a.isDirectory != b.isDirectory) {
                return@Comparator if (a.isDirectory) -1 else 1
            }
            val cmp = when (pane.sortField) {
                SortField.NAME -> a.name.compareTo(b.name, ignoreCase = true)
                SortField.SIZE -> a.size.compareTo(b.size)
                SortField.DATE -> a.lastModifiedMillis.compareTo(b.lastModifiedMillis)
                SortField.EXTENSION -> a.extension.compareTo(b.extension, ignoreCase = true)
                SortField.TYPE -> {
                    val tA = typeRank(a)
                    val tB = typeRank(b)
                    if (tA != tB) tA.compareTo(tB) else a.name.compareTo(b.name, ignoreCase = true)
                }
            }
            if (pane.sortAscending) cmp else -cmp
        }
        return items.sortedWith(comparator)
    }

    private fun matchesFileType(node: StorageNode, type: SearchFileType): Boolean = when (type) {
        SearchFileType.ALL -> true
        SearchFileType.ARCHIVES -> node.isArchive
        SearchFileType.APKS -> node.isApk
        SearchFileType.IMAGES -> node.isImage
        SearchFileType.VIDEOS -> node.isVideo
        SearchFileType.AUDIO -> node.isAudio
        SearchFileType.DOCUMENTS -> node.isDocument
        SearchFileType.CODE -> node.isTextOrCode
        SearchFileType.FOLDERS -> node.isDirectory
    }

    private fun typeRank(node: StorageNode): Int = when {
        node.isDirectory -> 0
        node.isArchive -> 1
        node.isApk -> 2
        node.isImage -> 3
        node.isVideo -> 4
        node.isTextOrCode -> 5
        else -> 6
    }

    fun navigateToPath(path: String, safUri: Uri? = null, paneIndex: Int = _activePaneIndex.value) {
        searchJobs[paneIndex]?.cancel()
        val primaryRoot = defaultRoot
        val allowRoot = settings.value.allowRootTraversal && shizukuStatus.value.permissionGranted
        val targetPath = if (!allowRoot && !path.startsWith(primaryRoot) && !path.startsWith("/storage/")) {
            primaryRoot
        } else {
            path
        }
        updatePane(paneIndex) {
            it.copy(
                currentPath = targetPath,
                safUri = safUri,
                archiveContext = null,
                selectedIds = emptySet(),
                searchQuery = "",
                searchFileType = SearchFileType.ALL,
                searchRecursive = false
            )
        }
        val currentRecents = _recentPaths.value.filterNot { it == targetPath }
        _recentPaths.value = (listOf(targetPath) + currentRecents).take(10)
        refreshPane(paneIndex)
    }

    fun navigateBreadcrumb(segment: BreadcrumbSegment, paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        if (segment.archiveInternalPrefix != null && pane.archiveContext != null) {
            val updatedArc = pane.archiveContext.copy(internalPrefix = segment.archiveInternalPrefix)
            updatePane(paneIndex) {
                it.copy(archiveContext = updatedArc, selectedIds = emptySet())
            }
            refreshPane(paneIndex)
        } else {
            navigateToPath(segment.targetPath, pane.safUri, paneIndex)
        }
    }

    fun navigateUp(paneIndex: Int = _activePaneIndex.value): Boolean {
        val pane = _panes.value.getOrNull(paneIndex) ?: return false
        val arc = pane.archiveContext
        if (arc != null) {
            val prefix = arc.internalPrefix.trim('/')
            if (prefix.isEmpty()) {
                val parent = File(arc.archivePath).parent ?: defaultRoot
                navigateToPath(parent, arc.safUri, paneIndex)
            } else {
                val parentInternal = prefix.substringBeforeLast('/', "")
                updatePane(paneIndex) {
                    it.copy(archiveContext = arc.copy(internalPrefix = parentInternal), selectedIds = emptySet())
                }
                refreshPane(paneIndex)
            }
            return true
        }
        val current = pane.currentPath
        val primaryRoot = defaultRoot
        val allowRoot = settings.value.allowRootTraversal && shizukuStatus.value.permissionGranted

        if (!allowRoot) {
            if (current == primaryRoot || current == "/storage/emulated/0" || current == "/storage/emulated/sdcard" || current == "/storage/emulated") {
                return false
            }
            val parent = File(current).parent ?: return false
            if (!parent.startsWith(primaryRoot) && parent != primaryRoot && !parent.startsWith("/storage/")) {
                return false
            }
            navigateToPath(parent, null, paneIndex)
            return true
        } else {
            if (current == "/") return false
            val parent = File(current).parent ?: return false
            navigateToPath(parent, null, paneIndex)
            return true
        }
    }

    fun onNodeClicked(node: StorageNode, paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        if (pane.hasSelection) {
            toggleSelection(node.id, paneIndex)
            return
        }
        if (node.backend == BackendKind.ARCHIVE_VIRTUAL && pane.archiveContext == null) {
            val containerPath = node.archiveContainerPath
            if (containerPath != null) {
                openArchiveSearchHit(node, containerPath, paneIndex)
                return
            }
        }
        if (node.isDirectory) {
            if (node.backend == BackendKind.ARCHIVE_VIRTUAL && pane.archiveContext != null) {
                val nextPrefix = node.archiveInternalPath.orEmpty()
                updatePane(paneIndex) {
                    it.copy(archiveContext = pane.archiveContext.copy(internalPrefix = nextPrefix))
                }
                refreshPane(paneIndex)
            } else {
                navigateToPath(node.path, node.safUri, paneIndex)
            }
            return
        }

        if (node.backend == BackendKind.ARCHIVE_VIRTUAL && pane.archiveContext != null) {
            openVirtualEntryPreview(pane.archiveContext, node)
            return
        }

        val fileBehavior = settings.value.fileTapBehavior
        if (!node.isArchive && !node.isApk && fileBehavior == com.arca.expressive.data.FileTapBehavior.SHOW_MENU) {
            _activeSheet.value = ActiveSheet.FileActions(node)
            return
        }
        if (!node.isArchive && !node.isApk && fileBehavior == com.arca.expressive.data.FileTapBehavior.OPEN_EXTERNAL) {
            openFileExternally(node)
            return
        }

        if (node.isApk) {
            openApkInspector(node)
            return
        }

        if (node.isImage) {
            openImageViewer(node, paneIndex)
            return
        }

        if (node.extension == "pdf") {
            _activeViewerNode.value = node
            _currentRoute.value = AppRoute.PDF_VIEWER
            return
        }

        if (node.extension == "docx") {
            _activeViewerNode.value = node
            _currentRoute.value = AppRoute.DOCX_VIEWER
            return
        }

        if (node.extension == "html" || node.extension == "htm") {
            _activeViewerNode.value = node
            _currentRoute.value = AppRoute.HTML_VIEWER
            return
        }

        if (node.isAudio) {
            _activeViewerNode.value = node
            _currentRoute.value = AppRoute.AUDIO_PLAYER
            return
        }

        if (node.isVideo) {
            openVideoPlayer(node, paneIndex)
            return
        }

        if (node.isArchive) {
            when (settings.value.archiveTapBehavior) {
                ArchiveTapBehavior.OPEN_IN_PLACE -> openArchiveInPlace(node, null, paneIndex)
                ArchiveTapBehavior.SHOW_MENU -> _activeSheet.value = ActiveSheet.ArchiveActions(node)
                ArchiveTapBehavior.EXTRACT_HERE -> extractHere(node, null)
            }
            return
        }

        if (node.isTextOrCode) {
            openCodeEditor(node)
            return
        }

        _activeSheet.value = ActiveSheet.FileActions(node)
    }

    fun openNodeLongClick(node: StorageNode, paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        if (pane.hasSelection) {
            toggleSelection(node.id, paneIndex)
            return
        }
        if (node.isDirectory) {
            _activeSheet.value = ActiveSheet.FolderActions(node)
        } else if (node.isApk) {
            openApkInspector(node)
        } else if (node.isImage) {
            _activeSheet.value = ActiveSheet.ImageActions(node)
        } else if (node.isArchive) {
            _activeSheet.value = ActiveSheet.ArchiveActions(node)
        } else {
            _activeSheet.value = ActiveSheet.FileActions(node)
        }
    }

    fun compressNodeQuick(node: StorageNode, format: String) {
        _activeSheet.value = null
        val prefs = settings.value
        val destDir = if (prefs.useArchiveFolder && prefs.defaultArchiveFolder.isNotBlank()) {
            prefs.defaultArchiveFolder.trimEnd('/')
        } else {
            File(node.path).parent ?: defaultRoot
        }
        val ext = if (format == "zip") "zip" else "7z"
        val outputPath = "$destDir/${node.name}.$ext"
        val spec = ArchiveJobSpec.Compress(
            title = "Compressing ${node.name}",
            outputPath = outputPath,
            sourcePaths = listOf(node.path),
            format = ext,
            level = if (ext == "zip") prefs.defaultZipLevel else prefs.default7zLevel,
            method = if (ext == "zip") "DEFLATE" else prefs.sevenZMethod.name,
            solid = if (ext == "7z") prefs.sevenZSolidMode else false,
            threads = prefs.workerThreads
        )
        enqueueJob(spec)
    }

    fun openArchiveInPlace(
        node: StorageNode,
        password: String? = null,
        paneIndex: Int = _activePaneIndex.value,
        initialInternalPrefix: String = ""
    ) {
        _activeSheet.value = null
        viewModelScope.launch {
            updatePane(paneIndex) { it.copy(isLoading = true) }
            try {
                val listing = storageRepository.openArchiveContext(
                    archivePath = node.path,
                    password = password,
                    encoding = settings.value.zipFilenameEncoding,
                    safUri = node.safUri
                )
                val arc = ArchiveContext(
                    archivePath = node.path,
                    internalPrefix = initialInternalPrefix.trim('/'),
                    format = listing.format,
                    password = password,
                    safUri = node.safUri,
                    allEntries = listing.entries
                )
                updatePane(paneIndex) {
                    it.copy(
                        currentPath = node.path,
                        archiveContext = arc,
                        selectedIds = emptySet(),
                        searchQuery = "",
                        searchFileType = SearchFileType.ALL,
                        searchRecursive = false,
                        isLoading = false
                    )
                }
                refreshPane(paneIndex)
            } catch (t: Throwable) {
                updatePane(paneIndex) { it.copy(isLoading = false) }
                if (t.message?.contains("Password", ignoreCase = true) == true) {
                    _activeSheet.value = ActiveSheet.PasswordPrompt(node, "BROWSE")
                } else {
                    showStatusPill(t.message ?: "Unable to open archive", StatusPillIcon.ERROR)
                }
            }
        }
    }

    private fun openArchiveSearchHit(
        node: StorageNode,
        containerPath: String,
        paneIndex: Int
    ) {
        val containerFile = File(containerPath)
        val containerNode = StorageNode(
            id = containerPath,
            name = containerFile.name.ifEmpty { containerPath },
            path = containerPath,
            isDirectory = false,
            size = if (containerFile.exists()) containerFile.length() else 0L,
            lastModifiedMillis = if (containerFile.exists()) containerFile.lastModified() else 0L,
            backend = storageRepository.resolveBackendForPath(containerPath)
        )
        val internalPath = node.archiveInternalPath.orEmpty().replace('\\', '/').trim('/')

        if (!node.isDirectory && node.isTextOrCode && internalPath.isNotEmpty()) {
            viewModelScope.launch {
                try {
                    val maxBytes = settings.value.directStreamThresholdMb.coerceIn(1, 64) * 1024 * 1024
                    val bytes = storageRepository.readArchiveEntryBytes(
                        archivePath = containerPath,
                        internalPath = internalPath,
                        password = null,
                        safUri = null,
                        maxBytes = maxBytes
                    )
                    _editorTitle.value = "${node.name} (${containerNode.name})"
                    _editorPath.value = null
                    _editorContent.value = bytes.decodeToString()
                    _editorReadOnly.value = true
                    _currentRoute.value = AppRoute.CODE_EDITOR
                } catch (t: Throwable) {
                    if (t.message?.contains("Password", ignoreCase = true) == true) {
                        _activeSheet.value = ActiveSheet.PasswordPrompt(containerNode, "BROWSE")
                    } else {
                        val parentPrefix = internalPath.substringBeforeLast('/', "")
                        openArchiveInPlace(containerNode, password = null, paneIndex = paneIndex, initialInternalPrefix = parentPrefix)
                    }
                }
            }
            return
        }

        val targetPrefix = if (node.isDirectory) {
            internalPath
        } else {
            internalPath.substringBeforeLast('/', "")
        }
        openArchiveInPlace(
            node = containerNode,
            password = null,
            paneIndex = paneIndex,
            initialInternalPrefix = targetPrefix
        )
    }

    private fun openVirtualEntryPreview(arc: ArchiveContext, node: StorageNode) {
        val internal = node.archiveInternalPath ?: return
        viewModelScope.launch {
            try {
                val maxBytes = settings.value.directStreamThresholdMb.coerceIn(1, 64) * 1024 * 1024
                val bytes = storageRepository.readArchiveEntryBytes(
                    archivePath = arc.archivePath,
                    internalPath = internal,
                    password = arc.password,
                    safUri = arc.safUri,
                    maxBytes = maxBytes
                )
                _editorTitle.value = "${node.name} (In-Archive)"
                _editorPath.value = null
                _editorContent.value = bytes.decodeToString()
                _editorReadOnly.value = true
                _currentRoute.value = AppRoute.CODE_EDITOR
            } catch (t: Throwable) {
                showStatusPill(t.message ?: "Failed to stream entry", StatusPillIcon.ERROR)
            }
        }
    }

    fun openImageViewer(node: StorageNode, paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex)
        val images = pane?.items?.filter { it.isImage && it.backend != BackendKind.ARCHIVE_VIRTUAL }
            ?.takeIf { it.isNotEmpty() } ?: listOf(node)
        val idx = images.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
        _imageViewerNodes.value = images
        _imageViewerIndex.value = idx
        _currentRoute.value = AppRoute.IMAGE_VIEWER
    }

    fun openVideoPlayer(node: StorageNode, paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex)
        val videos = pane?.items?.filter { it.isVideo && it.backend != BackendKind.ARCHIVE_VIRTUAL }
            ?.takeIf { it.isNotEmpty() } ?: listOf(node)
        val idx = videos.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
        _videoViewerNodes.value = videos
        _videoViewerIndex.value = idx
        _activeViewerNode.value = node
        _currentRoute.value = AppRoute.VIDEO_PLAYER
    }

    fun openCodeEditor(node: StorageNode) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val maxBytes = 2 * 1024 * 1024
                val rawBytes: ByteArray
                val totalLen: Long
                val isSafOrShizuku = node.safUri != null || node.backend == BackendKind.SHIZUKU
                if (isSafOrShizuku) {
                    val fd = storageRepository.fdBridge.openDetachedReadFd(node, storageRepository.shizukuBackend)
                    android.os.ParcelFileDescriptor.adoptFd(fd).use { pfd ->
                        java.io.FileInputStream(pfd.fileDescriptor).use { fis ->
                            val buf = ByteArray(maxBytes)
                            val n = fis.read(buf)
                            rawBytes = if (n > 0) buf.copyOf(n) else ByteArray(0)
                            totalLen = if (n == maxBytes) (maxBytes + 1L) else rawBytes.size.toLong()
                        }
                    }
                } else {
                    val file = File(node.path)
                    totalLen = file.length()
                    rawBytes = file.inputStream().use { fis ->
                        val toRead = totalLen.coerceAtMost(maxBytes.toLong()).toInt()
                        val buf = ByteArray(toRead)
                        var offset = 0
                        while (offset < toRead) {
                            val r = fis.read(buf, offset, toRead - offset)
                            if (r <= 0) break
                            offset += r
                        }
                        if (offset == buf.size) buf else buf.copyOf(offset)
                    }
                }
                val truncated = totalLen > maxBytes
                val text = rawBytes.decodeToString()
                _editorTitle.value = if (truncated) "${node.name} (Truncated at 2 MB)" else node.name
                _editorPath.value = if (truncated || isSafOrShizuku) null else node.path
                _editorContent.value = text
                _editorReadOnly.value = truncated || isSafOrShizuku
                _currentRoute.value = AppRoute.CODE_EDITOR
            } catch (t: Throwable) {
                showStatusPill(t.message ?: "Cannot open file", StatusPillIcon.ERROR)
            }
        }
    }

    fun saveEditorContent(newText: String) {
        val path = _editorPath.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                File(path).writeText(newText)
            }.onSuccess {
                _editorContent.value = newText
                showStatusPill("Saved ${File(path).name}", StatusPillIcon.CHECK)
                refreshPane(silent = true)
            }.onFailure {
                showStatusPill("Save failed: ${it.message}", StatusPillIcon.ERROR)
            }
        }
    }

    fun toggleSelection(nodeId: String, paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { pane ->
            val next = if (nodeId in pane.selectedIds) pane.selectedIds - nodeId else pane.selectedIds + nodeId
            pane.copy(selectedIds = next)
        }
    }

    fun selectAll(paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { pane ->
            pane.copy(selectedIds = pane.items.map { it.id }.toSet())
        }
    }

    fun invertSelection(paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { pane ->
            val all = pane.items.map { it.id }.toSet()
            pane.copy(selectedIds = all - pane.selectedIds)
        }
    }

    fun clearSelection(paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { it.copy(selectedIds = emptySet()) }
    }

    fun activateSearch(paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { it.copy(searchRecursive = true) }
    }

    fun updateSearchQuery(query: String, paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { it.copy(searchQuery = query) }
        val pane = _panes.value.getOrNull(paneIndex)
        val isSearching = query.isNotBlank() || (pane?.searchFileType ?: SearchFileType.ALL) != SearchFileType.ALL
        if (isSearching && pane?.searchRecursive == true) {
            refreshPane(paneIndex, debounceSearchMs = 160L)
        } else {
            refreshPane(paneIndex)
        }
    }

    fun updateSearchFileType(fileType: SearchFileType, paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { it.copy(searchFileType = fileType) }
        refreshPane(paneIndex)
    }

    fun toggleSearchRecursive(paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { it.copy(searchRecursive = !it.searchRecursive) }
        refreshPane(paneIndex)
    }

    fun toggleSearchInArchives(paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { it.copy(searchInArchives = !it.searchInArchives) }
        val pane = _panes.value.getOrNull(paneIndex)
        val isSearching = pane != null && (pane.searchQuery.isNotBlank() || pane.searchFileType != SearchFileType.ALL)
        if (isSearching) {
            refreshPane(paneIndex)
        }
    }

    fun clearSearch(paneIndex: Int = _activePaneIndex.value) {
        searchJobs[paneIndex]?.cancel()
        updatePane(paneIndex) {
            it.copy(searchQuery = "", searchFileType = SearchFileType.ALL, searchRecursive = false)
        }
        refreshPane(paneIndex)
    }

    fun setSort(field: SortField, paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { pane ->
            val asc = if (pane.sortField == field) !pane.sortAscending else true
            pane.copy(sortField = field, sortAscending = asc)
        }
        refreshPane(paneIndex)
    }

    fun toggleSortDirection(paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { it.copy(sortAscending = !it.sortAscending) }
        refreshPane(paneIndex)
    }

    fun toggleHiddenFiles(paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { it.copy(showHidden = !it.showHidden) }
        refreshPane(paneIndex)
    }

    fun toggleGridLayout(paneIndex: Int = _activePaneIndex.value) {
        updatePane(paneIndex) { it.copy(isGrid = !it.isGrid) }
    }

    fun setClipboard(
        mode: ClipboardMode,
        paneIndex: Int = _activePaneIndex.value,
        explicitNodes: List<StorageNode>? = null
    ) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        val nodes = explicitNodes ?: pane.selectedNodes
        if (nodes.isEmpty()) return
        _clipboard.value = ClipboardState(mode, nodes, pane.currentPath)
        clearSelection(paneIndex)
        val actionWord = if (mode == ClipboardMode.COPY) "copy" else "move"
        val noun = if (nodes.size == 1) "item" else "items"
        showStatusPill("${nodes.size} $noun ready to $actionWord", StatusPillIcon.INFO, durationMs = 2000L)
    }

    fun clearClipboardAndSelection(paneIndex: Int = _activePaneIndex.value) {
        _clipboard.value = null
        clearSelection(paneIndex)
    }

    fun pasteClipboard(targetPaneIndex: Int = _activePaneIndex.value) {
        val clip = _clipboard.value ?: return
        val targetPane = _panes.value.getOrNull(targetPaneIndex) ?: return
        if (targetPane.isInArchive && targetPane.archiveContext != null) {
            val pairs = clip.items.map { it.path to it.name }
            enqueueJob(
                ArchiveJobSpec.ModifyArchive(
                    title = "Adding to ${File(targetPane.archiveContext.archivePath).name}",
                    archivePath = targetPane.archiveContext.archivePath,
                    addPairs = pairs,
                    password = targetPane.archiveContext.password
                )
            )
            _clipboard.value = null
            clearSelection(targetPaneIndex)
            showStatusPill("Adding ${clip.items.size} item(s) to archive", StatusPillIcon.ARCHIVE)
            return
        }
        val policy = settings.value.overwritePolicy
        val askConflicts = settings.value.interactivePaste && policy == OverwritePolicy.ASK
        viewModelScope.launch {
            val conflicts = if (askConflicts) {
                withContext(Dispatchers.IO) {
                    clip.items.map { it.name }.filter { File(targetPane.currentPath, it).exists() }
                }
            } else emptyList()

            if (askConflicts && conflicts.isNotEmpty()) {
                _activeSheet.value = ActiveSheet.OverwriteConflict(
                    pendingSources = clip.items,
                    destDir = targetPane.currentPath,
                    move = clip.mode == ClipboardMode.MOVE,
                    conflictingNames = conflicts
                )
                return@launch
            }
            enqueueJob(
                ArchiveJobSpec.CopyOrMove(
                    title = if (clip.mode == ClipboardMode.MOVE) "Moving items" else "Copying items",
                    sources = clip.items,
                    destDir = targetPane.currentPath,
                    move = clip.mode == ClipboardMode.MOVE,
                    bufferSizeBytes = settings.value.ioBufferSizeKb * 1024,
                    overwritePolicy = policy
                )
            )
            _clipboard.value = null
            clearSelection(targetPaneIndex)
        }
    }

    fun resolveOverwriteConflict(chosenPolicy: OverwritePolicy, paneIndex: Int = _activePaneIndex.value) {
        val conflict = _activeSheet.value as? ActiveSheet.OverwriteConflict ?: return
        _activeSheet.value = null
        enqueueJob(
            ArchiveJobSpec.CopyOrMove(
                title = if (conflict.move) "Moving items" else "Copying items",
                sources = conflict.pendingSources,
                destDir = conflict.destDir,
                move = conflict.move,
                bufferSizeBytes = settings.value.ioBufferSizeKb * 1024,
                overwritePolicy = chosenPolicy
            )
        )
        _clipboard.value = null
        clearSelection(paneIndex)
    }

    fun moveSelectedToOtherPane(fromPaneIndex: Int = _activePaneIndex.value) {
        val fromPane = _panes.value.getOrNull(fromPaneIndex) ?: return
        val toPaneIndex = if (fromPaneIndex == 0) 1 else 0
        val items = fromPane.selectedNodes
        if (items.isEmpty()) return
        moveNodesToPane(items, toPaneIndex, clearSourcePaneIndex = fromPaneIndex)
    }

    fun moveNodesByIdsToPane(
        nodePaths: List<String>,
        sourcePaneIndex: Int,
        targetPaneIndex: Int
    ) {
        if (sourcePaneIndex == targetPaneIndex) return
        val fromPane = _panes.value.getOrNull(sourcePaneIndex) ?: return
        val pathSet = nodePaths.toSet()
        val matched = fromPane.items.filter { it.path in pathSet }
        if (matched.isEmpty()) return
        moveNodesToPane(matched, targetPaneIndex, clearSourcePaneIndex = sourcePaneIndex)
    }

    private fun moveNodesToPane(
        items: List<StorageNode>,
        toPaneIndex: Int,
        clearSourcePaneIndex: Int? = null
    ) {
        val toPane = _panes.value.getOrNull(toPaneIndex) ?: return
        if (toPane.isInArchive) {
            val arc = toPane.archiveContext
            if (arc != null) {
                enqueueJob(
                    ArchiveJobSpec.ModifyArchive(
                        title = "Adding ${items.size} item(s) to ${File(arc.archivePath).name}",
                        archivePath = arc.archivePath,
                        addPairs = items.map { it.path to it.name },
                        password = arc.password
                    )
                )
                clearSourcePaneIndex?.let { clearSelection(it) }
            } else {
                showStatusPill("Cannot drop directly into virtual archive folder", StatusPillIcon.WARNING)
            }
            return
        }
        enqueueJob(
            ArchiveJobSpec.CopyOrMove(
                title = "Moving ${items.size} item(s) to ${File(toPane.currentPath).name}",
                sources = items,
                destDir = toPane.currentPath,
                move = true,
                bufferSizeBytes = settings.value.ioBufferSizeKb * 1024,
                overwritePolicy = settings.value.overwritePolicy
            )
        )
        clearSourcePaneIndex?.let { clearSelection(it) }
    }

    fun requestDeleteSelected(paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        val nodes = pane.selectedNodes
        if (nodes.isEmpty()) return
        _activeSheet.value = ActiveSheet.DeleteConfirm(nodes, pane.isInArchive)
    }

    fun requestDeleteSingleNode(node: StorageNode) {
        _activeSheet.value = ActiveSheet.DeleteConfirm(
            nodes = listOf(node),
            isInArchive = node.backend == BackendKind.ARCHIVE_VIRTUAL
        )
    }

    fun confirmDelete(
        nodes: List<StorageNode>,
        paneIndex: Int = _activePaneIndex.value,
        permanent: Boolean = false
    ) {
        _activeSheet.value = null
        if (nodes.isEmpty()) return
        val pane = _panes.value.getOrNull(paneIndex)
        if (pane?.archiveContext != null && nodes.any { it.backend == BackendKind.ARCHIVE_VIRTUAL }) {
            val internalDeletes = nodes.mapNotNull { it.archiveInternalPath }
            enqueueJob(
                ArchiveJobSpec.ModifyArchive(
                    title = "Removing entries from ${File(pane.archiveContext.archivePath).name}",
                    archivePath = pane.archiveContext.archivePath,
                    deleteEntries = internalDeletes,
                    password = pane.archiveContext.password
                )
            )
            clearSelection(paneIndex)
            return
        }

        viewModelScope.launch {
            val canTrash = !permanent && nodes.all { it.backend == BackendKind.POSIX }
            if (canTrash) {
                val moved = trashManager.moveToTrash(nodes)
                _trashItems.value = trashManager.listItems()
                clearSelection(paneIndex)
                refreshPane(paneIndex, silent = true)
                if (moved > 0) {
                    showStatusPill("Moved $moved item(s) to Trash", StatusPillIcon.DELETE)
                } else {
                    showStatusPill("Some items could not be moved to Trash", StatusPillIcon.ERROR)
                }
            } else {
                val ok = storageRepository.deleteNodes(nodes)
                if (ok) {
                    viewModelScope.launch(Dispatchers.IO) {
                        nodes.forEach { runCatching { searchIndexStore.removePath(it.path) } }
                    }
                }
                clearSelection(paneIndex)
                refreshPane(paneIndex, silent = true)
                if (ok) {
                    showStatusPill("Deleted ${nodes.size} item(s)", StatusPillIcon.DELETE)
                } else {
                    showStatusPill("Some items could not be deleted", StatusPillIcon.ERROR)
                }
            }
        }
    }

    fun deleteSelected(paneIndex: Int = _activePaneIndex.value) {
        requestDeleteSelected(paneIndex)
    }

    fun createNewFolder(name: String, paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            val target = "${pane.currentPath.trimEnd('/')}/$name"
            val ok = storageRepository.createFolder(target, pane.safUri, name)
            refreshPane(paneIndex, silent = true)
            if (ok) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { searchIndexStore.upsertSingleFile(File(target)) }
                }
                notifyMediaScanner(target)
                showStatusPill("Created folder \"$name\"", StatusPillIcon.CHECK)
            } else {
                showStatusPill("Failed to create folder", StatusPillIcon.ERROR)
            }
        }
    }

    fun createNewFile(name: String, paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            val target = "${pane.currentPath.trimEnd('/')}/$name"
            val ok = storageRepository.createFile(target, pane.safUri, name)
            refreshPane(paneIndex, silent = true)
            if (ok) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { searchIndexStore.upsertSingleFile(File(target)) }
                }
                notifyMediaScanner(target)
                showStatusPill("Created file \"$name\"", StatusPillIcon.CHECK)
            } else {
                showStatusPill("Failed to create file", StatusPillIcon.ERROR)
            }
        }
    }

    fun openCreateArchiveSheetForNodes(nodes: List<StorageNode>, paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        val prefs = settings.value
        val destDir = if (prefs.useArchiveFolder && prefs.defaultArchiveFolder.isNotBlank()) {
            prefs.defaultArchiveFolder.trimEnd('/')
        } else {
            pane.currentPath
        }
        val available = pane.items.filter { it.backend != BackendKind.ARCHIVE_VIRTUAL }
        _activeSheet.value = ActiveSheet.CreateArchive(
            sources = nodes,
            availableItems = available,
            destDir = destDir
        )
    }

    fun openCreateArchiveSheet(paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        openCreateArchiveSheetForNodes(pane.selectedNodes, paneIndex)
    }

    fun openExtractToPicker(node: StorageNode) {
        _activeSheet.value = ActiveSheet.ExtractToPicker(node)
    }

    fun openFileInfoSheet(node: StorageNode) {
        _hashResult.value = null
        folderSizeJob?.cancel()
        _folderSizeInfo.value = null
        _activeSheet.value = ActiveSheet.FileInfoAndHash(node)
        if (node.isDirectory) {
            computeFolderSize(node)
        }
    }

    private fun computeFolderSize(node: StorageNode) {
        val activePane = _panes.value.getOrNull(_activePaneIndex.value)
        val arcContext = if (node.backend == BackendKind.ARCHIVE_VIRTUAL) activePane?.archiveContext else null

        if (arcContext != null) {
            val prefix = node.archiveInternalPath.orEmpty().trim('/').let { if (it.isEmpty()) "" else "$it/" }
            var totalBytes = 0L
            var files = 0
            var folders = 0
            for (ent in arcContext.allEntries) {
                val clean = ent.path.replace('\\', '/').trimStart('/')
                if (prefix.isEmpty() || clean.startsWith(prefix)) {
                    if (ent.isDir) folders++ else {
                        files++
                        totalBytes += ent.size.coerceAtLeast(0L)
                    }
                }
            }
            _folderSizeInfo.value = FolderSizeInfo(
                totalBytes = totalBytes,
                fileCount = files,
                folderCount = folders,
                isCalculating = false
            )
            return
        }

        _folderSizeInfo.value = FolderSizeInfo(isCalculating = true)
        folderSizeJob = viewModelScope.launch(Dispatchers.IO) {
            var totalBytes = 0L
            var fileCount = 0
            var folderCount = 0
            var visited = 0
            val stack = ArrayDeque<File>()
            val root = File(node.path)
            if (root.exists() && root.canRead()) {
                stack.addLast(root)
                while (stack.isNotEmpty() && isActive) {
                    val dir = stack.removeFirst()
                    val children = dir.listFiles() ?: continue
                    for (child in children) {
                        if (!isActive) break
                        visited++
                        if (child.isDirectory) {
                            val isSymlink = runCatching {
                                java.nio.file.Files.isSymbolicLink(child.toPath())
                            }.getOrDefault(false)
                            if (!isSymlink) {
                                folderCount++
                                stack.addLast(child)
                            }
                        } else {
                            fileCount++
                            totalBytes += child.length().coerceAtLeast(0L)
                        }
                        if (visited % 250 == 0) {
                            _folderSizeInfo.value = FolderSizeInfo(
                                totalBytes = totalBytes,
                                fileCount = fileCount,
                                folderCount = folderCount,
                                isCalculating = true
                            )
                        }
                    }
                }
            }
            if (isActive) {
                _folderSizeInfo.value = FolderSizeInfo(
                    totalBytes = totalBytes,
                    fileCount = fileCount,
                    folderCount = folderCount,
                    isCalculating = false
                )
            }
        }
    }

    fun computeHashes(node: StorageNode) {
        viewModelScope.launch(Dispatchers.IO) {
            _isComputingHash.value = true
            try {
                val fd = storageRepository.fdBridge.openDetachedReadFd(node, storageRepository.shizukuBackend)
                val opId = nativeEngine.createOperation()
                val res = nativeEngine.computeHashesFd(opId, fd)
                nativeEngine.releaseOperation(opId)
                _hashResult.value = res
            } catch (t: Throwable) {
                showStatusPill(t.message ?: "Hash calculation failed", StatusPillIcon.ERROR)
            } finally {
                _isComputingHash.value = false
            }
        }
    }

    fun openApkInspector(node: StorageNode) {
        _apkMetadata.value = null
        _activeSheet.value = ActiveSheet.ApkActions(node)
        viewModelScope.launch {
            try {
                val fd = storageRepository.fdBridge.openDetachedReadFd(node, storageRepository.shizukuBackend)
                val meta = apkInstallerManager.inspect(node.path, fd)
                _apkMetadata.value = meta
            } catch (t: Throwable) {
                showStatusPill(t.message ?: "APK inspection failed", StatusPillIcon.ERROR)
            }
        }
    }

    fun installApk(path: String) {
        viewModelScope.launch {
            runCatching {
                apkInstallerManager.installPackage(
                    path = path,
                    preferShizuku = settings.value.shizukuBridgeEnabled
                )
            }.onSuccess { ok ->
                if (!ok) {
                    showStatusPill("Failed to start installer", StatusPillIcon.ERROR)
                }
            }.onFailure { err ->
                showStatusPill(err.message ?: "Installer failed", StatusPillIcon.ERROR)
            }
        }
    }

    fun openBatchRenameSheet(paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex) ?: return
        if (pane.selectedNodes.isEmpty()) return
        _activeSheet.value = ActiveSheet.BatchRename(pane.selectedNodes)
    }

    fun applyBatchRename(renames: List<Pair<StorageNode, String>>, paneIndex: Int = _activePaneIndex.value) {
        viewModelScope.launch {
            var count = 0
            for ((node, newName) in renames) {
                if (newName.isNotBlank() && newName != node.name && storageRepository.renameNode(node, newName)) {
                    count++
                }
            }
            _activeSheet.value = null
            clearSelection(paneIndex)
            refreshPane(paneIndex, silent = true)
            showStatusPill("Renamed $count file(s)", StatusPillIcon.CHECK)
        }
    }

    fun openRenamePrompt(node: StorageNode) {
        _activeSheet.value = ActiveSheet.RenamePrompt(node)
    }

    fun deleteSingleNode(node: StorageNode, paneIndex: Int = _activePaneIndex.value) {
        requestDeleteSingleNode(node)
    }

    fun renameNodeSingle(node: StorageNode, newName: String, paneIndex: Int = _activePaneIndex.value) {
        if (newName.isBlank() || newName == node.name) {
            _activeSheet.value = null
            return
        }
        _activeSheet.value = null

        val parent = File(node.path).parent ?: ""
        val newPath = if (parent.isEmpty() || parent == "/") "/$newName" else "$parent/$newName"

        // Optimistic UI update so rename feels instant even if FUSE/MediaStore takes time
        updatePane(paneIndex) { pane ->
            val updated = pane.items.map { item ->
                if (item.id == node.id) {
                    item.copy(
                        id = if (item.backend == BackendKind.POSIX) newPath else item.id,
                        name = newName,
                        path = newPath,
                        isHidden = newName.startsWith(".")
                    )
                } else item
            }
            applyFilterAndSort(updated, pane, settings.value.foldersFirst).let { sorted ->
                pane.copy(items = sorted)
            }
        }

        viewModelScope.launch {
            val ok = storageRepository.renameNode(node, newName)
            if (ok) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching {
                        searchIndexStore.removePath(node.path)
                        searchIndexStore.upsertSingleFile(File(newPath))
                    }
                }
            }
            refreshPane(paneIndex, silent = true)
            if (!ok) {
                showStatusPill("Rename failed", StatusPillIcon.ERROR)
            }
        }
    }

    fun openFileExternally(node: StorageNode) {
        val uri = node.safUri ?: runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(node.path)
            )
        }.getOrNull() ?: return
        val mimeType = context.contentResolver.getType(uri) ?: node.mimeType()
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            openFileWithChooser(node)
        }
    }

    fun openFileWithChooser(node: StorageNode) {
        val uri = node.safUri ?: runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(node.path)
            )
        }.getOrNull() ?: return
        val mimeType = context.contentResolver.getType(uri)?.takeIf { it != "*/*" } ?: node.mimeType()
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Open ${node.name} with").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(chooser)
        }.onFailure {
            showStatusPill("No app available to open ${node.name}", StatusPillIcon.WARNING)
        }
    }

    fun shareNode(node: StorageNode) {
        val uri = node.safUri ?: runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(node.path)
            )
        }.getOrNull() ?: return
        val mimeType = context.contentResolver.getType(uri)?.takeIf { it != "*/*" } ?: node.mimeType()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${node.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(chooser)
        }.getOrNull()
    }

    fun extractHere(node: StorageNode, password: String? = null) {
        _activeSheet.value = null
        val dest = File(node.path).parent ?: defaultRoot
        enqueueJob(
            ArchiveJobSpec.Extract(
                title = "Extracting ${node.name}",
                archivePath = node.path,
                safUri = node.safUri,
                destDir = dest,
                password = password,
                encoding = settings.value.zipFilenameEncoding,
                overwrite = settings.value.overwritePolicy != OverwritePolicy.SKIP
            )
        )
    }

    fun extractToSubfolder(node: StorageNode, password: String? = null) {
        _activeSheet.value = null
        val parent = File(node.path).parent ?: defaultRoot
        val folderName = node.name.substringBeforeLast('.')
        val dest = "$parent/$folderName"
        enqueueJob(
            ArchiveJobSpec.Extract(
                title = "Extracting ${node.name}",
                archivePath = node.path,
                safUri = node.safUri,
                destDir = dest,
                password = password,
                encoding = settings.value.zipFilenameEncoding,
                overwrite = settings.value.overwritePolicy != OverwritePolicy.SKIP
            )
        )
    }

    fun extractToCustomPath(node: StorageNode, destDir: String, password: String? = null) {
        _activeSheet.value = null
        enqueueJob(
            ArchiveJobSpec.Extract(
                title = "Extracting ${node.name}",
                archivePath = node.path,
                safUri = node.safUri,
                destDir = destDir,
                password = password,
                encoding = settings.value.zipFilenameEncoding,
                overwrite = settings.value.overwritePolicy != OverwritePolicy.SKIP
            )
        )
    }

    fun testArchive(node: StorageNode, password: String? = null) {
        _activeSheet.value = null
        enqueueJob(
            ArchiveJobSpec.TestArchive(
                title = "Testing ${node.name}",
                archivePath = node.path,
                safUri = node.safUri,
                password = password,
                encoding = settings.value.zipFilenameEncoding
            )
        )
    }

    fun toggleBookmark(path: String) {
        viewModelScope.launch {
            settingsRepository.toggleBookmark(path)
        }
    }

    fun openStorageAnalyzer(paneIndex: Int = _activePaneIndex.value) {
        openStrata(paneIndex)
    }

    fun openStrata(paneIndex: Int = _activePaneIndex.value) {
        val pane = _panes.value.getOrNull(paneIndex)
        val candidate = pane?.archiveContext?.archivePath ?: pane?.currentPath ?: defaultRoot
        val candidateFile = File(candidate)
        val rootPath = if (pane?.archiveContext != null || !candidateFile.isDirectory) {
            candidateFile.parent?.takeIf { File(it).isDirectory } ?: defaultRoot
        } else {
            candidate
        }
        _strataExploreStack.value = listOf(rootPath)
        _strataReclaimResult.value = null
        _strataDuplicates.value = emptyList()
        _currentRoute.value = AppRoute.STORAGE_ANALYZER
        exploreStrataPath(rootPath, pushToStack = false)
    }

    fun exploreStrataPath(rootPath: String, pushToStack: Boolean = true) {
        if (pushToStack) {
            val cur = _strataExploreStack.value
            if (cur.lastOrNull() != rootPath) {
                _strataExploreStack.value = cur + rootPath
            }
        }
        strataExploreJob?.cancel()
        strataExploreJob = viewModelScope.launch {
            _isStrataExploring.value = true
            try {
                val res = strataEngine.analyzeDirectory(
                    rootPath = rootPath,
                    excludedScanPaths = settings.value.excludedScanPaths,
                    primaryRoot = defaultRoot
                )
                _strataAnalysis.value = res
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                showStatusPill(t.message ?: "Strata scan failed", StatusPillIcon.ERROR)
            } finally {
                _isStrataExploring.value = false
            }
        }
    }

    fun popStrataExploreTo(index: Int) {
        val stack = _strataExploreStack.value
        if (index !in stack.indices) return
        val trimmed = stack.take(index + 1)
        _strataExploreStack.value = trimmed
        exploreStrataPath(trimmed.last(), pushToStack = false)
    }

    fun popStrataExplorePath() {
        val stack = _strataExploreStack.value
        if (stack.size <= 1) return
        val trimmed = stack.dropLast(1)
        _strataExploreStack.value = trimmed
        exploreStrataPath(trimmed.last(), pushToStack = false)
    }

    fun runStrataReclaimScan(
        rootPath: String,
        staleDaysOverride: Int? = null,
        includeProtectedOverride: Boolean? = null
    ) {
        strataReclaimJob?.cancel()
        strataReclaimJob = viewModelScope.launch {
            _isStrataScanningReclaim.value = true
            try {
                val prefs = settings.value
                val res = strataEngine.scanReclaimables(
                    rootPath = rootPath,
                    staleDaysThreshold = staleDaysOverride ?: prefs.staleFileDaysThreshold,
                    userProtectedPaths = prefs.protectedPaths,
                    excludedScanPaths = prefs.excludedScanPaths,
                    primaryRoot = defaultRoot,
                    includeProtectedFolders = includeProtectedOverride ?: prefs.includeProtectedInCleaner
                )
                _strataReclaimResult.value = res
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                showStatusPill(t.message ?: "Strata scan failed", StatusPillIcon.ERROR)
            } finally {
                _isStrataScanningReclaim.value = false
            }
        }
    }

    fun runStrataDuplicateScan(rootPath: String, minSizeBytes: Long = 1024L) {
        strataDupJob?.cancel()
        strataDupJob = viewModelScope.launch {
            _isStrataScanningDuplicates.value = true
            try {
                val prefs = settings.value
                val groups = strataEngine.findDuplicates(
                    rootPath = rootPath,
                    minSizeBytes = minSizeBytes,
                    userProtectedPaths = prefs.protectedPaths,
                    excludedScanPaths = prefs.excludedScanPaths,
                    primaryRoot = defaultRoot
                )
                _strataDuplicates.value = groups
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                showStatusPill(t.message ?: "Strata scan failed", StatusPillIcon.ERROR)
            } finally {
                _isStrataScanningDuplicates.value = false
            }
        }
    }

    fun updateStrataStaleDays(days: Int, rootPath: String) {
        viewModelScope.launch {
            settingsRepository.setStaleFileDaysThreshold(days)
            runStrataReclaimScan(rootPath, staleDaysOverride = days)
        }
    }

    fun setIncludeProtectedInCleaner(include: Boolean, rootPath: String) {
        viewModelScope.launch {
            settingsRepository.setIncludeProtectedInCleaner(include)
            runStrataReclaimScan(rootPath, includeProtectedOverride = include)
        }
    }

    fun toggleProtectedPath(path: String) {
        viewModelScope.launch {
            val wasProtected = path in settings.value.protectedPaths
            settingsRepository.toggleProtectedPath(path)
            showStatusPill(
                if (wasProtected) "Removed cleanup protection" else "Protected from cleanup",
                StatusPillIcon.CHECK
            )
        }
    }

    fun toggleExcludedScanPath(path: String) {
        viewModelScope.launch {
            val wasExcluded = path in settings.value.excludedScanPaths
            settingsRepository.toggleExcludedScanPath(path)
            showStatusPill(
                if (wasExcluded) "Included in Strata scans" else "Excluded from Strata scans",
                StatusPillIcon.CHECK
            )
        }
    }

    fun executeStrataDeletePlan(plan: StrataDeletePlan, currentExploreRoot: String) {
        viewModelScope.launch(Dispatchers.IO) {
            var affectedCount = 0
            var failedCount = 0

            if (plan.clearAppCache) {
                affectedCount += androidAppCacheProvider.clearCache()
            }

            val directTargets = plan.items.filter { it.requiresDirectRemoval }
            val posixTargets = plan.items.filterNot { it.requiresDirectRemoval }

            if (directTargets.isNotEmpty()) {
                val directNodes = directTargets.map { target ->
                    StorageNode(
                        id = "shizuku:${target.path}",
                        name = target.name,
                        path = target.path,
                        isDirectory = target.isDirectory,
                        size = target.sizeBytes,
                        lastModifiedMillis = 0L,
                        backend = BackendKind.SHIZUKU
                    )
                }
                val ok = storageRepository.deleteNodes(directNodes)
                if (ok) {
                    affectedCount += directNodes.size
                } else {
                    failedCount += directNodes.size
                }
            }

            if (posixTargets.isNotEmpty()) {
                if (plan.deletePermanently) {
                    for (target in posixTargets) {
                        if (deleteFileSafely(File(target.path))) {
                            affectedCount++
                        } else {
                            failedCount++
                        }
                    }
                } else {
                    val report = trashManager.movePathsToTrash(posixTargets.map { it.path })
                    affectedCount += report.movedCount
                    failedCount += report.failedPaths.size
                    _trashItems.value = trashManager.listItems()
                }
            }

            val msg = when {
                failedCount > 0 && affectedCount == 0 -> "Strata could not remove selected items"
                failedCount > 0 -> "Processed $affectedCount item(s) • $failedCount failed"
                plan.deletePermanently -> "Deleted $affectedCount item(s) permanently"
                else -> "Moved $affectedCount item(s) to Recycle Bin"
            }
            val icon = if (failedCount > 0) StatusPillIcon.WARNING else StatusPillIcon.DELETE
            showStatusPill(msg, icon)

            exploreStrataPath(currentExploreRoot, pushToStack = false)
            runStrataReclaimScan(currentExploreRoot)
            if (_strataDuplicates.value.isNotEmpty()) {
                runStrataDuplicateScan(currentExploreRoot)
            }
            refreshPane(0, silent = true)
            refreshPane(1, silent = true)
        }
    }

    private fun deleteFileSafely(file: File): Boolean {
        val isSym = runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)
        if (isSym) {
            return runCatching { Files.deleteIfExists(file.toPath()) }.getOrDefault(file.delete())
        }
        if (!file.exists()) return true
        if (file.isDirectory) {
            val children = file.listFiles() ?: return false
            for (child in children) {
                if (!deleteFileSafely(child)) return false
            }
        }
        return file.delete()
    }

    fun toggleOperationPause() = boundService?.togglePause()
    fun cancelOperation() = boundService?.cancelCurrent()
    fun clearOperationBanner() = boundService?.clearBanner()

    fun requestShizukuPermission() = storageRepository.shizukuBackend.requestPermission()
    fun refreshShizuku() = storageRepository.shizukuBackend.refreshStatus()

    private inline fun updatePane(index: Int, transform: (PaneState) -> PaneState) {
        _panes.update { current ->
            if (index !in current.indices) current
            else current.toMutableList().apply { this[index] = transform(this[index]) }
        }
    }

    fun markVersionSeen(versionCode: Int) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(lastSeenVersionCode = versionCode) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        folderSizeJob?.cancel()
        strataExploreJob?.cancel()
        strataReclaimJob?.cancel()
        strataDupJob?.cancel()
        refreshJobs.forEachIndexed { idx, job ->
            job?.cancel()
            refreshJobs[idx] = null
        }
        searchJobs.forEachIndexed { idx, job ->
            job?.cancel()
            searchJobs[idx] = null
        }
        watchDebounceJobs.forEachIndexed { idx, job ->
            job?.cancel()
            watchDebounceJobs[idx] = null
        }
        dirWatchers.forEachIndexed { idx, observer ->
            observer?.stopWatching()
            dirWatchers[idx] = null
        }
        runCatching { context.unbindService(serviceConnection) }.getOrNull()
    }
}
