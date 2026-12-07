package com.arca.expressive.ui.sheets

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.arca.expressive.core.ArchiveListingResult
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.storage.StorageRepository
import com.arca.expressive.ui.util.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArchiveActionSheet(
    node: StorageNode,
    storageRepository: StorageRepository,
    encoding: String,
    onDismiss: () -> Unit,
    onBrowse: () -> Unit,
    onExtractHere: () -> Unit,
    onExtractSubfolder: () -> Unit,
    onExtractToCustom: () -> Unit,
    onTestIntegrity: () -> Unit,
    onRecompress: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onShare: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var summary by remember(node.path) { mutableStateOf<ArchiveListingResult?>(null) }
    var needsPassword by remember(node.path) { mutableStateOf(false) }

    LaunchedEffect(node.path) {
        withContext(Dispatchers.IO) {
            runCatching {
                storageRepository.openArchiveContext(node.path, null, encoding, node.safUri)
            }.onSuccess {
                summary = it
            }.onFailure { err ->
                if (err.message?.contains("Password", ignoreCase = true) == true) {
                    needsPassword = true
                }
            }
        }
    }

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
            // Hero Header
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer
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
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderZip,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Archive size: ${formatBytes(node.size)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            // Tonal Metadata Pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val fmtLabel = summary?.format ?: node.extension.uppercase()
                AssistChip(
                    onClick = {},
                    label = { Text(fmtLabel) },
                    leadingIcon = { Icon(Icons.Rounded.Archive, null, modifier = Modifier.size(16.dp)) }
                )
                summary?.let { res ->
                    val uncompressed = res.entries.sumOf { it.size }
                    val ratio = if (uncompressed > 0 && node.size > 0) {
                        ((node.size.toDouble() / uncompressed.toDouble()) * 100).toInt()
                    } else 100
                    AssistChip(
                        onClick = {},
                        label = { Text("${res.entries.size} entries") }
                    )
                    if (uncompressed > 0) {
                        AssistChip(
                            onClick = {},
                            label = { Text("${formatBytes(uncompressed)} ($ratio%)") }
                        )
                    }
                    if (res.entries.any { it.isEncrypted }) {
                        AssistChip(
                            onClick = {},
                            label = { Text("Encrypted") },
                            leadingIcon = { Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
                if (needsPassword) {
                    AssistChip(
                        onClick = {},
                        label = { Text("Password Protected") },
                        leadingIcon = { Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            // Segmented Action List
            val folderName = node.name.substringBeforeLast('.')
            val total = 12
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedListItem(
                    onClick = { onDismiss(); onBrowse() },
                    shapes = ListItemDefaults.segmentedShapes(0, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.FolderOpen, null) },
                    supportingContent = { Text("Open seamlessly inside file browser") },
                    content = { Text("View Contents", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onExtractHere() },
                    shapes = ListItemDefaults.segmentedShapes(1, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Unarchive, null) },
                    supportingContent = { Text("Extract directly into current folder") },
                    content = { Text("Extract Here", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onExtractSubfolder() },
                    shapes = ListItemDefaults.segmentedShapes(2, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.CreateNewFolder, null) },
                    supportingContent = { Text("Extract to ./$folderName/") },
                    content = { Text("Extract to \"$folderName\"", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onExtractToCustom() },
                    shapes = ListItemDefaults.segmentedShapes(3, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.DriveFileMove, null) },
                    supportingContent = { Text("Choose destination path") },
                    content = { Text("Extract To...", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onTestIntegrity() },
                    shapes = ListItemDefaults.segmentedShapes(4, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Verified, null) },
                    supportingContent = { Text("Verify CRC32 & stream integrity") },
                    content = { Text("Test Archive", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onRecompress() },
                    shapes = ListItemDefaults.segmentedShapes(5, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Archive, null) },
                    supportingContent = { Text("Convert or re-pack into new archive") },
                    content = { Text("Re-compress", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onCopy() },
                    shapes = ListItemDefaults.segmentedShapes(6, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.ContentCopy, null) },
                    content = { Text("Copy", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onCut() },
                    shapes = ListItemDefaults.segmentedShapes(7, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.ContentCut, null) },
                    content = { Text("Cut", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onDelete() },
                    shapes = ListItemDefaults.segmentedShapes(8, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                    content = { Text("Delete", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onRename() },
                    shapes = ListItemDefaults.segmentedShapes(9, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                    content = { Text("Rename", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onInfo() },
                    shapes = ListItemDefaults.segmentedShapes(10, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Info, null) },
                    content = { Text("Information & Checksum", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onDismiss(); onShare() },
                    shapes = ListItemDefaults.segmentedShapes(11, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    leadingContent = { Icon(Icons.Rounded.Share, null) },
                    content = { Text("Share", fontWeight = FontWeight.SemiBold) }
                )
            }
        }
    }
}

@Composable
fun PasswordPromptDialog(
    archiveName: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var pwd by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Password Required",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Enter password for \"$archiveName\":",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(
                        onClick = { onSubmit(pwd) },
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("Unlock") }
                }
            }
        }
    }
}

@Composable
fun ExtractToDialog(
    archiveNode: StorageNode,
    initialDest: String,
    otherPaneDest: String,
    onDismiss: () -> Unit,
    onConfirm: (destDir: String, password: String?) -> Unit
) {
    val defaultSub = "${File(archiveNode.path).parent ?: initialDest}/${archiveNode.name.substringBeforeLast('.')}"
    var destPath by remember { mutableStateOf(defaultSub) }
    var password by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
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
                    text = "Extract To",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = destPath,
                    onValueChange = { destPath = it },
                    label = { Text("Destination folder") },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (otherPaneDest.isNotBlank() && otherPaneDest != destPath) {
                    AssistChip(
                        onClick = { destPath = otherPaneDest },
                        label = {
                            Text(
                                text = "Use other tab: ${File(otherPaneDest).name.ifEmpty { otherPaneDest }}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileMove, null, modifier = Modifier.size(16.dp)) }
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(
                        onClick = { onConfirm(destPath.trim(), password.ifEmpty { null }) },
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("Extract") }
                }
            }
        }
    }
}
