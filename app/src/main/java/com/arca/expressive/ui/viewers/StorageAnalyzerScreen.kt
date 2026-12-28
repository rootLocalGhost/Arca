package com.arca.expressive.ui.viewers

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Scanner
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arca.expressive.core.DuplicateGroupNative
import com.arca.expressive.core.StorageAnalysisNative
import com.arca.expressive.ui.model.CleanerGroupKind
import com.arca.expressive.ui.model.CleanerScanResult
import com.arca.expressive.ui.util.formatBytes

private data class BreakdownCategory(
    val label: String,
    val bytes: Long,
    val color: Color,
    val shape: Shape,
    val icon: ImageVector
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageAnalyzerScreen(
    rootPath: String,
    analysis: StorageAnalysisNative?,
    duplicates: List<DuplicateGroupNative>,
    cleanerResult: CleanerScanResult?,
    isAnalyzing: Boolean,
    isScanningCleaner: Boolean,
    onRefreshAnalysis: () -> Unit,
    onScanDuplicates: () -> Unit,
    onRefreshCleaner: () -> Unit,
    onDeleteDuplicates: (List<String>) -> Unit,
    onCleanItems: (paths: List<String>, clearAppCache: Boolean) -> Unit,
    onNavigateToFolder: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Overview, 1 = Cleaner, 2 = Duplicates

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Analyzer & Cleaner", fontWeight = FontWeight.Bold)
                        Text(
                            text = rootPath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        when (selectedTab) {
                            0 -> onRefreshAnalysis()
                            1 -> onRefreshCleaner()
                            else -> onScanDuplicates()
                        }
                    }) {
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
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            ButtonGroup(
                overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                modifier = Modifier.fillMaxWidth()
            ) {
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = selectedTab == 0,
                            onCheckedChange = { selectedTab = 0 },
                            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                            modifier = Modifier.weight(1f)
                        ) { Text("Overview") }
                    },
                    menuContent = {}
                )
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = selectedTab == 1,
                            onCheckedChange = {
                                selectedTab = 1
                                if (cleanerResult == null && !isScanningCleaner) onRefreshCleaner()
                            },
                            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                            modifier = Modifier.weight(1f)
                        ) { Text("Cleaner") }
                    },
                    menuContent = {}
                )
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = selectedTab == 2,
                            onCheckedChange = {
                                selectedTab = 2
                                if (duplicates.isEmpty() && !isAnalyzing) onScanDuplicates()
                            },
                            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                            modifier = Modifier.weight(1f)
                        ) { Text("Duplicates") }
                    },
                    menuContent = {}
                )
            }

            val busy = (selectedTab != 1 && isAnalyzing) || (selectedTab == 1 && isScanningCleaner)
            if (busy) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ContainedLoadingIndicator()
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (selectedTab == 1) "Scanning for junk, empty folders & large files..."
                            else "Scanning with parallel Rust engine...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else when (selectedTab) {
                0 -> {
                    if (analysis != null) {
                        val categories = listOf(
                            BreakdownCategory(
                                "Archives", analysis.archivesBytes, MaterialTheme.colorScheme.primary,
                                MaterialShapes.Cookie7Sided.toShape(), Icons.Rounded.FolderZip
                            ),
                            BreakdownCategory(
                                "Media", analysis.mediaBytes, MaterialTheme.colorScheme.tertiary,
                                MaterialShapes.Clover4Leaf.toShape(), Icons.Rounded.Image
                            ),
                            BreakdownCategory(
                                "APKs", analysis.apksBytes, MaterialTheme.colorScheme.secondary,
                                MaterialShapes.SoftBurst.toShape(), Icons.Rounded.Android
                            ),
                            BreakdownCategory(
                                "Docs", analysis.documentsBytes, Color(0xFF2E7D32),
                                MaterialShapes.Arch.toShape(), Icons.Rounded.Description
                            ),
                            BreakdownCategory(
                                "Code", analysis.codeBytes, Color(0xFFEF6C00),
                                MaterialShapes.Diamond.toShape(), Icons.Rounded.Code
                            ),
                            BreakdownCategory(
                                "Other", analysis.otherBytes, MaterialTheme.colorScheme.outline,
                                MaterialShapes.Pill.toShape(), Icons.AutoMirrored.Rounded.InsertDriveFile
                            )
                        )
                        val total = analysis.totalBytes.coerceAtLeast(1L)

                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = formatBytes(analysis.totalBytes),
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${analysis.fileCount} files • ${analysis.dirCount} dirs",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = MaterialShapes.Sunny.toShape(),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Storage,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    categories.forEach { cat ->
                                        val w = cat.bytes.toFloat() / total.toFloat()
                                        if (w > 0.01f) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(w)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(cat.color)
                                            )
                                        }
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    categories.forEach { cat ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(14.dp)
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

                        Text(
                            text = "Largest Folders & Files",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                        ) {
                            itemsIndexed(analysis.topItems) { idx, item ->
                                SegmentedListItem(
                                    onClick = {
                                        if (item.isDir) onNavigateToFolder(item.path)
                                    },
                                    shapes = ListItemDefaults.segmentedShapes(idx, analysis.topItems.size),
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    leadingContent = {
                                        Surface(
                                            shape = if (item.isDir) MaterialShapes.Square.toShape() else MaterialShapes.Gem.toShape(),
                                            color = if (item.isDir) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (item.isDir) Icons.Rounded.Folder else Icons.Rounded.Description,
                                                    contentDescription = null,
                                                    tint = if (item.isDir) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    },
                                    trailingContent = {
                                        Text(
                                            text = formatBytes(item.size),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    supportingContent = if (item.isDir) {
                                        { Text("${item.childCount} items") }
                                    } else null,
                                    content = {
                                        Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    CleanerTabContent(
                        result = cleanerResult,
                        onRescan = onRefreshCleaner,
                        onClean = onCleanItems
                    )
                }

                else -> {
                    if (duplicates.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                shape = MaterialShapes.PuffyDiamond.toShape(),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Scanner,
                                        null,
                                        modifier = Modifier.size(32.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("No duplicate files detected (> 1 KB)", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = onScanDuplicates, shape = CircleShape) { Text("Run BLAKE3 Scan") }
                        }
                    } else {
                        val totalWaste = duplicates.sumOf { it.fileSize * (it.paths.size - 1) }
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${duplicates.size} Duplicate Groups",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Reclaimable space: ${formatBytes(totalWaste)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val toDelete = duplicates.flatMap { it.paths.drop(1) }
                                        onDeleteDuplicates(toDelete)
                                    },
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Clean All")
                                }
                            }
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(duplicates, key = { it.blake3 }) { group ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${group.paths.size} copies • ${formatBytes(group.fileSize)} each",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = group.blake3.take(12),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        group.paths.forEachIndexed { idx, p ->
                                            Text(
                                                text = if (idx == 0) "Keep: $p" else "Dup: $p",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (idx == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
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
    }
}

@Composable
private fun CleanerTabContent(
    result: CleanerScanResult?,
    onRescan: () -> Unit,
    onClean: (paths: List<String>, clearAppCache: Boolean) -> Unit
) {
    if (result == null) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = MaterialShapes.Flower.toShape(),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.CleaningServices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Scan storage for junk & reclaimable space", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRescan, shape = CircleShape) { Text("Run Cleaner Scan") }
        }
        return
    }

    var clearCacheChecked by remember(result) { mutableStateOf(result.appCacheBytes > 0L) }
    var selectedPaths by remember(result) {
        mutableStateOf(
            result.items.filter { it.group.safeByDefault }.map { it.path }.toSet()
        )
    }

    val selectedBytes = (if (clearCacheChecked) result.appCacheBytes else 0L) +
        result.items.filter { it.path in selectedPaths }.sumOf { it.sizeBytes }
    val selectedCount = (if (clearCacheChecked && result.appCacheBytes > 0L) 1 else 0) + selectedPaths.size

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = MaterialShapes.Sunny.toShape(),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                Column {
                    Text(
                        text = formatBytes(result.totalReclaimableBytes),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "${result.items.size} items found • ${formatBytes(selectedBytes)} selected",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
            Button(
                onClick = { onClean(selectedPaths.toList(), clearCacheChecked) },
                enabled = selectedCount > 0,
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clean ($selectedCount)")
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // App Cache Card
        item {
            val shape = MaterialShapes.Pill.toShape()
            Surface(
                onClick = { clearCacheChecked = !clearCacheChecked },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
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
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.CleaningServices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(CleanerGroupKind.APP_CACHE.title, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${CleanerGroupKind.APP_CACHE.subtitle} • ${formatBytes(result.appCacheBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Checkbox(
                        checked = clearCacheChecked,
                        onCheckedChange = { clearCacheChecked = it }
                    )
                }
            }
        }

        val grouped = result.items.groupBy { it.group }
        CleanerGroupKind.entries.filter { it != CleanerGroupKind.APP_CACHE }.forEach { kind ->
            val groupItems = grouped[kind].orEmpty()
            if (groupItems.isNotEmpty()) {
                item(key = "header_${kind.name}") {
                    val (shape, icon) = when (kind) {
                        CleanerGroupKind.TEMP_JUNK -> MaterialShapes.SoftBoom.toShape() to Icons.Rounded.DeleteSweep
                        CleanerGroupKind.EMPTY_FOLDERS -> MaterialShapes.Ghostish.toShape() to Icons.Rounded.FolderDelete
                        CleanerGroupKind.OLD_APKS -> MaterialShapes.Cookie6Sided.toShape() to Icons.Rounded.Android
                        CleanerGroupKind.LARGE_FILES -> MaterialShapes.Flower.toShape() to Icons.Rounded.Storage
                        CleanerGroupKind.APP_CACHE -> MaterialShapes.Pill.toShape() to Icons.Rounded.CleaningServices
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = shape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${kind.title} (${groupItems.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = kind.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                itemsIndexed(groupItems.take(50), key = { _, it -> it.path }) { idx, item ->
                    val checked = item.path in selectedPaths
                    SegmentedListItem(
                        onClick = {
                            selectedPaths = if (checked) selectedPaths - item.path else selectedPaths + item.path
                        },
                        shapes = ListItemDefaults.segmentedShapes(idx, groupItems.take(50).size),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        supportingContent = {
                            Text(item.path, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!item.isDirectory) {
                                    Text(
                                        text = formatBytes(item.sizeBytes),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { c ->
                                        selectedPaths = if (c) selectedPaths + item.path else selectedPaths - item.path
                                    }
                                )
                            }
                        },
                        content = {
                            Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        }
                    )
                }
            }
        }
    }
}
