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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Scanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arca.expressive.core.DuplicateGroupNative
import com.arca.expressive.core.StorageAnalysisNative
import com.arca.expressive.ui.util.formatBytes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageAnalyzerScreen(
    rootPath: String,
    analysis: StorageAnalysisNative?,
    duplicates: List<DuplicateGroupNative>,
    isAnalyzing: Boolean,
    onRefreshAnalysis: () -> Unit,
    onScanDuplicates: () -> Unit,
    onDeleteDuplicates: (List<String>) -> Unit,
    onNavigateToFolder: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Breakdown, 1 = BLAKE3 Duplicates

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Storage Analyzer")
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
                        if (selectedTab == 0) onRefreshAnalysis() else onScanDuplicates()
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
                        ) { Text("Usage Breakdown") }
                    },
                    menuContent = {}
                )
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = selectedTab == 1,
                            onCheckedChange = {
                                selectedTab = 1
                                if (duplicates.isEmpty() && !isAnalyzing) onScanDuplicates()
                            },
                            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                            modifier = Modifier.weight(1f)
                        ) { Text("BLAKE3 Duplicates") }
                    },
                    menuContent = {}
                )
            }

            if (isAnalyzing) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Scanning with parallel Rust engine...")
                    }
                }
            } else if (selectedTab == 0) {
                if (analysis != null) {
                    // Squircle Storage Bar
                    val segments = listOf(
                        Triple("Archives", analysis.archivesBytes, MaterialTheme.colorScheme.primary),
                        Triple("Media", analysis.mediaBytes, MaterialTheme.colorScheme.tertiary),
                        Triple("APKs", analysis.apksBytes, MaterialTheme.colorScheme.secondary),
                        Triple("Docs", analysis.documentsBytes, Color(0xFF4CAF50)),
                        Triple("Code", analysis.codeBytes, Color(0xFFFF9800)),
                        Triple("Other", analysis.otherBytes, MaterialTheme.colorScheme.outline)
                    )
                    val total = analysis.totalBytes.coerceAtLeast(1L)

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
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

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                segments.forEach { (_, bytes, color) ->
                                    val w = (bytes.toFloat() / total.toFloat())
                                    if (w > 0.01f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(w)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(color)
                                        )
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                segments.forEach { (label, bytes, color) ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(color)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "$label (${formatBytes(bytes)})",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text("Largest Folders & Files", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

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
                                    Icon(
                                        imageVector = if (item.isDir) Icons.Rounded.Folder else Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = if (item.isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
            } else {
                // Duplicates tab
                if (duplicates.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Scanner, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Text("No duplicate files detected (> 1 KB)", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onScanDuplicates) { Text("Run BLAKE3 Scan") }
                    }
                } else {
                    val totalWaste = duplicates.sumOf { it.fileSize * (it.paths.size - 1) }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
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
                            FilledTonalButton(onClick = {
                                val toDelete = duplicates.flatMap { it.paths.drop(1) }
                                onDeleteDuplicates(toDelete)
                            }) {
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
                                shape = RoundedCornerShape(18.dp),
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
