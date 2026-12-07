package com.arca.expressive.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.dp
import com.arca.expressive.storage.BackendKind
import com.arca.expressive.storage.ShizukuStatus
import com.arca.expressive.storage.StorageLocation
import com.arca.expressive.ui.util.formatBytes
import java.io.File

@Composable
fun StorageSwitcherSheet(
    locations: List<StorageLocation>,
    bookmarks: Set<String>,
    shizukuStatus: ShizukuStatus,
    onSelectPath: (String) -> Unit,
    onRequestShizuku: () -> Unit,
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
            Text("Storage & Bookmarks", style = MaterialTheme.typography.headlineSmall)

            // Shizuku Live Banner if not ready
            if (!shizukuStatus.isReady) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (shizukuStatus.binderAlive) "Shizuku Ready to Authorize" else "Shizuku Daemon Inactive",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Needed for Android/data and Android/obb access on Android 11–16",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (shizukuStatus.binderAlive) {
                            Button(onClick = onRequestShizuku) { Text("Grant") }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                locations.forEachIndexed { idx, loc ->
                    val icon = when {
                        loc.id == "internal" -> Icons.Rounded.PhoneAndroid
                        loc.id.startsWith("vol_") -> Icons.Rounded.SdStorage
                        loc.backend == BackendKind.SHIZUKU -> Icons.Rounded.Security
                        loc.backend == BackendKind.ROOT -> Icons.Rounded.Terminal
                        else -> Icons.Rounded.FolderSpecial
                    }
                    SegmentedListItem(
                        onClick = {
                            onSelectPath(loc.path)
                            onDismiss()
                        },
                        shapes = ListItemDefaults.segmentedShapes(idx, locations.size),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        leadingContent = { Icon(icon, null) },
                        supportingContent = {
                            val space = if (loc.totalBytes > 0L) {
                                "${formatBytes(loc.freeBytes)} free of ${formatBytes(loc.totalBytes)}"
                            } else loc.subtitle
                            Text(space)
                        },
                        content = { Text(loc.label, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            if (bookmarks.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("Pinned Bookmarks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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
                            leadingContent = { Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.primary) },
                            supportingContent = { Text(path) },
                            content = { Text(File(path).name.ifEmpty { path }, fontWeight = FontWeight.Medium) }
                        )
                    }
                }
            }
        }
    }
}
