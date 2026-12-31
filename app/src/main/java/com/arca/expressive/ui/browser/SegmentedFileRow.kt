package com.arca.expressive.ui.browser

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.arca.expressive.ApkIconRequest
import com.arca.expressive.data.AppSettings
import com.arca.expressive.data.FolderStyle
import com.arca.expressive.data.ListDensity
import com.arca.expressive.storage.BackendKind
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.ui.util.formatBytes
import com.arca.expressive.ui.util.formatTimestamp
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SegmentedFileRow(
    node: StorageNode,
    index: Int,
    count: Int,
    selected: Boolean,
    settings: AppSettings,
    showLocationHint: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit = onLongClick,
    onIconClick: () -> Unit = onClick,
    dragPayloadProvider: (() -> String?)? = null,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val handleLongClick = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onLongClick()
    }

    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val colors = ListItemDefaults.colors(
        containerColor = containerColor,
        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer
    )

    val verticalPad = when (settings.listDensity) {
        ListDensity.COMPACT -> 2.dp
        ListDensity.COMFORTABLE -> 6.dp
        ListDensity.SPACIOUS -> 10.dp
    }

    val locationHint = when {
        node.backend == BackendKind.ARCHIVE_VIRTUAL && !node.archiveContainerPath.isNullOrBlank() -> {
            val arcName = File(node.archiveContainerPath).name
            val internalParent = node.archiveInternalPath
                ?.replace('\\', '/')
                ?.trim('/')
                ?.let { p -> if ('/' in p) p.substringBeforeLast('/') else "" }
                .orEmpty()
            if (showLocationHint && internalParent.isNotEmpty()) {
                "Inside $arcName/$internalParent"
            } else {
                "Inside $arcName"
            }
        }
        showLocationHint -> {
            val parent = File(node.path).parent.orEmpty()
            when {
                parent.isEmpty() -> ""
                parent == "/storage/emulated/0" || parent == "/storage/emulated/sdcard" -> "Internal Storage"
                parent.startsWith("/storage/emulated/0/") -> parent.removePrefix("/storage/emulated/0/")
                parent.startsWith("/storage/emulated/sdcard/") -> parent.removePrefix("/storage/emulated/sdcard/")
                else -> parent
            }
        }
        else -> ""
    }

    val metaParts = buildList {
        if (locationHint.isNotEmpty()) {
            add(locationHint)
        }
        if (node.isDirectory) {
            node.childCount?.let { add("$it items") }
        } else {
            if (settings.showSizeMeta) add(formatBytes(node.size))
            node.apkVersionLabel?.let { add(it) }
            node.compressionMethod?.let { add(it) }
        }
        if (settings.showDateMeta && node.lastModifiedMillis > 0L) {
            add(formatTimestamp(node.lastModifiedMillis, includeTime = settings.showTimeMeta))
        }
        if (settings.showPermissionsMeta && node.permissions.isNotEmpty()) {
            add(node.permissions)
        }
    }

    SegmentedListItem(
        selected = selected,
        onClick = onClick,
        onLongClick = handleLongClick,
        shapes = shapes,
        colors = colors,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = verticalPad / 4),
        leadingContent = {
            val iconModifier = if (dragPayloadProvider != null && node.backend != BackendKind.ARCHIVE_VIRTUAL) {
                Modifier
                    .clip(CircleShape)
                    .combinedClickable(onClick = onIconClick, onLongClick = handleLongClick)
                    .dragAndDropSource { _ ->
                        dragPayloadProvider()?.let { payload ->
                            DragAndDropTransferData(ClipData.newPlainText("arca_drag", payload))
                        }
                    }
            } else {
                Modifier
                    .clip(CircleShape)
                    .combinedClickable(onClick = onIconClick, onLongClick = handleLongClick)
            }
            FileThumbnailBox(
                node = node,
                selected = selected,
                settings = settings,
                modifier = iconModifier
            )
        },
        supportingContent = if (metaParts.isNotEmpty() || node.isSymlink || node.isEncrypted) {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (node.isEncrypted) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Encrypted",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    if (node.isSymlink) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "Symlink",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else null,
        content = {
            Text(
                text = node.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (node.isDirectory || selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}

@Composable
fun FileGridCard(
    node: StorageNode,
    selected: Boolean,
    settings: AppSettings,
    showLocationHint: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onIconClick: () -> Unit = onClick,
    dragPayloadProvider: (() -> String?)? = null,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val handleLongClick = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onLongClick()
    }

    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = handleLongClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val iconModifier = if (dragPayloadProvider != null && node.backend != BackendKind.ARCHIVE_VIRTUAL) {
                    Modifier
                        .clip(CircleShape)
                        .combinedClickable(onClick = onIconClick, onLongClick = handleLongClick)
                        .dragAndDropSource { _ ->
                            dragPayloadProvider()?.let { payload ->
                                DragAndDropTransferData(ClipData.newPlainText("arca_drag", payload))
                            }
                        }
                } else {
                    Modifier
                        .clip(CircleShape)
                        .combinedClickable(onClick = onIconClick, onLongClick = handleLongClick)
                }
                FileThumbnailBox(
                    node = node,
                    selected = selected,
                    settings = settings,
                    sizeDp = 52,
                    modifier = iconModifier
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = node.name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (node.isDirectory) {
                    node.childCount?.let { "$it items" } ?: "Folder"
                } else {
                    formatBytes(node.size)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun FileThumbnailBox(
    node: StorageNode,
    selected: Boolean,
    settings: AppSettings,
    sizeDp: Int = 44,
    modifier: Modifier = Modifier
) {
    val shape = when (settings.folderStyle) {
        FolderStyle.ROUNDED_TONAL -> RoundedCornerShape(14.dp)
        FolderStyle.CLASSIC_OUTLINED -> RoundedCornerShape(10.dp)
        FolderStyle.EXPRESSIVE_PILL -> CircleShape
    }

    val defaultFolderBg = when {
        settings.matchThemeFolderColor -> MaterialTheme.colorScheme.secondaryContainer
        settings.folderTintArgb != 0L -> Color(settings.folderTintArgb.toInt()).copy(alpha = 0.22f)
        else -> Color(0xFFFFF3DB)
    }
    val defaultFolderTint = when {
        settings.matchThemeFolderColor -> MaterialTheme.colorScheme.onSecondaryContainer
        settings.folderTintArgb != 0L -> Color(settings.folderTintArgb.toInt())
        else -> Color(0xFFE59C00)
    }

    val folderIcon = when (settings.folderStyle) {
        FolderStyle.CLASSIC_OUTLINED -> Icons.Outlined.Folder
        else -> Icons.Rounded.Folder
    }

    val (bg, tint, icon) = when {
        selected -> Triple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.onPrimary,
            Icons.Rounded.CheckCircle
        )
        node.isDirectory -> Triple(
            defaultFolderBg,
            defaultFolderTint,
            folderIcon
        )
        node.isApk -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Rounded.Android
        )
        node.isArchive -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.FolderZip
        )
        node.isImage -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Rounded.Image
        )
        node.isVideo -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Rounded.VideoFile
        )
        node.isAudio -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Rounded.AudioFile
        )
        node.isDocument -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Rounded.Description
        )
        node.isTextOrCode -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.primary,
            Icons.Rounded.Code
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.Description
        )
    }

    val rawBorder = if (node.isDirectory && settings.folderStyle == FolderStyle.CLASSIC_OUTLINED && !selected) {
        BorderStroke(1.5.dp, tint)
    } else if (!node.isDirectory && settings.fileIconTheme == com.arca.expressive.data.FileIconTheme.OUTLINED && !selected) {
        BorderStroke(1.2.dp, tint.copy(alpha = 0.7f))
    } else null

    val effectiveBg = when {
        selected -> bg
        node.isDirectory -> bg
        settings.fileIconTheme == com.arca.expressive.data.FileIconTheme.MINIMAL -> Color.Transparent
        settings.fileIconTheme == com.arca.expressive.data.FileIconTheme.COLORFUL -> when {
            node.isApk -> Color(0xFFDCFCE7)
            node.isArchive -> Color(0xFFFEF3C7)
            node.isImage -> Color(0xFFDBEAFE)
            node.isVideo -> Color(0xFFFCE7F3)
            node.isAudio -> Color(0xFFEDE9FE)
            node.isDocument -> Color(0xFFE0F2FE)
            else -> bg
        }
        else -> bg
    }
    val effectiveTint = when {
        selected -> tint
        node.isDirectory -> tint
        settings.fileIconTheme == com.arca.expressive.data.FileIconTheme.COLORFUL -> when {
            node.isApk -> Color(0xFF166534)
            node.isArchive -> Color(0xFF92400E)
            node.isImage -> Color(0xFF1E40AF)
            node.isVideo -> Color(0xFF9D174D)
            node.isAudio -> Color(0xFF5B21B6)
            node.isDocument -> Color(0xFF075985)
            else -> tint
        }
        else -> tint
    }

    val border = rawBorder

    Surface(
        shape = shape,
        color = effectiveBg,
        border = border,
        modifier = modifier.size(sizeDp.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (!selected && node.backend != BackendKind.ARCHIVE_VIRTUAL) {
                when {
                    settings.showApkIcons && node.extension == "apk" -> {
                        AsyncImage(
                            model = ApkIconRequest(node.path),
                            contentDescription = node.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size((sizeDp - 8).dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    settings.showThumbnails && (node.isImage || node.isVideo) -> {
                        AsyncImage(
                            model = node.safUri ?: File(node.path),
                            contentDescription = node.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(sizeDp.dp)
                                .clip(shape)
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = effectiveTint,
                            modifier = Modifier.size((sizeDp * 0.54f).dp)
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = effectiveTint,
                    modifier = Modifier.size((sizeDp * 0.54f).dp)
                )
            }
        }
    }
}
