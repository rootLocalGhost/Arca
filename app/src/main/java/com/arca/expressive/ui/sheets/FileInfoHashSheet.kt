package com.arca.expressive.ui.sheets

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arca.expressive.core.HashResultNative
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.ui.model.FolderSizeInfo
import com.arca.expressive.ui.util.formatBytes
import com.arca.expressive.ui.util.formatTimestamp

@Composable
fun FileInfoHashSheet(
    node: StorageNode,
    hashResult: HashResultNative?,
    isComputing: Boolean,
    folderSizeInfo: FolderSizeInfo? = null,
    onComputeHash: () -> Unit,
    onCopied: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var expectedHash by remember { mutableStateOf("") }

    fun copyText(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        onCopied("$label copied")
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
            Text(
                text = node.name,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InfoRow("Path", node.path)
                    InfoRow("Type", if (node.isDirectory) "Directory" else node.extension.uppercase().ifEmpty { "File" })
                    if (node.isDirectory) {
                        val info = folderSizeInfo
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (info?.isCalculating == true) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                                Text(
                                    text = when {
                                        info == null -> "Unavailable"
                                        info.isCalculating -> "${formatBytes(info.totalBytes)}..."
                                        else -> "${formatBytes(info.totalBytes)} (${info.totalBytes} bytes)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (info != null && (info.fileCount > 0 || info.folderCount > 0 || !info.isCalculating)) {
                            val fileWord = if (info.fileCount == 1) "file" else "files"
                            val folderWord = if (info.folderCount == 1) "folder" else "folders"
                            InfoRow("Contents", "${info.fileCount} $fileWord, ${info.folderCount} $folderWord")
                        }
                    } else {
                        InfoRow("Size", "${formatBytes(node.size)} (${node.size} bytes)")
                    }
                    if (node.lastModifiedMillis > 0L) {
                        InfoRow("Modified", formatTimestamp(node.lastModifiedMillis, includeTime = true))
                    }
                    if (node.permissions.isNotEmpty()) {
                        InfoRow("Permissions", node.permissions)
                    }
                }
            }

            if (!node.isDirectory) {
                if (hashResult == null && !isComputing) {
                    Button(
                        onClick = onComputeHash,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Tag, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Compute Checksums (MD5 / SHA / BLAKE3)")
                    }
                } else if (isComputing) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(12.dp))
                        Text("Streaming checksums in Rust...")
                    }
                } else if (hashResult != null) {
                    Text("Checksums", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    HashLine("CRC32", hashResult.crc32) { copyText("CRC32", hashResult.crc32) }
                    HashLine("MD5", hashResult.md5) { copyText("MD5", hashResult.md5) }
                    HashLine("SHA-1", hashResult.sha1) { copyText("SHA-1", hashResult.sha1) }
                    HashLine("SHA-256", hashResult.sha256) { copyText("SHA-256", hashResult.sha256) }
                    HashLine("SHA-512", hashResult.sha512) { copyText("SHA-512", hashResult.sha512) }
                    HashLine("BLAKE3", hashResult.blake3) { copyText("BLAKE3", hashResult.blake3) }

                    OutlinedTextField(
                        value = expectedHash,
                        onValueChange = { expectedHash = it.trim().lowercase() },
                        label = { Text("Compare with expected hash") },
                        singleLine = true,
                        trailingIcon = if (expectedHash.isNotEmpty()) {
                            {
                                IconButton(onClick = { expectedHash = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear hash")
                                }
                            }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (expectedHash.isNotEmpty()) {
                        val matched = listOf(
                            "CRC32" to hashResult.crc32,
                            "MD5" to hashResult.md5,
                            "SHA-1" to hashResult.sha1,
                            "SHA-256" to hashResult.sha256,
                            "SHA-512" to hashResult.sha512,
                            "BLAKE3" to hashResult.blake3
                        ).firstOrNull { it.second.equals(expectedHash, ignoreCase = true) }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (matched != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (matched != null) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                                    contentDescription = null,
                                    tint = if (matched != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = if (matched != null) "Match verified (${matched.first})" else "No checksum matches entered hash",
                                    color = if (matched != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HashLine(label: String, value: String, onCopy: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $label")
            }
        }
    }
}
