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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arca.expressive.data.AppSettings
import com.arca.expressive.service.ArchiveJobSpec
import com.arca.expressive.storage.StorageNode
import java.security.SecureRandom
import kotlin.math.roundToInt

private val FORMAT_OPTIONS = listOf("7z", "zip", "tar.zst", "tar.xz", "tar.gz", "tar")
private val LEVEL_LABELS = listOf("Store" to 0, "Fast" to 1, "Normal" to 5, "Max" to 7, "Ultra" to 9)
private val SPLIT_PRESETS = listOf(
    "No split" to 0L,
    "10 MB" to 10L * 1024 * 1024,
    "100 MB" to 100L * 1024 * 1024,
    "700 MB" to 700L * 1024 * 1024,
    "4.7 GB" to 4700L * 1024 * 1024
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateArchiveSheet(
    sources: List<StorageNode>,
    availableItems: List<StorageNode>,
    destDir: String,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onCreate: (ArchiveJobSpec.Compress) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedSourceIds by remember(sources) {
        mutableStateOf(sources.map { it.id }.toSet())
    }
    val effectiveSources = remember(selectedSourceIds, sources, availableItems) {
        val pool = (sources + availableItems).distinctBy { it.id }
        pool.filter { it.id in selectedSourceIds }
    }
    val initialBase = when {
        effectiveSources.size == 1 -> effectiveSources.first().name.substringBeforeLast('.')
        else -> "archive_${System.currentTimeMillis() / 1000}"
    }

    var selectedFormat by remember { mutableStateOf("7z") }
    var fileName by remember { mutableStateOf("$initialBase.7z") }
    var level by remember { mutableIntStateOf(settings.default7zLevel) }
    var method by remember { mutableStateOf("LZMA2") }
    var solidArchive by remember { mutableStateOf(true) }
    var threads by remember { mutableIntStateOf(settings.workerThreads) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var encryptHeaders by remember { mutableStateOf(true) }
    var splitSizeBytes by remember { mutableStateOf(0L) }
    var customSplitMb by remember { mutableStateOf("") }
    var deleteSources by remember { mutableStateOf(settings.deleteAfterCompressionDefault) }
    var separateArchives by remember { mutableStateOf(false) }

    fun updateFormat(fmt: String) {
        selectedFormat = fmt
        val base = fileName
            .removeSuffix(".tar.gz").removeSuffix(".tar.bz2").removeSuffix(".tar.xz").removeSuffix(".tar.zst")
            .substringBeforeLast('.')
        fileName = "$base.$fmt"
        method = when (fmt) {
            "7z" -> "LZMA2"
            "zip" -> "DEFLATE"
            "tar.zst" -> "ZSTD"
            "tar.xz" -> "XZ"
            "tar.gz" -> "GZIP"
            else -> "STORE"
        }
        level = if (fmt == "7z") settings.default7zLevel else settings.defaultZipLevel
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
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Create Archive (${effectiveSources.size} selected)",
                style = MaterialTheme.typography.headlineSmall
            )

            if (sources.isEmpty() && availableItems.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Select items to compress", style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = {
                        selectedSourceIds = if (selectedSourceIds.size == availableItems.size) {
                            emptySet()
                        } else {
                            availableItems.map { it.id }.toSet()
                        }
                    }) {
                        Text(if (selectedSourceIds.size == availableItems.size) "Clear All" else "Select All")
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableItems.take(200).forEach { item ->
                        val picked = item.id in selectedSourceIds
                        FilterChip(
                            selected = picked,
                            onClick = {
                                selectedSourceIds = if (picked) selectedSourceIds - item.id else selectedSourceIds + item.id
                            },
                            label = {
                                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text("Archive Filename") },
                supportingText = { Text("Output folder: $destDir") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Format Selection
            Text("Format", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FORMAT_OPTIONS.forEach { fmt ->
                    FilterChip(
                        selected = selectedFormat == fmt,
                        onClick = { updateFormat(fmt) },
                        label = { Text(fmt.uppercase(), style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            // Compression Level
            Text("Compression Level", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LEVEL_LABELS.forEach { (label, valLevel) ->
                    FilterChip(
                        selected = level == valLevel,
                        onClick = { level = valLevel },
                        label = { Text(label) }
                    )
                }
            }

            // Method selector
            if (selectedFormat == "7z" || selectedFormat == "zip") {
                val methods = if (selectedFormat == "7z") listOf("LZMA2", "LZMA", "STORE")
                else listOf("DEFLATE", "ZSTD", "LZMA", "BZIP2", "STORE")
                Text("Compression Method", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    methods.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m) }
                        )
                    }
                }
            }

            // Parallel Threads Slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("CPU Worker Threads", style = MaterialTheme.typography.labelLarge)
                Text("$threads threads", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = threads.toFloat(),
                onValueChange = { threads = it.roundToInt().coerceIn(1, 8) },
                valueRange = 1f..8f,
                steps = 6
            )

            // Solid Archive toggle (7z)
            if (selectedFormat == "7z") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Solid Archive", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text("Higher ratio across similar files", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = solidArchive, onCheckedChange = { solidArchive = it })
                }
            }

            // AES-256 Encryption
            if (selectedFormat == "7z" || selectedFormat == "zip") {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("AES-256 Password (optional)") },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = {
                                password = generateSecurePassword()
                                showPassword = true
                            }) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = "Generate password")
                            }
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Reveal password"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedFormat == "7z" && password.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Encrypt File Names (Headers)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text("Hide archive file listing without password", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = encryptHeaders, onCheckedChange = { encryptHeaders = it })
                    }
                }
            }

            // Split Volume Presets
            if (selectedFormat == "7z" || selectedFormat == "zip") {
                Text("Split into Volumes", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SPLIT_PRESETS.forEach { (label, bytes) ->
                        FilterChip(
                            selected = splitSizeBytes == bytes && customSplitMb.isEmpty(),
                            onClick = {
                                splitSizeBytes = bytes
                                customSplitMb = ""
                            },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customSplitMb,
                    onValueChange = { v ->
                        customSplitMb = v.filter { it.isDigit() }
                        splitSizeBytes = (customSplitMb.toLongOrNull() ?: 0L) * 1024L * 1024L
                    },
                    label = { Text("Custom split size (MB)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Extra Arca Power Toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Delete source files after compression", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = deleteSources, onCheckedChange = { deleteSources = it })
            }

            if (effectiveSources.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Create separate archive per item", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = separateArchives, onCheckedChange = { separateArchives = it })
                }
            }

            Button(
                onClick = {
                    val outPath = "${destDir.trimEnd('/')}/${fileName.trim()}"
                    onCreate(
                        ArchiveJobSpec.Compress(
                            title = "Creating ${fileName.trim()}",
                            outputPath = outPath,
                            sourcePaths = effectiveSources.map { it.path },
                            format = selectedFormat,
                            level = level,
                            method = method,
                            solid = solidArchive,
                            threads = threads,
                            password = password.ifEmpty { null },
                            encryptHeaders = encryptHeaders,
                            splitSizeBytes = splitSizeBytes,
                            bufferSizeBytes = settings.ioBufferSizeKb * 1024,
                            deleteSourcesAfter = deleteSources,
                            separateArchives = separateArchives
                        )
                    )
                },
                enabled = effectiveSources.isNotEmpty() && fileName.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Rounded.FolderZip, null)
                Spacer(Modifier.width(8.dp))
                Text("Start Compression", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun generateSecurePassword(length: Int = 16): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#%^&*"
    val rnd = SecureRandom()
    return (1..length).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
}
