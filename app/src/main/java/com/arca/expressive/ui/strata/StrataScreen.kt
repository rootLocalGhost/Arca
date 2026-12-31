package com.arca.expressive.ui.strata

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.arca.expressive.ApkIconRequest
import com.arca.expressive.strata.DuplicateKeepHelper
import com.arca.expressive.strata.DuplicateKeepStrategy
import com.arca.expressive.strata.PathProtectionPolicy
import com.arca.expressive.strata.StrataDeletePlan
import com.arca.expressive.strata.StrataDeleteTarget
import com.arca.expressive.strata.StrataDrillItem
import com.arca.expressive.strata.StrataDuplicateGroup
import com.arca.expressive.strata.StrataFolderAnalysis
import com.arca.expressive.strata.StrataReclaimCategory
import com.arca.expressive.strata.StrataReclaimItem
import com.arca.expressive.strata.StrataReclaimResult
import com.arca.expressive.ui.util.formatBytes
import com.arca.expressive.ui.util.formatFriendlyParent
import com.arca.expressive.ui.util.formatFriendlyPath
import com.arca.expressive.ui.util.formatTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class StrataBreakdownCategory(
    val label: String,
    val bytes: Long,
    val color: Color,
    val shape: Shape,
    val icon: ImageVector
)

private enum class StrataTab(val label: String, val icon: ImageVector) {
    OVERVIEW("Overview", Icons.Rounded.Dashboard),
    TREE("Tree", Icons.Rounded.AccountTree),
    CLEANER("Cleaner", Icons.Rounded.CleaningServices),
    DUPLICATES("Duplicates", Icons.Rounded.FileCopy)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StrataScreen(
    primaryRoot: String,
    exploreStack: List<String>,
    analysis: StrataFolderAnalysis?,
    reclaimResult: StrataReclaimResult?,
    duplicates: List<StrataDuplicateGroup>,
    isExploring: Boolean,
    isScanningReclaim: Boolean,
    isScanningDuplicates: Boolean,
    protectedPaths: Set<String>,
    excludedScanPaths: Set<String>,
    staleDaysThreshold: Int,
    includeProtectedInCleaner: Boolean = false,
    onExploreDrillDown: (String) -> Unit,
    onExplorePopTo: (Int) -> Unit,
    onExplorePop: () -> Unit,
    onRefreshExplore: (String) -> Unit,
    onScanReclaim: (String) -> Unit,
    onScanDuplicates: (String) -> Unit,
    onChangeStaleDays: (Int, String) -> Unit,
    onToggleIncludeProtected: (Boolean, String) -> Unit = { _, _ -> },
    onExecuteDeletePlan: (StrataDeletePlan, String) -> Unit,
    onToggleProtectPath: (String) -> Unit,
    onToggleExcludePath: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(StrataTab.OVERVIEW) }
    var pendingDeletePlan by remember { mutableStateOf<StrataDeletePlan?>(null) }
    var showProtectionSheet by remember { mutableStateOf(false) }

    val currentExplorePath = exploreStack.lastOrNull() ?: analysis?.currentPath ?: primaryRoot

    // Trigger initial scans smoothly when tabs are opened
    LaunchedEffect(selectedTab, currentExplorePath) {
        when (selectedTab) {
            StrataTab.OVERVIEW -> {
                if (analysis == null && !isExploring) onRefreshExplore(currentExplorePath)
                if (reclaimResult == null && !isScanningReclaim) onScanReclaim(currentExplorePath)
            }
            StrataTab.TREE -> {
                if (analysis == null && !isExploring) onRefreshExplore(currentExplorePath)
            }
            StrataTab.CLEANER -> {
                if (reclaimResult == null && !isScanningReclaim) onScanReclaim(currentExplorePath)
            }
            StrataTab.DUPLICATES -> {
                if (duplicates.isEmpty() && !isScanningDuplicates) onScanDuplicates(currentExplorePath)
            }
        }
    }

    BackHandler {
        when {
            selectedTab == StrataTab.TREE && exploreStack.size > 1 -> onExplorePop()
            selectedTab != StrataTab.OVERVIEW -> selectedTab = StrataTab.OVERVIEW
            else -> onBack()
        }
    }

    val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Strata", fontWeight = FontWeight.ExtraBold)
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "System",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (selectedTab == StrataTab.TREE && exploreStack.size > 1) {
                                onExplorePop()
                            } else {
                                onBack()
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showProtectionSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Safeguards & Exclusions",
                            tint = if (protectedPaths.isNotEmpty() || excludedScanPaths.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = {
                            when (selectedTab) {
                                StrataTab.OVERVIEW -> {
                                    onRefreshExplore(currentExplorePath)
                                    onScanReclaim(currentExplorePath)
                                }
                                StrataTab.TREE -> onRefreshExplore(currentExplorePath)
                                StrataTab.CLEANER -> onScanReclaim(currentExplorePath)
                                StrataTab.DUPLICATES -> onScanDuplicates(currentExplorePath)
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Pill Tab Bar: Overview | Tree | Cleaner | Duplicates
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StrataTab.entries.forEach { tab ->
                        val active = selectedTab == tab
                        Surface(
                            onClick = { selectedTab = tab },
                            shape = CircleShape,
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    (fadeIn(fastEffects) + scaleIn(initialScale = 0.96f, animationSpec = fastSpatial))
                        .togetherWith(fadeOut(fastEffects) + scaleOut(targetScale = 0.96f, animationSpec = fastSpatial))
                        .using(SizeTransform(clip = false))
                },
                modifier = Modifier.fillMaxSize(),
                label = "strata_tab_switch"
            ) { tab ->
                when (tab) {
                    StrataTab.OVERVIEW -> StrataOverviewTab(
                        analysis = analysis,
                        reclaimResult = reclaimResult,
                        duplicates = duplicates,
                        isLoading = isExploring && analysis == null,
                        isScanningReclaim = isScanningReclaim,
                        onOpenTab = { selectedTab = it },
                        onDrillDown = { path ->
                            onExploreDrillDown(path)
                            selectedTab = StrataTab.TREE
                        },
                        onRescan = {
                            onRefreshExplore(currentExplorePath)
                            onScanReclaim(currentExplorePath)
                        }
                    )

                    StrataTab.TREE -> StrataTreeTab(
                        primaryRoot = primaryRoot,
                        exploreStack = exploreStack,
                        currentPath = currentExplorePath,
                        analysis = analysis,
                        isLoading = isExploring,
                        protectedPaths = protectedPaths,
                        excludedScanPaths = excludedScanPaths,
                        onDrillDown = onExploreDrillDown,
                        onPopTo = onExplorePopTo,
                        onRefresh = { onRefreshExplore(currentExplorePath) },
                        onOpenInBrowser = onOpenInBrowser,
                        onToggleProtect = onToggleProtectPath,
                        onToggleExclude = onToggleExcludePath
                    )

                    StrataTab.CLEANER -> StrataCleanerTab(
                        result = reclaimResult,
                        isScanning = isScanningReclaim,
                        staleDaysThreshold = staleDaysThreshold,
                        includeProtectedInCleaner = includeProtectedInCleaner,
                        protectedPaths = protectedPaths,
                        excludedScanPaths = excludedScanPaths,
                        primaryRoot = primaryRoot,
                        onRescan = { onScanReclaim(currentExplorePath) },
                        onChangeStaleDays = { days -> onChangeStaleDays(days, currentExplorePath) },
                        onToggleIncludeProtected = { include -> onToggleIncludeProtected(include, currentExplorePath) },
                        onReviewDelete = { pendingDeletePlan = it },
                        onToggleProtect = onToggleProtectPath,
                        onToggleExclude = onToggleExcludePath
                    )

                    StrataTab.DUPLICATES -> StrataDuplicatesTab(
                        groups = duplicates,
                        isScanning = isScanningDuplicates,
                        protectedPaths = protectedPaths,
                        excludedScanPaths = excludedScanPaths,
                        primaryRoot = primaryRoot,
                        onRescan = { onScanDuplicates(currentExplorePath) },
                        onReviewDelete = { pendingDeletePlan = it },
                        onToggleProtect = onToggleProtectPath,
                        onToggleExclude = onToggleExcludePath
                    )
                }
            }
        }
    }

    pendingDeletePlan?.let { plan ->
        StrataReviewDeleteSheet(
            initialPlan = plan,
            appCacheBytes = reclaimResult?.appCacheBytes ?: 0L,
            primaryRoot = primaryRoot,
            onDismiss = { pendingDeletePlan = null },
            onConfirm = { confirmedPlan ->
                pendingDeletePlan = null
                onExecuteDeletePlan(confirmedPlan, currentExplorePath)
            }
        )
    }

    if (showProtectionSheet) {
        StrataProtectionSheet(
            currentExplorePath = currentExplorePath,
            primaryRoot = primaryRoot,
            protectedPaths = protectedPaths,
            excludedScanPaths = excludedScanPaths,
            includeProtectedInCleaner = includeProtectedInCleaner,
            onToggleIncludeProtected = { include -> onToggleIncludeProtected(include, currentExplorePath) },
            onToggleProtectPath = onToggleProtectPath,
            onToggleExcludePath = onToggleExcludePath,
            onDismiss = { showProtectionSheet = false }
        )
    }
}

@Composable
private fun buildCategories(analysis: StrataFolderAnalysis): List<StrataBreakdownCategory> = listOf(
    StrataBreakdownCategory(
        "Archives", analysis.archivesBytes, MaterialTheme.colorScheme.primary,
        MaterialShapes.Cookie7Sided.toShape(), Icons.Rounded.FolderZip
    ),
    StrataBreakdownCategory(
        "Media", analysis.mediaBytes, MaterialTheme.colorScheme.tertiary,
        MaterialShapes.Clover4Leaf.toShape(), Icons.Rounded.Image
    ),
    StrataBreakdownCategory(
        "APKs", analysis.apksBytes, MaterialTheme.colorScheme.secondary,
        MaterialShapes.SoftBurst.toShape(), Icons.Rounded.Android
    ),
    StrataBreakdownCategory(
        "Docs", analysis.documentsBytes, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
        MaterialShapes.Arch.toShape(), Icons.Rounded.Description
    ),
    StrataBreakdownCategory(
        "Code", analysis.codeBytes, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f),
        MaterialShapes.Diamond.toShape(), Icons.Rounded.Code
    ),
    StrataBreakdownCategory(
        "Other", analysis.otherBytes, MaterialTheme.colorScheme.outline,
        MaterialShapes.Pill.toShape(), Icons.AutoMirrored.Rounded.InsertDriveFile
    )
)

/* -------------------------------------------------------------------------- */
/*                               1. OVERVIEW TAB                              */
/* -------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrataOverviewTab(
    analysis: StrataFolderAnalysis?,
    reclaimResult: StrataReclaimResult?,
    duplicates: List<StrataDuplicateGroup>,
    isLoading: Boolean,
    isScanningReclaim: Boolean,
    onOpenTab: (StrataTab) -> Unit,
    onDrillDown: (String) -> Unit,
    onRescan: () -> Unit
) {
    if (isLoading) {
        StrataLoadingState("Analyzing storage overview...")
        return
    }

    if (analysis == null) {
        StrataEmptyState(
            title = "Ready to map your storage",
            subtitle = "Inspect every layer, find safe junk, and detect exact duplicates.",
            actionLabel = "Start Scan",
            onAction = onRescan
        )
        return
    }

    val categories = buildCategories(analysis)
    val total = analysis.totalBytes.coerceAtLeast(1L)
    val reclaimableBytes = reclaimResult?.totalReclaimableBytes ?: 0L
    val dupWastedBytes = duplicates.sumOf { it.reclaimableBytes }
    val sweepAnim = remember(analysis.totalBytes) { Animatable(0f) }
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    LaunchedEffect(analysis.totalBytes) {
        sweepAnim.snapTo(0f)
        sweepAnim.animateTo(1f, animationSpec = spatialSpec)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Ring Card
        item {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        Box(
                            modifier = Modifier.size(124.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
                                drawArc(
                                    color = trackColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = stroke
                                )
                                var start = -90f
                                categories.forEach { cat ->
                                    val rawSweep = (cat.bytes.toFloat() / total.toFloat()) * 360f
                                    if (rawSweep > 3f) {
                                        val drawSweep = (rawSweep - 3f) * sweepAnim.value
                                        drawArc(
                                            color = cat.color,
                                            startAngle = start,
                                            sweepAngle = drawSweep.coerceAtLeast(0.5f),
                                            useCenter = false,
                                            style = stroke
                                        )
                                        start += rawSweep
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formatBytes(analysis.totalBytes),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Indexed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Reclaimable",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isScanningReclaim && reclaimResult == null) "Scanning..." else formatBytes(reclaimableBytes),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${analysis.fileCount} files • ${analysis.dirCount} folders",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(2.dp))
                            Button(
                                onClick = { onOpenTab(StrataTab.CLEANER) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clean Now", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Legend Chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(cat.shape)
                                            .background(cat.color)
                                    )
                                    Text(
                                        text = "${cat.label} • ${formatBytes(cat.bytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Action Stat Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OverviewStatCard(
                    title = "Storage Tree",
                    value = "${analysis.immediateChildren.size} items",
                    subtitle = "Drill down visually",
                    icon = Icons.Rounded.AccountTree,
                    shape = MaterialShapes.Cookie7Sided.toShape(),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { onOpenTab(StrataTab.TREE) },
                    modifier = Modifier.weight(1f)
                )
                OverviewStatCard(
                    title = "Duplicates",
                    value = if (duplicates.isEmpty()) "Scan" else formatBytes(dupWastedBytes),
                    subtitle = if (duplicates.isEmpty()) "Exact SHA-256" else "${duplicates.size} groups",
                    icon = Icons.Rounded.FileCopy,
                    shape = MaterialShapes.Clover4Leaf.toShape(),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { onOpenTab(StrataTab.DUPLICATES) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Top Space Consumers Preview
        if (analysis.immediateChildren.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Top Space Consumers",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(onClick = { onOpenTab(StrataTab.TREE) }) {
                        Text("View Tree")
                    }
                }
            }

            val topFolders = analysis.immediateChildren.take(5)
            val maxBytes = topFolders.maxOfOrNull { it.sizeBytes }?.coerceAtLeast(1L) ?: 1L
            itemsIndexed(topFolders, key = { _, it -> it.path }) { idx, folder ->
                val ratio = (folder.sizeBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.03f, 1f)
                SegmentedListItem(
                    onClick = { onDrillDown(folder.path) },
                    shapes = ListItemDefaults.segmentedShapes(idx, topFolders.size),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = {
                        Surface(
                            shape = MaterialShapes.Cookie6Sided.toShape(),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    supportingContent = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(ratio)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    },
                    trailingContent = {
                        Text(
                            text = formatBytes(folder.sizeBytes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    content = {
                        Text(folder.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                )
            }
        }
    }
}

@Composable
private fun OverviewStatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    shape: Shape,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = shape,
                color = contentColor.copy(alpha = 0.14f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                }
            }
            Text(title, style = MaterialTheme.typography.labelMedium, color = contentColor.copy(alpha = 0.85f))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = contentColor, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = contentColor.copy(alpha = 0.7f), maxLines = 1)
        }
    }
}

/* -------------------------------------------------------------------------- */
/*                                2. TREE TAB                                 */
/* -------------------------------------------------------------------------- */

@Composable
private fun StrataTreeTab(
    primaryRoot: String,
    exploreStack: List<String>,
    currentPath: String,
    analysis: StrataFolderAnalysis?,
    isLoading: Boolean,
    protectedPaths: Set<String>,
    excludedScanPaths: Set<String>,
    onDrillDown: (String) -> Unit,
    onPopTo: (Int) -> Unit,
    onRefresh: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onToggleProtect: (String) -> Unit,
    onToggleExclude: (String) -> Unit
) {
    var subView by remember { mutableIntStateOf(0) } // 0 = Tree, 1 = Largest Files, 2 = Largest Folders

    if (isLoading) {
        StrataLoadingState("Mapping folder tree...")
        return
    }

    if (analysis == null) {
        StrataEmptyState(
            title = "No tree data yet",
            subtitle = "Scan this folder to visualize nested storage consumption.",
            actionLabel = "Scan Tree",
            onAction = onRefresh
        )
        return
    }

    val entries: List<StrataDrillItem> = when (subView) {
        0 -> analysis.immediateChildren
        1 -> analysis.largestFiles
        else -> analysis.largestFolders
    }
    val parentTotal = analysis.totalBytes.coerceAtLeast(1L)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Breadcrumbs + Browser Shortcut
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val stack = exploreStack.ifEmpty { listOf(currentPath) }
                    stack.forEachIndexed { idx, path ->
                        val isLast = idx == stack.lastIndex
                        val label = if (idx == 0 && path == primaryRoot) "Internal" else File(path).name.ifEmpty { path }
                        Surface(
                            onClick = { if (!isLast) onPopTo(idx) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isLast) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                color = if (isLast) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        if (!isLast) {
                            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                FilledTonalButton(
                    onClick = { onOpenInBrowser(currentPath) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Sub-view filter chips
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = subView == 0, onClick = { subView = 0 }, label = { Text("Folder Tree") })
                FilterChip(selected = subView == 1, onClick = { subView = 1 }, label = { Text("Largest Files") })
                FilterChip(selected = subView == 2, onClick = { subView = 2 }, label = { Text("Largest Folders") })
            }
        }

        if (entries.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No entries found at this level.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            itemsIndexed(entries, key = { _, e -> e.path }) { idx, entry ->
                val share = (entry.sizeBytes.toFloat() / parentTotal.toFloat()).coerceIn(0f, 1f)
                val pct = (share * 100f).toInt()
                val isProt = entry.path in protectedPaths || PathProtectionPolicy.isProtected(entry.path, protectedPaths, primaryRoot)
                val isExcl = entry.path in excludedScanPaths
                var menuOpen by remember { mutableStateOf(false) }

                Surface(
                    onClick = {
                        if (entry.isDirectory) onDrillDown(entry.path) else onOpenInBrowser(File(entry.path).parent ?: currentPath)
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // Subtle proportional lime fill behind the row
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(18.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(share.coerceAtLeast(0.02f))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f))
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                contentDescription = null,
                                tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isProt) {
                                        Icon(Icons.Rounded.Shield, contentDescription = "Protected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                    }
                                    if (isExcl) {
                                        Icon(Icons.Rounded.FolderOff, contentDescription = "Excluded", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Text(
                                    text = "${formatBytes(entry.sizeBytes)} • $pct% of parent",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (entry.path in protectedPaths) "Unprotect" else "Protect from auto-clean") },
                                        leadingIcon = { Icon(Icons.Rounded.Shield, null) },
                                        onClick = { menuOpen = false; onToggleProtect(entry.path) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isExcl) "Include in scans" else "Exclude from scans") },
                                        leadingIcon = { Icon(Icons.Rounded.FolderOff, null) },
                                        onClick = { menuOpen = false; onToggleExclude(entry.path) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Open in Browser") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                                        onClick = { menuOpen = false; onOpenInBrowser(if (entry.isDirectory) entry.path else (File(entry.path).parent ?: currentPath)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/* -------------------------------------------------------------------------- */
/*                               3. CLEANER TAB                               */
/* -------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrataCleanerTab(
    result: StrataReclaimResult?,
    isScanning: Boolean,
    staleDaysThreshold: Int,
    includeProtectedInCleaner: Boolean,
    protectedPaths: Set<String>,
    excludedScanPaths: Set<String>,
    primaryRoot: String,
    onRescan: () -> Unit,
    onChangeStaleDays: (Int) -> Unit,
    onToggleIncludeProtected: (Boolean) -> Unit,
    onReviewDelete: (StrataDeletePlan) -> Unit,
    onToggleProtect: (String) -> Unit,
    onToggleExclude: (String) -> Unit
) {
    if (isScanning) {
        StrataLoadingState("Scanning safe-to-clean layers...")
        return
    }
    if (result == null) {
        StrataEmptyState(
            title = "Ready to clean safely",
            subtitle = "Every item is routed to your Recycle Bin by default with protected-folder guards.",
            actionLabel = "Scan Now",
            onAction = onRescan
        )
        return
    }

    val selectedPaths = remember(result) {
        val map = mutableStateMapOf<String, Boolean>()
        result.items.forEach { item ->
            val safe = item.category.safeByDefault &&
                !item.isProtected &&
                !PathProtectionPolicy.isProtected(item.path, protectedPaths, primaryRoot)
            if (safe) map[item.path] = true
        }
        map
    }
    var clearAppCache by remember(result) { mutableStateOf(result.appCacheBytes > 0L) }
    val expandedCats = remember {
        mutableStateMapOf<StrataReclaimCategory, Boolean>().apply {
            StrataReclaimCategory.entries.forEach { put(it, it.safeByDefault) }
        }
    }

    val selectedItems = result.items.filter { selectedPaths[it.path] == true }
    val selectedBytes = selectedItems.sumOf { it.sizeBytes } + if (clearAppCache) result.appCacheBytes else 0L
    val selectedCount = selectedItems.size + if (clearAppCache && result.appCacheBytes > 0L) 1 else 0
    val grouped = result.items.groupBy { it.category }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Reclaim Summary Card
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Total Reclaimable",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = formatBytes(result.totalReclaimableBytes),
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Surface(
                                shape = MaterialShapes.SoftBurst.toShape(),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.CleaningServices,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    result.items.forEach { item ->
                                        val safe = item.category.safeByDefault &&
                                            !item.isProtected &&
                                            !PathProtectionPolicy.isProtected(item.path, protectedPaths, primaryRoot)
                                        selectedPaths[item.path] = safe
                                    }
                                    clearAppCache = result.appCacheBytes > 0L
                                },
                                shape = CircleShape
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Select Safe")
                            }
                            OutlinedButton(
                                onClick = {
                                    selectedPaths.clear()
                                    clearAppCache = false
                                },
                                shape = CircleShape
                            ) {
                                Text("Clear All")
                            }
                        }
                    }
                }
            }

            // Stale Age Threshold Selector
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Stale age:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    listOf(30, 60, 90, 180).forEach { days ->
                        FilterChip(
                            selected = staleDaysThreshold == days,
                            onClick = { onChangeStaleDays(days) },
                            label = { Text("${days}d") },
                            shape = CircleShape
                        )
                    }
                }
            }

            // Protected Folders Scan Toggle (OFF by default — protected folders are not even walked)
            item {
                Surface(
                    onClick = { onToggleIncludeProtected(!includeProtectedInCleaner) },
                    shape = RoundedCornerShape(20.dp),
                    color = if (includeProtectedInCleaner) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (includeProtectedInCleaner) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Scan protected folders",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (includeProtectedInCleaner) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = if (includeProtectedInCleaner) {
                                    "Enabled — protected items are still never auto-selected"
                                } else {
                                    "Skipped completely for safety (DCIM, Documents, custom)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (includeProtectedInCleaner) {
                                    MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Switch(
                            checked = includeProtectedInCleaner,
                            onCheckedChange = onToggleIncludeProtected
                        )
                    }
                }
            }

            // Category Expandable Cards
            StrataReclaimCategory.entries.forEach { category ->
                val itemsForCat = grouped[category].orEmpty()
                val isAppCache = category == StrataReclaimCategory.APP_CACHE
                val catBytes = if (isAppCache) result.appCacheBytes else itemsForCat.sumOf { it.sizeBytes }
                if (catBytes <= 0L && itemsForCat.isEmpty()) return@forEach

                val expanded = expandedCats[category] == true

                item(key = "cat_${category.name}") {
                    val (shape, icon) = categoryVisuals(category)
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                onClick = { expandedCats[category] = !expanded },
                                shape = RoundedCornerShape(22.dp),
                                color = Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = shape,
                                        color = if (category.safeByDefault) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (category.safeByDefault) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(category.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (isAppCache) "Arca temp preview cache" else "${itemsForCat.size} item(s) • ${formatBytes(catBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isAppCache) {
                                        Checkbox(checked = clearAppCache, onCheckedChange = { clearAppCache = it })
                                    } else {
                                        Icon(
                                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (expanded) "Collapse" else "Expand"
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = expanded && !isAppCache && itemsForCat.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    itemsForCat.take(40).forEach { entry ->
                                        val isProt = entry.isProtected || PathProtectionPolicy.isProtected(entry.path, protectedPaths, primaryRoot)
                                        val checked = selectedPaths[entry.path] == true
                                        Surface(
                                            onClick = { selectedPaths[entry.path] = !checked },
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(checked = checked, onCheckedChange = { selectedPaths[entry.path] = it })
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text(entry.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        if (isProt) {
                                                            Icon(Icons.Rounded.Shield, contentDescription = "Protected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                                        }
                                                    }
                                                    Text(formatFriendlyPath(entry.path, primaryRoot), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Spacer(Modifier.width(6.dp))
                                                Text(formatBytes(entry.sizeBytes), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Bottom Clean Action Pill
        AnimatedVisibility(
            visible = selectedCount > 0,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Button(
                onClick = {
                    val targets = selectedItems.map { item ->
                        StrataDeleteTarget(
                            path = item.path,
                            name = item.name,
                            sizeBytes = item.sizeBytes,
                            isDirectory = item.isDirectory,
                            categoryLabel = item.category.title,
                            isProtected = item.isProtected || PathProtectionPolicy.isProtected(item.path, protectedPaths, primaryRoot),
                            requiresDirectRemoval = item.requiresDirectRemoval
                        )
                    }
                    onReviewDelete(
                        StrataDeletePlan(
                            items = targets,
                            clearAppCache = clearAppCache && result.appCacheBytes > 0L,
                            appCacheBytes = result.appCacheBytes,
                            deletePermanently = false
                        )
                    )
                },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Review & Clean ($selectedCount • ${formatBytes(selectedBytes)})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/* -------------------------------------------------------------------------- */
/*                              4. DUPLICATES TAB                             */
/* -------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrataDuplicatesTab(
    groups: List<StrataDuplicateGroup>,
    isScanning: Boolean,
    protectedPaths: Set<String>,
    excludedScanPaths: Set<String>,
    primaryRoot: String,
    onRescan: () -> Unit,
    onReviewDelete: (StrataDeletePlan) -> Unit,
    onToggleProtect: (String) -> Unit,
    onToggleExclude: (String) -> Unit
) {
    if (isScanning) {
        StrataLoadingState("Hashing files with SHA-256...")
        return
    }
    if (groups.isEmpty()) {
        StrataEmptyState(
            title = "No duplicates found",
            subtitle = "Run a 3-stage SHA-256 scan to spot exact copies safely.",
            actionLabel = "Scan Duplicates",
            onAction = onRescan
        )
        return
    }

    val selectedForRemoval = remember(groups) { mutableStateMapOf<String, Boolean>() }
    val wastedBytes = groups.sumOf { it.reclaimableBytes }
    val selectedPaths = groups.flatMap { g -> g.paths.filter { selectedForRemoval[it] == true } }
    val selectedBytes = groups.sumOf { g -> g.fileSize * g.paths.count { selectedForRemoval[it] == true } }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Potential Savings", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f))
                        Text(formatBytes(wastedBytes), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text("${groups.size} exact SHA-256 group(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f))

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "Keep Newest" to DuplicateKeepStrategy.KEEP_NEWEST,
                                "Keep Oldest" to DuplicateKeepStrategy.KEEP_OLDEST,
                                "Keep Shortest" to DuplicateKeepStrategy.KEEP_SHORTEST_PATH,
                                "Keep Primary" to DuplicateKeepStrategy.KEEP_IN_PRIMARY_FOLDER
                            ).forEach { (label, strategy) ->
                                AssistChip(
                                    onClick = {
                                        selectedForRemoval.clear()
                                        val toRemove = DuplicateKeepHelper.selectForDeletion(
                                            groups = groups,
                                            strategy = strategy,
                                            userProtectedPaths = protectedPaths,
                                            primaryRoot = primaryRoot
                                        )
                                        toRemove.forEach { selectedForRemoval[it] = true }
                                    },
                                    label = { Text(label) },
                                    shape = CircleShape
                                )
                            }
                        }
                    }
                }
            }

            itemsIndexed(groups, key = { _, g -> g.sha256 }) { _, group ->
                val samplePath = group.paths.firstOrNull().orEmpty()
                val previewType = duplicatePreviewType(samplePath)
                val hasVisualPreview = previewType != DuplicatePreviewKind.NONE
                val hasDistinctNames = group.paths.map { File(it).name }.toSet().size > 1
                val kindLabel = when (previewType) {
                    DuplicatePreviewKind.IMAGE -> "photos"
                    DuplicatePreviewKind.VIDEO -> "videos"
                    DuplicatePreviewKind.APK -> "APKs"
                    DuplicatePreviewKind.NONE -> "copies"
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Group Header: visual preview when available, otherwise clean truncated filename
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (samplePath.isNotEmpty()) {
                                DuplicatePreviewThumb(
                                    path = samplePath,
                                    previewKind = previewType,
                                    sizeDp = 58
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (hasVisualPreview) {
                                    Text(
                                        text = "${group.paths.size} identical $kindLabel",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = File(samplePath).name.ifEmpty { "Duplicate file" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${group.paths.size} copies • ${formatBytes(group.fileSize)} each",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = "Save ${formatBytes(group.reclaimableBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        // Individual copies with concise friendly locations
                        group.entries.forEachIndexed { copyIdx, dupEntry ->
                            val path = dupEntry.path
                            val isSelected = selectedForRemoval[path] == true
                            val isProt = PathProtectionPolicy.isProtected(path, protectedPaths, primaryRoot)
                            val friendlyFolder = formatFriendlyParent(path, primaryRoot)
                            val subtitleText = buildString {
                                if (!hasVisualPreview || hasDistinctNames) {
                                    append(File(path).name)
                                } else {
                                    val ts = formatTimestamp(dupEntry.lastModifiedMillis)
                                    append(if (ts.isNotEmpty()) ts else "Copy ${copyIdx + 1}")
                                }
                            }

                            Surface(
                                onClick = { selectedForRemoval[path] = !isSelected },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = isSelected, onCheckedChange = { selectedForRemoval[path] = it })
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Folder,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = friendlyFolder,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = subtitleText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    if (isProt) {
                                        Icon(Icons.Rounded.Shield, contentDescription = "Protected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    } else {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Rounded.DeleteOutline else Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = selectedPaths.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Button(
                onClick = {
                    val targets = selectedPaths.map { path ->
                        val size = groups.firstOrNull { path in it.paths }?.fileSize ?: 0L
                        StrataDeleteTarget(
                            path = path,
                            name = File(path).name,
                            sizeBytes = size,
                            isDirectory = false,
                            categoryLabel = "Duplicate",
                            isProtected = PathProtectionPolicy.isProtected(path, protectedPaths, primaryRoot),
                            requiresDirectRemoval = false
                        )
                    }
                    onReviewDelete(StrataDeletePlan(items = targets, deletePermanently = false))
                },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Move Duplicates to Trash (${selectedPaths.size} • ${formatBytes(selectedBytes)})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun StrataLoadingState(label: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ContainedLoadingIndicator()
            Spacer(Modifier.height(14.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StrataEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = MaterialShapes.Sunny.toShape(),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(34.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAction, shape = CircleShape) {
            Text(actionLabel)
        }
    }
}

/* -------------------------------------------------------------------------- */
/*                     SAFEGUARD & CONFIRMATION SHEETS                        */
/* -------------------------------------------------------------------------- */

@Composable
fun StrataReviewDeleteSheet(
    initialPlan: StrataDeletePlan,
    appCacheBytes: Long = 0L,
    primaryRoot: String = "/storage/emulated/0",
    onDismiss: () -> Unit,
    onConfirm: (StrataDeletePlan) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var deletePermanently by remember(initialPlan) { mutableStateOf(initialPlan.deletePermanently) }
    val protectedCount = initialPlan.items.count { it.isProtected }
    val effectiveCacheBytes = if (initialPlan.appCacheBytes > 0L) initialPlan.appCacheBytes else appCacheBytes
    val displayTotalBytes = initialPlan.items.sumOf { it.sizeBytes } +
        if (initialPlan.clearAppCache) effectiveCacheBytes else 0L

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = MaterialShapes.Cookie7Sided.toShape(),
                    color = if (deletePermanently) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (deletePermanently) Icons.Rounded.DeleteForever else Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = if (deletePermanently) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Review Before Removing", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${initialPlan.totalCount} item(s) • ${formatBytes(displayTotalBytes)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (deletePermanently) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (deletePermanently) Icons.Rounded.WarningAmber else Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = if (deletePermanently) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = if (deletePermanently) {
                            "Permanent deletion enabled — items will NOT be recoverable from Recycle Bin."
                        } else {
                            "Destination: Recycle Bin (.arca_trash) — items can be restored anytime."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (deletePermanently) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            if (protectedCount > 0) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                        Text(
                            "$protectedCount selected item(s) belong to protected folders or personal documents/media.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Surface(
                onClick = { deletePermanently = !deletePermanently },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Delete permanently instead (skip Recycle Bin)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Off by default to prevent accidental data loss", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = deletePermanently, onCheckedChange = { deletePermanently = it })
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                if (initialPlan.clearAppCache) {
                    item(key = "__app_cache__") {
                        SegmentedListItem(
                            onClick = {},
                            shapes = ListItemDefaults.segmentedShapes(0, initialPlan.items.size + 1),
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            supportingContent = { Text("Temporary preview & APK inspection cache") },
                            trailingContent = if (effectiveCacheBytes > 0L) {
                                { Text(formatBytes(effectiveCacheBytes), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) }
                            } else null,
                            content = { Text("Arca Cache", fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }
                val offset = if (initialPlan.clearAppCache) 1 else 0
                val total = initialPlan.items.size + offset
                itemsIndexed(initialPlan.items, key = { _, it -> it.path }) { idx, target ->
                    SegmentedListItem(
                        onClick = {},
                        shapes = ListItemDefaults.segmentedShapes(idx + offset, total),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        supportingContent = {
                            Column {
                                val badge = buildList {
                                    add(target.categoryLabel)
                                    if (target.isProtected) add("Protected")
                                    if (target.requiresDirectRemoval) add("Direct removal")
                                }.joinToString(" • ")
                                Text(badge, color = if (target.isProtected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatFriendlyPath(target.path, primaryRoot), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        },
                        trailingContent = { Text(formatBytes(target.sizeBytes), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
                        content = { Text(target.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium) }
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, shape = CircleShape, modifier = Modifier.weight(1f)) { Text("Cancel") }
                Button(
                    onClick = { onConfirm(initialPlan.copy(deletePermanently = deletePermanently)) },
                    shape = CircleShape,
                    colors = if (deletePermanently) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError) else ButtonDefaults.buttonColors(),
                    modifier = Modifier.weight(1f)
                ) { Text(if (deletePermanently) "Delete Permanently" else "Move to Trash") }
            }
        }
    }
}

@Composable
fun StrataProtectionSheet(
    currentExplorePath: String,
    primaryRoot: String = "/storage/emulated/0",
    protectedPaths: Set<String>,
    excludedScanPaths: Set<String>,
    includeProtectedInCleaner: Boolean = false,
    onToggleIncludeProtected: (Boolean) -> Unit = {},
    onToggleProtectPath: (String) -> Unit,
    onToggleExcludePath: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickerMode by remember { mutableStateOf<StrataPickerMode?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = MaterialShapes.Cookie7Sided.toShape(), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Strata Safeguards", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Protected paths & scan exclusions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Always Protected by Default", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text("DCIM, Pictures, Documents, Music, Movies, Recordings, .arca_trash, and personal documents/media are skipped completely by the Cleaner unless enabled below.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(
                onClick = { onToggleIncludeProtected(!includeProtectedInCleaner) },
                shape = RoundedCornerShape(18.dp),
                color = if (includeProtectedInCleaner) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Check protected folders in Cleaner", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (includeProtectedInCleaner) "Included in scans (never auto-selected)" else "Off — Cleaner skips protected folders",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = includeProtectedInCleaner, onCheckedChange = onToggleIncludeProtected)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { onToggleProtectPath(currentExplorePath) },
                    leadingIcon = { Icon(Icons.Rounded.Shield, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (currentExplorePath in protectedPaths) "Unprotect Current" else "Protect Current", maxLines = 1) },
                    modifier = Modifier.weight(1f)
                )
                AssistChip(
                    onClick = { onToggleExcludePath(currentExplorePath) },
                    leadingIcon = { Icon(Icons.Rounded.FolderOff, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (currentExplorePath in excludedScanPaths) "Include Current" else "Exclude Current", maxLines = 1) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Visual Picker Buttons (no manual path typing required)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { pickerMode = StrataPickerMode.PROTECT },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Shield, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick to Protect", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = { pickerMode = StrataPickerMode.EXCLUDE },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.FolderOff, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick to Exclude", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Text("Protected Paths (${protectedPaths.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (protectedPaths.isEmpty()) {
                Text("No custom protected paths added. Tap \"Pick to Protect\" or use Super → Protect inside any folder.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val sortedProt = protectedPaths.sorted()
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    sortedProt.forEachIndexed { idx, path ->
                        SegmentedListItem(
                            onClick = {},
                            shapes = ListItemDefaults.segmentedShapes(idx, sortedProt.size),
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            leadingContent = { Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.primary) },
                            trailingContent = { IconButton(onClick = { onToggleProtectPath(path) }) { Icon(Icons.Rounded.Close, "Remove") } },
                            supportingContent = { Text(formatFriendlyPath(path, primaryRoot), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            content = { Text(File(path).name.ifEmpty { formatFriendlyPath(path, primaryRoot) }, fontWeight = FontWeight.Medium, maxLines = 1) }
                        )
                    }
                }
            }

            Text("Excluded from Scans (${excludedScanPaths.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (excludedScanPaths.isEmpty()) {
                Text("No custom scan exclusions added.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val sortedExcl = excludedScanPaths.sorted()
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    sortedExcl.forEachIndexed { idx, path ->
                        SegmentedListItem(
                            onClick = {},
                            shapes = ListItemDefaults.segmentedShapes(idx, sortedExcl.size),
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            leadingContent = { Icon(Icons.Rounded.FolderOff, null, tint = MaterialTheme.colorScheme.secondary) },
                            trailingContent = { IconButton(onClick = { onToggleExcludePath(path) }) { Icon(Icons.Rounded.Close, "Remove") } },
                            supportingContent = { Text(formatFriendlyPath(path, primaryRoot), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            content = { Text(File(path).name.ifEmpty { formatFriendlyPath(path, primaryRoot) }, fontWeight = FontWeight.Medium, maxLines = 1) }
                        )
                    }
                }
            }
        }
    }

    pickerMode?.let { mode ->
        StrataVisualPathPickerDialog(
            mode = mode,
            initialPath = currentExplorePath.ifBlank { primaryRoot },
            primaryRoot = primaryRoot,
            selectedPaths = if (mode == StrataPickerMode.PROTECT) protectedPaths else excludedScanPaths,
            onTogglePath = { path ->
                if (mode == StrataPickerMode.PROTECT) onToggleProtectPath(path)
                else onToggleExcludePath(path)
            },
            onDismiss = { pickerMode = null }
        )
    }
}

internal enum class StrataPickerMode {
    PROTECT,
    EXCLUDE
}

@Composable
internal fun StrataVisualPathPickerDialog(
    mode: StrataPickerMode,
    initialPath: String,
    primaryRoot: String,
    selectedPaths: Set<String>,
    onTogglePath: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isProtect = mode == StrataPickerMode.PROTECT
    var browsePath by remember(initialPath) {
        mutableStateOf(if (File(initialPath).isDirectory) initialPath else (File(initialPath).parent ?: primaryRoot))
    }
    var children by remember { mutableStateOf<List<File>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(browsePath) {
        isLoading = true
        children = withContext(Dispatchers.IO) {
            val dir = File(browsePath)
            val listed = dir.listFiles()?.toList().orEmpty()
            listed
                .filter { !it.name.startsWith(".arca_trash") }
                .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
        }
        isLoading = false
    }

    val quickFolders = remember(primaryRoot) {
        listOf(
            "Internal" to primaryRoot,
            "Download" to "$primaryRoot/Download",
            "DCIM" to "$primaryRoot/DCIM",
            "Documents" to "$primaryRoot/Documents",
            "Pictures" to "$primaryRoot/Pictures",
            "Music" to "$primaryRoot/Music",
            "Movies" to "$primaryRoot/Movies",
            "Android" to "$primaryRoot/Android"
        ).filter { File(it.second).exists() }
    }

    val canGoUp = browsePath != primaryRoot && File(browsePath).parentFile != null
    val isCurrentSelected = browsePath in selectedPaths

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = MaterialShapes.Cookie7Sided.toShape(),
                        color = if (isProtect) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isProtect) Icons.Rounded.Shield else Icons.Rounded.FolderOff,
                                contentDescription = null,
                                tint = if (isProtect) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isProtect) "Select to Protect" else "Select to Exclude",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap a folder to open, or toggle its icon",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                // Quick Jump Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickFolders.forEach { (label, path) ->
                        FilterChip(
                            selected = browsePath == path,
                            onClick = { browsePath = path },
                            label = { Text(label, maxLines = 1) },
                            shape = CircleShape
                        )
                    }
                }

                // Current folder header + Up navigation + Toggle this folder
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (canGoUp) {
                            IconButton(
                                onClick = {
                                    File(browsePath).parent?.let { browsePath = it }
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up", modifier = Modifier.size(18.dp))
                            }
                        } else {
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = formatFriendlyPath(browsePath, primaryRoot),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { onTogglePath(browsePath) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = when {
                                    isProtect && isCurrentSelected -> "Protected"
                                    isProtect -> "Protect Here"
                                    isCurrentSelected -> "Excluded"
                                    else -> "Exclude Here"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Directory listing
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ContainedLoadingIndicator()
                    }
                } else if (children.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "This folder is empty or restricted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(min = 160.dp, max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(children, key = { it.absolutePath }) { file ->
                            val isSelected = file.absolutePath in selectedPaths
                            Surface(
                                onClick = {
                                    if (file.isDirectory) browsePath = file.absolutePath
                                    else onTogglePath(file.absolutePath)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (file.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = if (file.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (file.isDirectory) FontWeight.Medium else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onTogglePath(file.absolutePath) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) {
                                                if (isProtect) Icons.Rounded.Shield else Icons.Rounded.FolderOff
                                            } else {
                                                Icons.Rounded.Add
                                            },
                                            contentDescription = if (isSelected) "Remove" else "Select",
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(onClick = onDismiss, shape = CircleShape) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

private enum class DuplicatePreviewKind {
    IMAGE,
    VIDEO,
    APK,
    NONE
}

private val PREVIEW_IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
private val PREVIEW_VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v")

private fun duplicatePreviewType(path: String): DuplicatePreviewKind {
    val ext = path.substringAfterLast('.', "").lowercase()
    return when {
        ext in PREVIEW_IMAGE_EXTS -> DuplicatePreviewKind.IMAGE
        ext in PREVIEW_VIDEO_EXTS -> DuplicatePreviewKind.VIDEO
        ext == "apk" -> DuplicatePreviewKind.APK
        else -> DuplicatePreviewKind.NONE
    }
}

@Composable
private fun DuplicatePreviewThumb(
    path: String,
    previewKind: DuplicatePreviewKind,
    sizeDp: Int = 58
) {
    val ext = path.substringAfterLast('.', "").lowercase()
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.size(sizeDp.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            when (previewKind) {
                DuplicatePreviewKind.IMAGE -> {
                    AsyncImage(
                        model = File(path),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(shape)
                    )
                }
                DuplicatePreviewKind.VIDEO -> {
                    AsyncImage(
                        model = File(path),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(shape)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Video",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                DuplicatePreviewKind.APK -> {
                    AsyncImage(
                        model = ApkIconRequest(path),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size((sizeDp - 10).dp).clip(RoundedCornerShape(10.dp))
                    )
                }
                DuplicatePreviewKind.NONE -> {
                    val icon = when (ext) {
                        "mp3", "m4a", "wav", "flac", "ogg", "opus", "aac" -> Icons.Rounded.AudioFile
                        "zip", "7z", "rar", "tar", "gz", "xz", "bz2" -> Icons.Rounded.FolderZip
                        "pdf", "doc", "docx", "txt", "md", "rtf", "csv", "xls", "xlsx" -> Icons.Rounded.Description
                        "kt", "java", "py", "js", "ts", "json", "xml", "html", "css", "rs" -> Icons.Rounded.Code
                        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun categoryVisuals(category: StrataReclaimCategory): Pair<Shape, ImageVector> = when (category) {
    StrataReclaimCategory.APP_CACHE -> MaterialShapes.Pill.toShape() to Icons.Rounded.CleaningServices
    StrataReclaimCategory.EMPTY_FOLDERS -> MaterialShapes.Ghostish.toShape() to Icons.Rounded.FolderDelete
    StrataReclaimCategory.TEMP_JUNK -> MaterialShapes.SoftBoom.toShape() to Icons.Rounded.DeleteSweep
    StrataReclaimCategory.STALE_APKS -> MaterialShapes.Cookie6Sided.toShape() to Icons.Rounded.Android
    StrataReclaimCategory.APP_LEFTOVERS -> MaterialShapes.Cookie9Sided.toShape() to Icons.Rounded.Security
    StrataReclaimCategory.STALE_FILES -> MaterialShapes.Arch.toShape() to Icons.Rounded.History
    StrataReclaimCategory.LARGE_FILES -> MaterialShapes.Flower.toShape() to Icons.Rounded.Storage
}
