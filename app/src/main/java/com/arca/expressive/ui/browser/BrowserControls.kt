package com.arca.expressive.ui.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.arca.expressive.data.SortField
import com.arca.expressive.service.ActiveOperationState
import com.arca.expressive.ui.model.BreadcrumbSegment
import com.arca.expressive.ui.model.ClipboardMode
import com.arca.expressive.ui.model.ClipboardState
import com.arca.expressive.ui.model.SearchFileType
import com.arca.expressive.ui.model.StatusPillEvent
import com.arca.expressive.ui.model.StatusPillIcon
import com.arca.expressive.ui.util.formatBytes
import com.arca.expressive.ui.util.formatEta
import com.arca.expressive.ui.util.formatSpeed
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InteractiveBreadcrumbBar(
    segments: List<BreadcrumbSegment>,
    fullPath: String,
    onSegmentClick: (BreadcrumbSegment) -> Unit,
    onRootClick: () -> Unit,
    onPathCopied: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    LaunchedEffect(segments.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        segments.forEachIndexed { idx, seg ->
            val isLast = idx == segments.lastIndex
            val isRoot = idx == 0
            val containerColor = when {
                seg.isArchiveBoundary -> MaterialTheme.colorScheme.tertiaryContainer
                isLast -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val contentColor = when {
                seg.isArchiveBoundary -> MaterialTheme.colorScheme.onTertiaryContainer
                isLast -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = containerColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .combinedClickable(
                        onClick = {
                            if (isRoot) onRootClick() else onSegmentClick(seg)
                        },
                        onLongClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Path", fullPath))
                            onPathCopied("Path copied: $fullPath")
                        }
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (seg.isArchiveBoundary) {
                        Icon(
                            imageVector = Icons.Rounded.FolderZip,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = seg.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
            if (!isLast) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun SortAndFilterHeader(
    sortField: SortField,
    sortAscending: Boolean,
    showHidden: Boolean,
    isGrid: Boolean,
    itemCount: Int,
    onSelectSortField: (SortField) -> Unit,
    onToggleSortDirection: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleGrid: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box {
            SplitButtonLayout(
                leadingButton = {
                    SplitButtonDefaults.TonalLeadingButton(
                        onClick = onToggleSortDirection,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = "Sort order",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = sortField.name.lowercase().replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                },
                trailingButton = {
                    SplitButtonDefaults.TonalTrailingButton(
                        checked = sortMenuExpanded,
                        onCheckedChange = { sortMenuExpanded = it }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Choose sort field",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false }
            ) {
                SortField.entries.forEach { field ->
                    DropdownMenuItem(
                        text = { Text(field.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        onClick = {
                            onSelectSortField(field)
                            sortMenuExpanded = false
                        }
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$itemCount",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ButtonGroup(
                overflowIndicator = { menuState ->
                    ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                }
            ) {
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = showHidden,
                            onCheckedChange = { onToggleHidden() },
                            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = if (showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = "Toggle hidden files",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    menuContent = {}
                )
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = isGrid,
                            onCheckedChange = { onToggleGrid() },
                            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = if (isGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = "Toggle layout",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    menuContent = {}
                )
            }
        }
    }
}

@Composable
fun ExpressiveSelectionToolbar(
    selectedCount: Int,
    isInArchive: Boolean,
    clipboard: ClipboardState?,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onCompress: () -> Unit,
    onDelete: () -> Unit,
    onBatchRename: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onComputeHash: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onNewArchive: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    var moreExpanded by remember { mutableStateOf(false) }

    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
        modifier = modifier
    ) {
        IconButton(
            onClick = onClearSelection,
            modifier = Modifier.align(Alignment.CenterVertically)
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .padding(end = 4.dp)
        ) {
            Text(
                text = "$selectedCount",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.align(Alignment.CenterVertically)
        ) {
            BadgedBox(
                badge = {
                    val badgeCount = if (clipboard?.mode == ClipboardMode.COPY) clipboard.items.size else selectedCount
                    if (badgeCount > 0) {
                        Badge(
                            containerColor = if (clipboard?.mode == ClipboardMode.COPY) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            contentColor = if (clipboard?.mode == ClipboardMode.COPY) {
                                MaterialTheme.colorScheme.onTertiary
                            } else {
                                MaterialTheme.colorScheme.onPrimary
                            }
                        ) {
                            Text(
                                text = if (badgeCount > 99) "99+" else "$badgeCount",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $selectedCount item(s)")
            }
        }
        IconButton(
            onClick = onMove,
            modifier = Modifier.align(Alignment.CenterVertically)
        ) {
            BadgedBox(
                badge = {
                    val badgeCount = if (clipboard?.mode == ClipboardMode.MOVE) clipboard.items.size else selectedCount
                    if (badgeCount > 0) {
                        Badge(
                            containerColor = if (clipboard?.mode == ClipboardMode.MOVE) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            contentColor = if (clipboard?.mode == ClipboardMode.MOVE) {
                                MaterialTheme.colorScheme.onTertiary
                            } else {
                                MaterialTheme.colorScheme.onSecondary
                            }
                        ) {
                            Text(
                                text = if (badgeCount > 99) "99+" else "$badgeCount",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = "Cut $selectedCount item(s)")
            }
        }
        IconButton(
            onClick = onCompress,
            modifier = Modifier.align(Alignment.CenterVertically)
        ) {
            Icon(Icons.Rounded.Archive, contentDescription = "Compress")
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.align(Alignment.CenterVertically)
        ) {
            Icon(Icons.Rounded.Delete, contentDescription = "Delete")
        }
        Box(modifier = Modifier.align(Alignment.CenterVertically)) {
            IconButton(onClick = { moreExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
            }
            DropdownMenu(
                expanded = moreExpanded,
                onDismissRequest = { moreExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Batch Multi-Rename") },
                    leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                    onClick = {
                        moreExpanded = false
                        onBatchRename()
                    }
                )
                if (selectedCount == 1) {
                    DropdownMenuItem(
                        text = { Text("Checksum & Hash") },
                        leadingIcon = { Icon(Icons.Rounded.Tag, null) },
                        onClick = {
                            moreExpanded = false
                            onComputeHash()
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Select All") },
                    leadingIcon = { Icon(Icons.Rounded.SelectAll, null) },
                    onClick = {
                        moreExpanded = false
                        onSelectAll()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Invert Selection") },
                    onClick = {
                        moreExpanded = false
                        onInvertSelection()
                    }
                )
                if (!isInArchive) {
                    DropdownMenuItem(
                        text = { Text("New Folder") },
                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                        onClick = {
                            moreExpanded = false
                            onNewFolder()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("New File") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.NoteAdd, null) },
                        onClick = {
                            moreExpanded = false
                            onNewFile()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("New Archive") },
                        leadingIcon = { Icon(Icons.Rounded.FolderZip, null) },
                        onClick = {
                            moreExpanded = false
                            onNewArchive()
                        }
                    )
                }
            }
        }
    }
}

/**
 * Compact M3 Expressive floating Paste pill anchored above the bottom bar on the right.
 * Displays the active clipboard mode icon (Copy/Cut) with a corner item count badge.
 */
@Composable
fun FloatingPastePill(
    clipboard: ClipboardState,
    onPaste: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isMove = clipboard.mode == ClipboardMode.MOVE
    val count = clipboard.items.size
    val containerColor = if (isMove) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = if (isMove) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val badgeColor = if (isMove) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val badgeContentColor = if (isMove) {
        MaterialTheme.colorScheme.onSecondary
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Surface(
                onClick = onPaste,
                shape = RoundedCornerShape(18.dp),
                color = containerColor
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BadgedBox(
                        badge = {
                            Badge(
                                containerColor = badgeColor,
                                contentColor = badgeContentColor
                            ) {
                                Text(
                                    text = if (count > 99) "99+" else "$count",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (isMove) Icons.Rounded.ContentCut else Icons.Rounded.ContentCopy,
                            contentDescription = if (isMove) "Move $count item(s)" else "Copy $count item(s)",
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = if (isMove) "Paste Here" else "Paste",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear clipboard",
                    tint = contentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun SearchFilterStrip(
    selectedType: SearchFileType,
    recursive: Boolean,
    onSelectType: (SearchFileType) -> Unit,
    onToggleRecursive: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = recursive,
            onClick = onToggleRecursive,
            label = { Text("Subfolders") },
            shape = CircleShape
        )
        SearchFileType.entries.forEach { type ->
            FilterChip(
                selected = selectedType == type,
                onClick = { onSelectType(type) },
                label = { Text(type.label) },
                shape = CircleShape
            )
        }
    }
}

/**
 * Unified, zero-footprint morphing bottom pill:
 * - Normal mode: [ Up ] [ Quick Jump ] [ Search ] [ + Create ]
 * - Search mode: smoothly morphs in-place into an inline filter bar above the keyboard
 */
@Composable
fun BottomExpressivePill(
    isInArchive: Boolean,
    searchActive: Boolean,
    searchQuery: String,
    matchCount: Int,
    onNavigateUp: () -> Unit,
    onOpenQuickJump: () -> Unit,
    onOpenSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onNewArchive: () -> Unit,
    modifier: Modifier = Modifier
) {
    var createMenuExpanded by rememberSaveable { mutableStateOf(false) }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
    ) {
        AnimatedContent(
            targetState = searchActive,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = spring(stiffness = Spring.StiffnessMedium)))
                    .togetherWith(fadeOut(tween(130)) + scaleOut(targetScale = 0.94f))
                    .using(SizeTransform(clip = false))
            },
            modifier = Modifier.animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ),
            label = "bottom_pill_morph"
        ) { isSearching ->
            if (isSearching) {
                val focusRequester = remember { FocusRequester() }
                val keyboard = LocalSoftwareKeyboardController.current

                LaunchedEffect(Unit) {
                    focusRequester.requestFocus()
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Filter files & folders...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboard?.hide()
                                    if (searchQuery.isBlank()) onCloseSearch()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }

                    if (searchQuery.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "$matchCount",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            keyboard?.hide()
                            onCloseSearch()
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close search",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up directory")
                    }
                    Surface(
                        onClick = onOpenQuickJump,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Quick Jump",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Quick Jump",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search")
                    }
                    if (!isInArchive) {
                        Box {
                            Surface(
                                onClick = { createMenuExpanded = !createMenuExpanded },
                                shape = CircleShape,
                                color = if (createMenuExpanded) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (createMenuExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
                                        contentDescription = "Create new",
                                        tint = if (createMenuExpanded) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = createMenuExpanded,
                                onDismissRequest = { createMenuExpanded = false },
                                shape = RoundedCornerShape(22.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                DropdownMenuItem(
                                    text = { Text("New Folder", fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.CreateNewFolder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        createMenuExpanded = false
                                        onNewFolder()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New File", fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.NoteAdd,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    onClick = {
                                        createMenuExpanded = false
                                        onNewFile()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New Archive", fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.FolderZip,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary
                                        )
                                    },
                                    onClick = {
                                        createMenuExpanded = false
                                        onNewArchive()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact inline search pill for TopAppBar when bottomNavigationPill is turned off.
 */
@Composable
fun InlineTopBarSearchField(
    query: String,
    matchCount: Int,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Filter items...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            if (query.isBlank()) onClose()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
            if (query.isNotEmpty()) {
                Text(
                    text = "$matchCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = {
                    keyboard?.hide()
                    onClose()
                },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close search", modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Custom zero-footprint overlay notification & live operation HUD capsule.
 * Replaces all Android notifications, Snackbars, Toasts, and space-stealing banners.
 * Appears ONLY when active or when an event occurs, and auto-vanishes when done.
 */
@Composable
fun ArcaDynamicCapsule(
    operationState: ActiveOperationState,
    statusEvent: StatusPillEvent?,
    onTogglePause: () -> Unit,
    onCancelOperation: () -> Unit,
    onDismissStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showRunning = operationState.isRunning
    val showCapsule = showRunning || statusEvent != null
    var expanded by rememberSaveable { mutableStateOf(false) }

    AnimatedVisibility(
        visible = showCapsule,
        enter = slideInVertically(
            initialOffsetY = { -it - 24 },
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f)
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
            targetOffsetY = { -it - 24 },
            animationSpec = tween(180)
        ) + fadeOut(tween(140)),
        modifier = modifier
    ) {
        if (showRunning) {
            Surface(
                onClick = { expanded = !expanded },
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .animateContentSize(
                            animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = operationState.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val pct = if (operationState.totalBytes > 0L) {
                                "${(operationState.progressFraction * 100).roundToInt()}% • "
                            } else ""
                            Text(
                                text = "$pct${formatSpeed(operationState.bytesPerSec)} • ETA ${formatEta(operationState.etaSeconds)}" +
                                    if (operationState.queuedCount > 0) " • +${operationState.queuedCount} queued" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onTogglePause, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = if (operationState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (operationState.isPaused) "Resume" else "Pause",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = onCancelOperation, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cancel",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Details",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    if (operationState.totalBytes > 0L) {
                        LinearWavyProgressIndicator(
                            progress = { operationState.progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (expanded) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = operationState.currentEntry.ifEmpty { "Streaming..." },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (operationState.totalBytes > 0L) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${formatBytes(operationState.bytesProcessed)} / ${formatBytes(operationState.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        } else if (statusEvent != null) {
            var dragOffsetY by remember(statusEvent.id) { mutableFloatStateOf(0f) }
            val progress = remember(statusEvent.id) { Animatable(1f) }

            LaunchedEffect(statusEvent.id) {
                progress.snapTo(1f)
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = statusEvent.durationMs.toInt(), easing = LinearEasing)
                )
            }

            val (containerColor, contentColor, icon) = when (statusEvent.iconType) {
                StatusPillIcon.CHECK -> Triple(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.onPrimaryContainer,
                    Icons.Rounded.CheckCircle
                )
                StatusPillIcon.ARCHIVE -> Triple(
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                    Icons.Rounded.Archive
                )
                StatusPillIcon.WARNING -> Triple(
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                    Icons.Rounded.WarningAmber
                )
                StatusPillIcon.DELETE -> Triple(
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                    Icons.Rounded.Delete
                )
                StatusPillIcon.ERROR -> Triple(
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                    Icons.Rounded.Error
                )
                StatusPillIcon.INFO -> Triple(
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    MaterialTheme.colorScheme.onSurface,
                    Icons.Rounded.Info
                )
            }

            Surface(
                onClick = onDismissStatus,
                shape = RoundedCornerShape(26.dp),
                color = containerColor,
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(min = 200.dp, max = 360.dp)
                    .offset { IntOffset(0, dragOffsetY.roundToInt().coerceAtMost(12)) }
                    .pointerInput(statusEvent.id) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragOffsetY < -36f) onDismissStatus()
                                dragOffsetY = 0f
                            },
                            onDragCancel = { dragOffsetY = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                dragOffsetY = (dragOffsetY + dragAmount).coerceAtMost(12f)
                            }
                        )
                    }
            ) {
                Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = statusEvent.message,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.value)
                                .height(2.5.dp)
                                .background(contentColor.copy(alpha = 0.35f))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Custom M3 Expressive input dialog replacing Android's stock AlertDialog.
 */
@Composable
fun ArcaCustomInputDialog(
    title: String,
    icon: ImageVector,
    label: String,
    value: String,
    confirmLabel: String = "Create",
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = { Text(label) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm,
                        enabled = value.isNotBlank(),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text(confirmLabel) }
                }
            }
        }
    }
}

/**
 * Custom M3 Expressive warning / confirmation overlay replacing Android's stock AlertDialog.
 */
@Composable
fun ArcaCustomWarningDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String = "Cancel",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isDestructive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (isDestructive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text(dismissLabel) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(16.dp),
                        colors = if (isDestructive) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        }
                    ) { Text(confirmLabel) }
                }
            }
        }
    }
}

@Composable
fun CreateFabMenu(
    onNewFolder: () -> Unit,
    onNewArchive: () -> Unit,
    onNewFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    FloatingActionButtonMenu(
        expanded = expanded,
        modifier = modifier,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = { expanded = !expanded }
            ) {
                val imageVector by remember {
                    derivedStateOf {
                        if (checkedProgress > 0.5f) Icons.Rounded.Close else Icons.Rounded.Add
                    }
                }
                Icon(
                    painter = rememberVectorPainter(imageVector),
                    contentDescription = "Create menu",
                    modifier = Modifier.animateIcon({ checkedProgress })
                )
            }
        }
    ) {
        FloatingActionButtonMenuItem(
            onClick = {
                expanded = false
                onNewFolder()
            },
            icon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
            text = { Text("New Folder") }
        )
        FloatingActionButtonMenuItem(
            onClick = {
                expanded = false
                onNewArchive()
            },
            icon = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
            text = { Text("New Archive") }
        )
        FloatingActionButtonMenuItem(
            onClick = {
                expanded = false
                onNewFile()
            },
            icon = { Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = null) },
            text = { Text("New File") }
        )
    }
}
