package com.arca.expressive.ui.sheets

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.arca.expressive.installer.ApkMetadata
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.ui.util.formatBytes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApkInspectorSheet(
    node: StorageNode,
    metadata: ApkMetadata?,
    onInstall: (String) -> Unit,
    onBrowseArchive: () -> Unit,
    onExtractHere: () -> Unit,
    onExtractSubfolder: () -> Unit,
    onExtractToCustom: () -> Unit,
    onTestIntegrity: () -> Unit,
    onCompressZip: () -> Unit,
    onCompress7z: () -> Unit,
    onCompressCustom: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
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
            if (metadata == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.size(60.dp)
                    ) {
                        if (metadata.icon != null) {
                            Image(
                                bitmap = metadata.icon.toBitmap(128, 128).asImageBitmap(),
                                contentDescription = metadata.appLabel,
                                modifier = Modifier.padding(8.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Android,
                                contentDescription = null,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = metadata.appLabel,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = metadata.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "v${metadata.versionName} (${metadata.versionCode}) • ${formatBytes(node.size)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = {}, label = { Text("minSdk ${metadata.minSdk}") })
                    AssistChip(onClick = {}, label = { Text("targetSdk ${metadata.targetSdk}") })
                    if (metadata.isSplitBundle) {
                        AssistChip(onClick = {}, label = { Text("Split Bundle (${metadata.splitEntries.size} APKs)") })
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Signing Certificate SHA-256", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = metadata.sha256Cert,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                val folderName = node.name.substringBeforeLast('.')
                val count = 15
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    SegmentedListItem(
                        onClick = { onDismiss(); onInstall(node.path) },
                        shapes = ListItemDefaults.segmentedShapes(0, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        leadingContent = { Icon(Icons.Rounded.InstallMobile, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) },
                        content = { Text("Install", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onBrowseArchive() },
                        shapes = ListItemDefaults.segmentedShapes(1, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.FolderOpen, null) },
                        supportingContent = { Text("Browse classes.dex, res/, AndroidManifest.xml") },
                        content = { Text("View", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onCopy() },
                        shapes = ListItemDefaults.segmentedShapes(2, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.ContentCopy, null) },
                        content = { Text("Copy", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onCut() },
                        shapes = ListItemDefaults.segmentedShapes(3, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.ContentCut, null) },
                        content = { Text("Cut", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onDelete() },
                        shapes = ListItemDefaults.segmentedShapes(4, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        content = { Text("Delete", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onRename() },
                        shapes = ListItemDefaults.segmentedShapes(5, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                        content = { Text("Rename", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onInfo() },
                        shapes = ListItemDefaults.segmentedShapes(6, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.Info, null) },
                        content = { Text("Information & Checksum", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onShare() },
                        shapes = ListItemDefaults.segmentedShapes(7, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.Share, null) },
                        content = { Text("Share", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onExtractHere() },
                        shapes = ListItemDefaults.segmentedShapes(8, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.Unarchive, null) },
                        content = { Text("Extract here", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onExtractSubfolder() },
                        shapes = ListItemDefaults.segmentedShapes(9, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.CreateNewFolder, null) },
                        content = { Text("Extract to \"./$folderName/\"", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onExtractToCustom() },
                        shapes = ListItemDefaults.segmentedShapes(10, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, null) },
                        content = { Text("Extract...", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onTestIntegrity() },
                        shapes = ListItemDefaults.segmentedShapes(11, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.Verified, null) },
                        content = { Text("Test", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onCompressZip() },
                        shapes = ListItemDefaults.segmentedShapes(12, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.FolderZip, null) },
                        content = { Text("Compress to .zip", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onCompress7z() },
                        shapes = ListItemDefaults.segmentedShapes(13, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.Archive, null) },
                        content = { Text("Compress to .7z", fontWeight = FontWeight.SemiBold) }
                    )
                    SegmentedListItem(
                        onClick = { onDismiss(); onCompressCustom() },
                        shapes = ListItemDefaults.segmentedShapes(14, count),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(Icons.Rounded.Archive, null) },
                        content = { Text("Compress...", fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        }
    }
}
