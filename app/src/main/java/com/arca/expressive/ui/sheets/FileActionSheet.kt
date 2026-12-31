package com.arca.expressive.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.ui.util.formatBytes

@Composable
fun FileActionSheet(
    node: StorageNode,
    isBookmarked: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onOpenWith: () -> Unit,
    onCompressZip: () -> Unit,
    onCompress7z: () -> Unit,
    onCompressCustom: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    isProtectedPath: Boolean = false,
    isExcludedPath: Boolean = false,
    onToggleProtectPath: ((String) -> Unit)? = null,
    onToggleExcludePath: ((String) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${formatBytes(node.size)} • ${node.path}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val count = 12 +
                (if (onToggleProtectPath != null) 1 else 0) +
                (if (onToggleExcludePath != null) 1 else 0)
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedListItem(
                    onClick = { onDismiss(); onOpen() },
                    shapes = ListItemDefaults.segmentedShapes(0, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                    content = { Text("Open", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onOpenWith() },
                    shapes = ListItemDefaults.segmentedShapes(1, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                    supportingContent = { Text("Choose another app") },
                    content = { Text("Open With...", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onCompressZip() },
                    shapes = ListItemDefaults.segmentedShapes(2, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.FolderZip, null) },
                    content = { Text("Compress to .zip", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onCompress7z() },
                    shapes = ListItemDefaults.segmentedShapes(3, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Archive, null) },
                    content = { Text("Compress to .7z", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onCompressCustom() },
                    shapes = ListItemDefaults.segmentedShapes(4, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Archive, null) },
                    content = { Text("Compress...", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onCopy() },
                    shapes = ListItemDefaults.segmentedShapes(5, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.ContentCopy, null) },
                    content = { Text("Copy", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onCut() },
                    shapes = ListItemDefaults.segmentedShapes(6, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.ContentCut, null) },
                    content = { Text("Cut", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onDelete() },
                    shapes = ListItemDefaults.segmentedShapes(7, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                    content = { Text("Delete", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onRename() },
                    shapes = ListItemDefaults.segmentedShapes(8, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                    content = { Text("Rename", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onInfo() },
                    shapes = ListItemDefaults.segmentedShapes(9, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Info, null) },
                    content = { Text("Information & Checksum", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onShare() },
                    shapes = ListItemDefaults.segmentedShapes(10, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Share, null) },
                    content = { Text("Share", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onToggleFavorite() },
                    shapes = ListItemDefaults.segmentedShapes(11, count),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    content = { Text(if (isBookmarked) "Remove from favorites" else "Add to favorites", fontWeight = FontWeight.SemiBold) }
                )
                var nextIdx = 12
                if (onToggleProtectPath != null) {
                    val idx = nextIdx++
                    SegmentedListItem(
                        onClick = { onDismiss(); onToggleProtectPath(node.path) },
                        shapes = ListItemDefaults.segmentedShapes(idx, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = {
                            Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.primary)
                        },
                        content = {
                            Text(
                                text = if (isProtectedPath) "Remove cleanup protection" else "Protect from cleanup",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
                }
                if (onToggleExcludePath != null) {
                    val idx = nextIdx
                    SegmentedListItem(
                        onClick = { onDismiss(); onToggleExcludePath(node.path) },
                        shapes = ListItemDefaults.segmentedShapes(idx, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = {
                            Icon(Icons.Rounded.FolderOff, null, tint = MaterialTheme.colorScheme.secondary)
                        },
                        content = {
                            Text(
                                text = if (isExcludedPath) "Include in Strata scans" else "Exclude from Strata",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
                }
            }
        }
    }
}
