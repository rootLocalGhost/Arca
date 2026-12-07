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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import com.arca.expressive.storage.StorageNode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CaseMode { KEEP, LOWER, UPPER, TITLE }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchRenameSheet(
    nodes: List<StorageNode>,
    onDismiss: () -> Unit,
    onApply: (List<Pair<StorageNode, String>>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var findPattern by remember { mutableStateOf("") }
    var replaceWith by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var useSequential by remember { mutableStateOf(false) }
    var seqPrefix by remember { mutableStateOf("IMG_") }
    var seqStart by remember { mutableIntStateOf(1) }
    var injectDateOrExif by remember { mutableStateOf(false) }
    var caseMode by remember { mutableStateOf(CaseMode.KEEP) }

    val previewPairs = remember(
        nodes, findPattern, replaceWith, useRegex, useSequential, seqPrefix, seqStart, injectDateOrExif, caseMode
    ) {
        val dateFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        nodes.mapIndexed { index, node ->
            val ext = if (!node.isDirectory && node.name.contains('.')) ".${node.name.substringAfterLast('.')}" else ""
            var base = if (!node.isDirectory && node.name.contains('.')) node.name.substringBeforeLast('.') else node.name

            if (useSequential) {
                val num = String.format(Locale.US, "%03d", seqStart + index)
                base = "$seqPrefix$num"
            } else if (findPattern.isNotEmpty()) {
                base = if (useRegex) {
                    runCatching { base.replace(Regex(findPattern), replaceWith) }.getOrDefault(base)
                } else {
                    base.replace(findPattern, replaceWith)
                }
            }

            if (injectDateOrExif) {
                val exifDate = if (node.isImage) {
                    runCatching {
                        ExifInterface(File(node.path)).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                            ?.take(10)?.replace(":", "")
                    }.getOrNull()
                } else null
                val stamp = exifDate ?: dateFmt.format(Date(node.lastModifiedMillis.takeIf { it > 0 } ?: System.currentTimeMillis()))
                base = "${stamp}_$base"
            }

            base = when (caseMode) {
                CaseMode.KEEP -> base
                CaseMode.LOWER -> base.lowercase()
                CaseMode.UPPER -> base.uppercase()
                CaseMode.TITLE -> base.split(" ", "_").joinToString("_") { w ->
                    w.lowercase().replaceFirstChar { it.uppercase() }
                }
            }

            node to "$base$ext"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Batch Multi-Rename (${nodes.size} items)", style = MaterialTheme.typography.headlineSmall)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sequential Numbering (IMG_001)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = useSequential, onCheckedChange = { useSequential = it })
            }

            if (useSequential) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = seqPrefix,
                        onValueChange = { seqPrefix = it },
                        label = { Text("Prefix") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = seqStart.toString(),
                        onValueChange = { seqStart = it.toIntOrNull() ?: 1 },
                        label = { Text("Start #") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = findPattern,
                        onValueChange = { findPattern = it },
                        label = { Text(if (useRegex) "Regex Find" else "Find") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = replaceWith,
                        onValueChange = { replaceWith = it },
                        label = { Text("Replace") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Use Regular Expressions", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = useRegex, onCheckedChange = { useRegex = it })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Prepend EXIF / Modified Date", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = injectDateOrExif, onCheckedChange = { injectDateOrExif = it })
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CaseMode.entries.forEach { cm ->
                    FilterChip(
                        selected = caseMode == cm,
                        onClick = { caseMode = cm },
                        label = { Text(cm.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            Text("Live Preview", style = MaterialTheme.typography.labelLarge)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(previewPairs) { (node, newName) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = node.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            Text(
                                text = newName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { onApply(previewPairs) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.DriveFileRenameOutline, null)
                Spacer(Modifier.width(8.dp))
                Text("Apply Rename")
            }
        }
    }
}
