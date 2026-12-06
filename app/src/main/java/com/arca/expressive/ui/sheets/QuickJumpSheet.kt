package com.arca.expressive.ui.sheets

import android.os.Environment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

private data class SmartShortcut(
    val label: String,
    val path: String,
    val icon: ImageVector
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickJumpSheet(
    currentPath: String,
    recentPaths: List<String>,
    bookmarks: Set<String>,
    shizukuReady: Boolean,
    onSelectPath: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onOpenAnalyzer: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val root = Environment.getExternalStorageDirectory().absolutePath

    val shortcuts = buildList {
        add(SmartShortcut("Home", root, Icons.Rounded.Home))
        add(SmartShortcut("Downloads", "$root/Download", Icons.Rounded.Download))
        add(SmartShortcut("DCIM", "$root/DCIM", Icons.Rounded.Image))
        add(SmartShortcut("Documents", "$root/Documents", Icons.Rounded.Description))
        add(SmartShortcut("Music", "$root/Music", Icons.Rounded.MusicNote))
        add(SmartShortcut("Movies", "$root/Movies", Icons.Rounded.Movie))
        if (shizukuReady) {
            add(SmartShortcut("Android/data", "$root/Android/data", Icons.Rounded.Security))
        }
    }.filter { File(it.path).exists() || it.label == "Android/data" }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = MaterialShapes.Cookie7Sided.toShape(),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quick Jump",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Instant folders, recent history, bookmarks & tools",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick Tool Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = {
                        onDismiss()
                        onOpenAnalyzer()
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = MaterialShapes.Clover4Leaf.toShape(),
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Analytics,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = "Analyzer\n& Cleaner",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                Surface(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = MaterialShapes.SoftBurst.toShape(),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Settings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = "Arca\nSettings",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Smart Folders
            Text("Smart Folders", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                shortcuts.forEach { sc ->
                    AssistChip(
                        onClick = {
                            onSelectPath(sc.path)
                            onDismiss()
                        },
                        label = { Text(sc.label, fontWeight = FontWeight.Medium) },
                        leadingIcon = {
                            Icon(sc.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }

            // Recent History
            val recentsFiltered = recentPaths.filter { it != currentPath }.take(6)
            if (recentsFiltered.isNotEmpty()) {
                Text("Recent Locations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    recentsFiltered.forEachIndexed { idx, path ->
                        SegmentedListItem(
                            onClick = {
                                onSelectPath(path)
                                onDismiss()
                            },
                            shapes = ListItemDefaults.segmentedShapes(idx, recentsFiltered.size),
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            leadingContent = {
                                Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.secondary)
                            },
                            supportingContent = {
                                Text(path, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            content = {
                                Text(File(path).name.ifEmpty { path }, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        )
                    }
                }
            }

            // Pinned Bookmarks
            if (bookmarks.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text("Pinned Bookmarks", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val bList = bookmarks.toList().sorted()
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    bList.forEachIndexed { idx, path ->
                        SegmentedListItem(
                            onClick = {
                                onSelectPath(path)
                                onDismiss()
                            },
                            shapes = ListItemDefaults.segmentedShapes(idx, bList.size),
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            leadingContent = {
                                Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                            },
                            trailingContent = {
                                IconButton(onClick = { onToggleBookmark(path) }) {
                                    Icon(
                                        Icons.Rounded.BookmarkRemove,
                                        contentDescription = "Remove bookmark",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            supportingContent = {
                                Text(path, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            content = {
                                Text(File(path).name.ifEmpty { path }, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                        )
                    }
                }
            }
        }
    }
}
