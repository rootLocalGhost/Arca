package com.arca.expressive.ui.settings

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arca.expressive.BuildConfig
import com.arca.expressive.R
import com.arca.expressive.data.AppSettings
import com.arca.expressive.data.ArchiveTapBehavior
import com.arca.expressive.data.BackBehavior
import com.arca.expressive.data.BackgroundStyle
import com.arca.expressive.data.ContrastLevel
import com.arca.expressive.data.ExternalArchiveAction
import com.arca.expressive.data.FileIconTheme
import com.arca.expressive.data.FileTapBehavior
import com.arca.expressive.data.FolderStyle
import com.arca.expressive.data.FontScaleOption
import com.arca.expressive.data.ListDensity
import com.arca.expressive.data.OverwritePolicy
import com.arca.expressive.data.RootAccessType
import com.arca.expressive.data.SevenZMethod
import com.arca.expressive.data.SortField
import com.arca.expressive.data.ToolbarTintMode
import com.arca.expressive.search.SearchIndexStats
import com.arca.expressive.storage.ShizukuStatus
import com.arca.expressive.ui.components.ArcaDynamicLogo
import com.arca.expressive.ui.sheets.ChangelogSheet
import com.arca.expressive.ui.strata.StrataPickerMode
import com.arca.expressive.ui.strata.StrataVisualPathPickerDialog
import com.arca.expressive.ui.theme.PresetSeeds
import com.arca.expressive.ui.util.formatFriendlyPath
import com.arca.expressive.ui.util.formatTimestamp
import com.arca.expressive.ui.viewmodel.SettingsViewModel
import java.io.File
import kotlin.math.roundToInt

private enum class SettingsCategory(val title: String, val subtitle: String) {
    HUB("Settings", "Customize Arca"),
    GENERAL("General", "Search index, startup folder & defaults"),
    APPEARANCE("Appearance", "Arca Lime colors, contrast & motion"),
    FILE_LIST("File List", "Sorting, hidden files & metadata"),
    ARCHIVE_ENGINE("Archive Engine", "Rust threads, buffers & ZIP encoding"),
    STRATA("Strata & Safeguards", "Protected paths, exclusions & stale age"),
    PRIVILEGED("Privileged Access", "Shizuku Android/data bridge & Root")
}

private val ZIP_ENCODINGS = listOf(
    "UTF-8", "IBM866", "windows-1251", "Shift_JIS", "GBK", "Big5", "EUC-KR", "windows-1252"
)

@Composable
private fun SettingsCategory.localizedTitle(): String = when (this) {
    SettingsCategory.HUB -> stringResource(R.string.settings_title)
    SettingsCategory.GENERAL -> stringResource(R.string.settings_general_title)
    SettingsCategory.APPEARANCE -> stringResource(R.string.settings_appearance_title)
    SettingsCategory.FILE_LIST -> stringResource(R.string.settings_filelist_title)
    SettingsCategory.ARCHIVE_ENGINE -> stringResource(R.string.settings_archive_title)
    SettingsCategory.STRATA -> stringResource(R.string.settings_strata_title)
    SettingsCategory.PRIVILEGED -> stringResource(R.string.settings_privileged_title)
}

@Composable
private fun SettingsCategory.localizedSubtitle(): String = when (this) {
    SettingsCategory.HUB -> stringResource(R.string.settings_subtitle)
    SettingsCategory.GENERAL -> stringResource(R.string.settings_general_subtitle)
    SettingsCategory.APPEARANCE -> stringResource(R.string.settings_appearance_subtitle)
    SettingsCategory.FILE_LIST -> stringResource(R.string.settings_filelist_subtitle)
    SettingsCategory.ARCHIVE_ENGINE -> stringResource(R.string.settings_archive_subtitle)
    SettingsCategory.STRATA -> stringResource(R.string.settings_strata_subtitle)
    SettingsCategory.PRIVILEGED -> stringResource(R.string.settings_privileged_subtitle)
}

@Composable
fun SettingsHubScreen(
    viewModel: SettingsViewModel,
    onBackToBrowser: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val indexStats by viewModel.searchIndexStats.collectAsStateWithLifecycle()
    var category by remember { mutableStateOf(SettingsCategory.HUB) }
    var showChangelog by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    BackHandler {
        if (category == SettingsCategory.HUB) onBackToBrowser()
        else category = SettingsCategory.HUB
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(category.localizedTitle(), fontWeight = FontWeight.Bold) },
                subtitle = { Text(category.localizedSubtitle()) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (category == SettingsCategory.HUB) onBackToBrowser()
                        else category = SettingsCategory.HUB
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = category,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "settings_category_transition"
        ) { activeCategory ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                when (activeCategory) {
                    SettingsCategory.HUB -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    ArcaDynamicLogo(size = 60.dp, animating = settings.animationsEnabled)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Arca",
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primary
                                            ) {
                                                Text(
                                                    text = "v${BuildConfig.VERSION_NAME}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "Material 3 Expressive • Rust Archive Core",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            ShizukuStatusCard(
                                status = shizukuStatus,
                                onRequest = { viewModel.requestShizukuPermission() },
                                onClick = { category = SettingsCategory.PRIVILEGED }
                            )
                        }
                        item {
                            SettingsSectionHeader(stringResource(R.string.settings_categories))
                            Spacer(Modifier.height(8.dp))
                            val cats = listOf(
                                Triple(SettingsCategory.GENERAL, Icons.Rounded.Tune, MaterialShapes.Cookie7Sided.toShape()),
                                Triple(SettingsCategory.APPEARANCE, Icons.Rounded.Palette, MaterialShapes.Clover4Leaf.toShape()),
                                Triple(SettingsCategory.FILE_LIST, Icons.AutoMirrored.Rounded.ViewList, MaterialShapes.SoftBurst.toShape()),
                                Triple(SettingsCategory.ARCHIVE_ENGINE, Icons.Rounded.Speed, MaterialShapes.Sunny.toShape()),
                                Triple(SettingsCategory.STRATA, Icons.Rounded.Shield, MaterialShapes.Cookie6Sided.toShape()),
                                Triple(SettingsCategory.PRIVILEGED, Icons.Rounded.Security, MaterialShapes.Arch.toShape())
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                                cats.forEachIndexed { idx, (cat, icon, shape) ->
                                    SegmentedListItem(
                                        onClick = { category = cat },
                                        shapes = ListItemDefaults.segmentedShapes(idx, cats.size),
                                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                        leadingContent = {
                                            ExpressiveCategoryBadge(icon = icon, shape = shape)
                                        },
                                        trailingContent = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        supportingContent = { Text(cat.localizedSubtitle()) },
                                        content = { Text(cat.localizedTitle(), fontWeight = FontWeight.SemiBold) }
                                    )
                                }
                            }
                        }
                        item {
                            SettingsSectionHeader(stringResource(R.string.settings_about))
                            Spacer(Modifier.height(8.dp))
                            SegmentedListItem(
                                onClick = { showChangelog = true },
                                shapes = ListItemDefaults.segmentedShapes(0, 1),
                                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                leadingContent = {
                                    ExpressiveCategoryBadge(
                                        icon = Icons.Rounded.History,
                                        shape = MaterialShapes.Cookie9Sided.toShape()
                                    )
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                supportingContent = { Text("View changes in v${BuildConfig.VERSION_NAME} and past releases") },
                                content = { Text(stringResource(R.string.settings_changelog_title), fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }

                    SettingsCategory.GENERAL -> item {
                        GeneralSettingsSection(
                            settings = settings,
                            indexStats = indexStats,
                            onUpdate = { viewModel.updateSettings(it) },
                            onRebuildIndex = { viewModel.rebuildSearchIndex() },
                            onClearIndex = { viewModel.clearSearchIndex() }
                        )
                    }
                    SettingsCategory.APPEARANCE -> item {
                        AppearanceSettingsSection(settings) { viewModel.updateSettings(it) }
                    }
                    SettingsCategory.FILE_LIST -> item {
                        FileListSettingsSection(settings, shizukuStatus) { viewModel.updateSettings(it) }
                    }
                    SettingsCategory.ARCHIVE_ENGINE -> item {
                        ArchiveEngineSettingsSection(settings) { viewModel.updateSettings(it) }
                    }
                    SettingsCategory.STRATA -> item {
                        StrataSafeguardsSettingsSection(settings) { viewModel.updateSettings(it) }
                    }
                    SettingsCategory.PRIVILEGED -> item {
                        PrivilegedSettingsSection(
                            settings = settings,
                            shizukuStatus = shizukuStatus,
                            onUpdate = { viewModel.updateSettings(it) },
                            onRequestShizuku = { viewModel.requestShizukuPermission() },
                            onRefreshShizuku = { viewModel.refreshShizuku() }
                        )
                    }
                }
            }
        }
    }

    if (showChangelog) {
        ChangelogSheet(
            latestOnlyInitial = false,
            onDismiss = { showChangelog = false }
        )
    }
}

/* -------------------------------------------------------------------------- */
/*                       SHARED HUB-STYLE BUILDING BLOCKS                     */
/* -------------------------------------------------------------------------- */

@Composable
private fun SettingsSectionHeader(
    title: String,
    subtitle: String? = null
) {
    Column(modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExpressiveCategoryBadge(icon: ImageVector, shape: Shape) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(42.dp)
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
}

private data class SwitchEntry(
    val title: String,
    val subtitle: String?,
    val checked: Boolean,
    val icon: ImageVector? = null,
    val onChange: (Boolean) -> Unit
)

@Composable
private fun SegmentedSwitchGroup(
    items: List<SwitchEntry>
) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        items.forEachIndexed { idx, entry ->
            SegmentedListItem(
                onClick = { entry.onChange(!entry.checked) },
                shapes = ListItemDefaults.segmentedShapes(idx, items.size),
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                leadingContent = entry.icon?.let { ic ->
                    {
                        Icon(
                            imageVector = ic,
                            contentDescription = null,
                            tint = if (entry.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                },
                supportingContent = entry.subtitle?.let { { Text(it) } },
                trailingContent = {
                    Switch(checked = entry.checked, onCheckedChange = entry.onChange)
                },
                content = {
                    Text(entry.title, fontWeight = FontWeight.SemiBold)
                }
            )
        }
    }
}

@Composable
private fun SegmentedOptionBlock(
    index: Int,
    count: Int,
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    Surface(
        shape = shapes.shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!badge.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun ShizukuStatusCard(
    status: ShizukuStatus,
    onRequest: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = if (status.isReady) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = MaterialShapes.Pill.toShape(),
                    color = if (status.isReady) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = if (status.isReady) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = when {
                            status.isReady -> "Shizuku IPC Active (UID ${status.uid})"
                            status.binderAlive -> "Shizuku Running • Grant Access"
                            else -> "Shizuku Daemon Inactive"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Android/data & Android/obb zero-copy bridge",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (status.binderAlive && !status.permissionGranted) {
                Button(onClick = onRequest, shape = CircleShape) { Text("Grant") }
            }
        }
    }
}

/* -------------------------------------------------------------------------- */
/*                               1. GENERAL TAB                               */
/* -------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneralSettingsSection(
    settings: AppSettings,
    indexStats: SearchIndexStats,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onRebuildIndex: () -> Unit,
    onClearIndex: () -> Unit
) {
    val primaryRoot = remember { Environment.getExternalStorageDirectory().absolutePath }
    var pickingHomeFolder by remember { mutableStateOf(false) }
    var pickingArchiveFolder by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // Instant Search Pre-Index
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader(
                title = "Instant Search Index",
                subtitle = "Pre-indexes files & folders locally for near-instant search"
            )
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedListItem(
                    onClick = { onUpdate { it.copy(searchIndexEnabled = !it.searchIndexEnabled) } },
                    shapes = ListItemDefaults.segmentedShapes(0, 2),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    leadingContent = {
                        ExpressiveCategoryBadge(
                            icon = Icons.Rounded.Search,
                            shape = MaterialShapes.Cookie7Sided.toShape()
                        )
                    },
                    supportingContent = {
                        val subtitle = when {
                            !settings.searchIndexEnabled -> "Disabled — uses live storage scan on each search"
                            indexStats.isIndexing -> "Indexing storage in background..."
                            indexStats.entryCount > 0 -> {
                                val updated = if (indexStats.lastIndexedMillis > 0L) {
                                    " • ${formatTimestamp(indexStats.lastIndexedMillis, includeTime = true)}"
                                } else ""
                                "${indexStats.entryCount} items across ${indexStats.dirCount} folders$updated"
                            }
                            else -> "Enabled — index will build automatically"
                        }
                        Text(subtitle)
                    },
                    trailingContent = {
                        Switch(
                            checked = settings.searchIndexEnabled,
                            onCheckedChange = { v -> onUpdate { it.copy(searchIndexEnabled = v) } }
                        )
                    },
                    content = { Text("Pre-index files & folders", fontWeight = FontWeight.SemiBold) }
                )

                SegmentedOptionBlock(
                    index = 1,
                    count = 2,
                    title = "Index Maintenance",
                    subtitle = "Incremental updates run automatically on launch"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onRebuildIndex,
                            enabled = !indexStats.isIndexing,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (indexStats.isIndexing) "Indexing..." else "Rebuild")
                        }
                        OutlinedButton(
                            onClick = onClearIndex,
                            enabled = !indexStats.isIndexing && indexStats.entryCount > 0,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clear")
                        }
                    }
                }
            }
        }

        // Startup Folder
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Startup")
            SegmentedListItem(
                onClick = { pickingHomeFolder = true },
                shapes = ListItemDefaults.segmentedShapes(0, 1),
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                leadingContent = {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                supportingContent = { Text(formatFriendlyPath(settings.homeFolder, primaryRoot), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                content = { Text("Home Folder", fontWeight = FontWeight.SemiBold) }
            )
        }

        // Navigation & Archive Actions
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Opening & Navigation Actions")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedOptionBlock(index = 0, count = 5, title = "External Archive Opening Action", subtitle = "When opening an archive from another app") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ExternalArchiveAction.entries.forEach { act ->
                            FilterChip(
                                selected = settings.externalArchiveAction == act,
                                onClick = { onUpdate { it.copy(externalArchiveAction = act) } },
                                label = { Text(act.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 1, count = 5, title = "Archive Opening Action", subtitle = "Single-tap inside Arca") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ArchiveTapBehavior.entries.forEach { b ->
                            FilterChip(
                                selected = settings.archiveTapBehavior == b,
                                onClick = { onUpdate { it.copy(archiveTapBehavior = b) } },
                                label = { Text(b.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 2, count = 5, title = "File Opening Action", subtitle = "Built-in viewers vs. system apps") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FileTapBehavior.entries.forEach { f ->
                            FilterChip(
                                selected = settings.fileTapBehavior == f,
                                onClick = { onUpdate { it.copy(fileTapBehavior = f) } },
                                label = { Text(f.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 3, count = 5, title = "Overwrite Confirmation Policy") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OverwritePolicy.entries.forEach { p ->
                            FilterChip(
                                selected = settings.overwritePolicy == p,
                                onClick = { onUpdate { it.copy(overwritePolicy = p) } },
                                label = { Text(p.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 4, count = 5, title = "Back Button Action") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BackBehavior.entries.forEach { b ->
                            FilterChip(
                                selected = settings.backBehavior == b,
                                onClick = { onUpdate { it.copy(backBehavior = b) } },
                                label = { Text(b.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }
        }

        // Safety & Archive Storage
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Safety & Archive Storage")
            SegmentedSwitchGroup(
                items = listOf(
                    SwitchEntry("Confirm before aborting jobs", "Ask before cancelling active tasks (turn off to avoid confirmation)", settings.confirmAbort) { v ->
                        onUpdate { it.copy(confirmAbort = v) }
                    },
                    SwitchEntry("Delete source after compression", "Default toggle in Create Archive", settings.deleteAfterCompressionDefault) { v ->
                        onUpdate { it.copy(deleteAfterCompressionDefault = v) }
                    },
                    SwitchEntry("Interactive paste", "Preview destination & conflicts before pasting", settings.interactivePaste) { v ->
                        onUpdate { it.copy(interactivePaste = v) }
                    },
                    SwitchEntry("Use a folder to store archives", "Save newly created archives to a dedicated folder", settings.useArchiveFolder) { v ->
                        onUpdate { it.copy(useArchiveFolder = v) }
                    }
                )
            )
            if (settings.useArchiveFolder) {
                SegmentedListItem(
                    onClick = { pickingArchiveFolder = true },
                    shapes = ListItemDefaults.segmentedShapes(0, 1),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    leadingContent = {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    supportingContent = { Text(formatFriendlyPath(settings.defaultArchiveFolder, primaryRoot), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    content = { Text("Store New Archives In", fontWeight = FontWeight.SemiBold) }
                )
            }
        }
    }

    if (pickingHomeFolder) {
        StrataVisualPathPickerDialog(
            mode = StrataPickerMode.PROTECT,
            initialPath = settings.homeFolder.ifBlank { primaryRoot },
            primaryRoot = primaryRoot,
            selectedPaths = setOf(settings.homeFolder),
            onTogglePath = { path ->
                onUpdate { it.copy(homeFolder = path) }
                pickingHomeFolder = false
            },
            onDismiss = { pickingHomeFolder = false }
        )
    }

    if (pickingArchiveFolder) {
        StrataVisualPathPickerDialog(
            mode = StrataPickerMode.PROTECT,
            initialPath = settings.defaultArchiveFolder.ifBlank { primaryRoot },
            primaryRoot = primaryRoot,
            selectedPaths = setOf(settings.defaultArchiveFolder),
            onTogglePath = { path ->
                onUpdate { it.copy(defaultArchiveFolder = path) }
                pickingArchiveFolder = false
            },
            onDismiss = { pickingArchiveFolder = false }
        )
    }
}

/* -------------------------------------------------------------------------- */
/*                              2. APPEARANCE TAB                             */
/* -------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSettingsSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val primaryRoot = remember { Environment.getExternalStorageDirectory().absolutePath }
    var pickingBgPath by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // Color & Theme
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader(
                title = "Color & Theme",
                subtitle = "Signature Arca Lime default • Optional Material You"
            )
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                val colorCount = if (settings.dynamicColor) 3 else 4
                SegmentedListItem(
                    onClick = { onUpdate { it.copy(dynamicColor = !it.dynamicColor) } },
                    shapes = ListItemDefaults.segmentedShapes(0, colorCount),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    supportingContent = { Text("Override Lime with Material You (Android 12+)") },
                    trailingContent = {
                        Switch(checked = settings.dynamicColor, onCheckedChange = { v -> onUpdate { it.copy(dynamicColor = v) } })
                    },
                    content = { Text("Dynamic Wallpaper Color", fontWeight = FontWeight.SemiBold) }
                )

                var nextIdx = 1
                if (!settings.dynamicColor) {
                    SegmentedOptionBlock(index = nextIdx++, count = colorCount, title = "Seed Color") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PresetSeeds.forEach { (name, argb) ->
                                val selected = settings.seedColorArgb == argb
                                val swatchColor = Color(argb.toInt())
                                val checkTint = if (swatchColor.luminance() > 0.5f) Color(0xFF141F0D) else Color.White
                                Surface(
                                    shape = if (selected) MaterialShapes.Cookie7Sided.toShape() else CircleShape,
                                    color = swatchColor,
                                    border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null,
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clickable { onUpdate { it.copy(seedColorArgb = argb) } }
                                ) {
                                    if (selected) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Check, contentDescription = name, tint = checkTint, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SegmentedOptionBlock(index = nextIdx++, count = colorCount, title = "Theme Mode") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("System" to 0, "Light" to 1, "Dark" to 2, "Black" to 3).forEach { (label, mode) ->
                            FilterChip(
                                selected = settings.darkModeOverride == mode,
                                onClick = { onUpdate { it.copy(darkModeOverride = mode) } },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                    }
                }

                SegmentedOptionBlock(index = nextIdx, count = colorCount, title = "Contrast Level") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ContrastLevel.entries.forEach { lvl ->
                            FilterChip(
                                selected = settings.contrastLevel == lvl,
                                onClick = { onUpdate { it.copy(contrastLevel = lvl) } },
                                label = { Text(lvl.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }
        }

        // Language, Toolbar & Background
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Language, Toolbar & Background")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                val bgCount = if (settings.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE) 4 else 3
                SegmentedOptionBlock(index = 0, count = bgCount, title = stringResource(R.string.settings_language)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            stringResource(R.string.settings_language_system) to "SYSTEM",
                            "English" to "en",
                            "বাংলা" to "bn"
                        ).forEach { (label, code) ->
                            FilterChip(
                                selected = settings.appLanguage == code,
                                onClick = { onUpdate { it.copy(appLanguage = code) } },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 1, count = bgCount, title = "Toolbar Color") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ToolbarTintMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.toolbarTintMode == mode,
                                onClick = { onUpdate { it.copy(toolbarTintMode = mode) } },
                                label = { Text(mode.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 2, count = bgCount, title = "Background") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BackgroundStyle.entries.forEach { st ->
                            FilterChip(
                                selected = settings.backgroundStyle == st,
                                onClick = { onUpdate { it.copy(backgroundStyle = st) } },
                                label = { Text(st.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                if (settings.backgroundStyle == BackgroundStyle.CUSTOM_IMAGE) {
                    SegmentedListItem(
                        onClick = { pickingBgPath = true },
                        shapes = ListItemDefaults.segmentedShapes(3, bgCount),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        leadingContent = {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        supportingContent = {
                            Text(
                                text = if (settings.customBackgroundPath.isNotBlank()) formatFriendlyPath(settings.customBackgroundPath, primaryRoot) else "Tap to choose an image file",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        content = { Text("Custom Background Image", fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        }

        // Folders, Icons & Sizing
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Icons, Sizing & Thumbnails")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedOptionBlock(index = 0, count = 8, title = "File Icon Theme") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FileIconTheme.entries.forEach { th ->
                            FilterChip(
                                selected = settings.fileIconTheme == th,
                                onClick = { onUpdate { it.copy(fileIconTheme = th) } },
                                label = { Text(th.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 1, count = 8, title = "Folder Icon Theme") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FolderStyle.entries.forEach { st ->
                            FilterChip(
                                selected = settings.folderStyle == st,
                                onClick = { onUpdate { it.copy(folderStyle = st) } },
                                label = { Text(st.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 2, count = 8, title = "Folder Tint") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PresetSeeds.forEach { (name, argb) ->
                            val selected = settings.folderTintArgb == argb
                            val swatchColor = Color(argb.toInt())
                            val checkTint = if (swatchColor.luminance() > 0.5f) Color(0xFF141F0D) else Color.White
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(if (selected) MaterialShapes.Clover4Leaf.toShape() else CircleShape)
                                    .background(swatchColor)
                                    .clickable { onUpdate { it.copy(folderTintArgb = argb) } },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) Icon(Icons.Rounded.Check, name, tint = checkTint, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                SegmentedOptionBlock(index = 3, count = 8, title = "List Item Size") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ListDensity.entries.forEach { d ->
                            FilterChip(
                                selected = settings.listDensity == d,
                                onClick = { onUpdate { it.copy(listDensity = d) } },
                                label = { Text(d.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 4, count = 8, title = "Font Size") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FontScaleOption.entries.forEach { fs ->
                            FilterChip(
                                selected = settings.fontScale == fs,
                                onClick = { onUpdate { it.copy(fontScale = fs) } },
                                label = { Text(fs.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedListItem(
                    onClick = { onUpdate { it.copy(matchThemeFolderColor = !it.matchThemeFolderColor) } },
                    shapes = ListItemDefaults.segmentedShapes(5, 8),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    supportingContent = { Text("Use active theme primary tint for folders") },
                    trailingContent = { Switch(checked = settings.matchThemeFolderColor, onCheckedChange = { v -> onUpdate { it.copy(matchThemeFolderColor = v) } }) },
                    content = { Text("Match theme colors for folders", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onUpdate { it.copy(showThumbnails = !it.showThumbnails) } },
                    shapes = ListItemDefaults.segmentedShapes(6, 8),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    supportingContent = { Text("Render image & video previews in list & grid") },
                    trailingContent = { Switch(checked = settings.showThumbnails, onCheckedChange = { v -> onUpdate { it.copy(showThumbnails = v) } }) },
                    content = { Text("Image & video thumbnails", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onUpdate { it.copy(showApkIcons = !it.showApkIcons) } },
                    shapes = ListItemDefaults.segmentedShapes(7, 8),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    supportingContent = { Text("Decode app icons for .apk files") },
                    trailingContent = { Switch(checked = settings.showApkIcons, onCheckedChange = { v -> onUpdate { it.copy(showApkIcons = v) } }) },
                    content = { Text("Extract APK app icons", fontWeight = FontWeight.SemiBold) }
                )
            }
        }

        // Workspace & Motion
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Workspace, FAB & Motion")
            SegmentedSwitchGroup(
                items = listOf(
                    SwitchEntry("Animations & transitions", "Spring motion, logo animation & tab fades (off = instant)", settings.animationsEnabled, Icons.Rounded.Bolt) { v ->
                        onUpdate { it.copy(animationsEnabled = v) }
                    },
                    SwitchEntry("Fast scrolling", "Show quick-scrub scrollbar in long folders", settings.fastScrollingEnabled) { v ->
                        onUpdate { it.copy(fastScrollingEnabled = v) }
                    },
                    SwitchEntry("Favorites panel", "Show pinned bookmarks for quick access", settings.showFavoritesPanel) { v ->
                        onUpdate { it.copy(showFavoritesPanel = v) }
                    },
                    SwitchEntry("Floating action buttons", "Show bottom pill bar (Super, Search & +)", settings.bottomNavigationPill) { v ->
                        onUpdate { it.copy(bottomNavigationPill = v) }
                    },
                    SwitchEntry("Semi-transparent FAB", "Slightly translucent floating controls", settings.semiTransparentFab) { v ->
                        onUpdate { it.copy(semiTransparentFab = v) }
                    },
                    SwitchEntry("Two-tab dual pane layout", "Side-by-side or swipeable tabs", settings.twoTabLayout) { v ->
                        onUpdate { it.copy(twoTabLayout = v) }
                    }
                )
            )
        }
    }

    if (pickingBgPath) {
        StrataVisualPathPickerDialog(
            mode = StrataPickerMode.PROTECT,
            initialPath = settings.customBackgroundPath.ifBlank { primaryRoot },
            primaryRoot = primaryRoot,
            selectedPaths = if (settings.customBackgroundPath.isNotBlank()) setOf(settings.customBackgroundPath) else emptySet(),
            onTogglePath = { path ->
                onUpdate { it.copy(customBackgroundPath = path) }
                pickingBgPath = false
            },
            onDismiss = { pickingBgPath = false }
        )
    }
}

/* -------------------------------------------------------------------------- */
/*                               3. FILE LIST TAB                             */
/* -------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FileListSettingsSection(
    settings: AppSettings,
    shizukuStatus: ShizukuStatus,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Default Sorting")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedOptionBlock(index = 0, count = 5, title = "Sort Field") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SortField.entries.forEach { sf ->
                            FilterChip(
                                selected = settings.defaultSortField == sf,
                                onClick = { onUpdate { it.copy(defaultSortField = sf) } },
                                label = { Text(sf.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                val toggles = listOf(
                    SwitchEntry("Sort ascending by default", "A→Z, smallest→largest", settings.sortAscending) { v -> onUpdate { it.copy(sortAscending = v) } },
                    SwitchEntry("Show folders before files", "Keep directories grouped at top", settings.foldersFirst) { v -> onUpdate { it.copy(foldersFirst = v) } },
                    SwitchEntry("Show '..' parent row", "Quick parent directory entry", settings.showParentRow) { v -> onUpdate { it.copy(showParentRow = v) } },
                    SwitchEntry("Show hidden '.' files", "Display dotfiles by default", settings.showHiddenFiles) { v -> onUpdate { it.copy(showHiddenFiles = v) } }
                )
                toggles.forEachIndexed { idx, entry ->
                    SegmentedListItem(
                        onClick = { entry.onChange(!entry.checked) },
                        shapes = ListItemDefaults.segmentedShapes(idx + 1, 5),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        supportingContent = entry.subtitle?.let { { Text(it) } },
                        trailingContent = { Switch(checked = entry.checked, onCheckedChange = entry.onChange) },
                        content = { Text(entry.title, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Metadata Columns")
            val metaItems = buildList {
                add(SwitchEntry("Show file sizes", null, settings.showSizeMeta) { v: Boolean -> onUpdate { it.copy(showSizeMeta = v) } })
                add(SwitchEntry("Show modified date", null, settings.showDateMeta) { v: Boolean -> onUpdate { it.copy(showDateMeta = v) } })
                add(SwitchEntry("Show modified time", null, settings.showTimeMeta) { v: Boolean -> onUpdate { it.copy(showTimeMeta = v) } })
                add(SwitchEntry("Show POSIX permissions", null, settings.showPermissionsMeta) { v: Boolean -> onUpdate { it.copy(showPermissionsMeta = v) } })
                if (shizukuStatus.permissionGranted && settings.allowRootTraversal) {
                    add(SwitchEntry("Show full system paths", null, settings.showFullSystemPaths) { v: Boolean -> onUpdate { it.copy(showFullSystemPaths = v) } })
                }
            }
            SegmentedSwitchGroup(items = metaItems)
        }
    }
}

/* -------------------------------------------------------------------------- */
/*                             4. ARCHIVE ENGINE TAB                          */
/* -------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArchiveEngineSettingsSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader(
                title = "Compression & Streaming",
                subtitle = "Powered by multi-threaded Rust core"
            )
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedOptionBlock(
                    index = 0,
                    count = 3,
                    title = "Direct Stream-Open Threshold",
                    badge = "${settings.directStreamThresholdMb} MB"
                ) {
                    Slider(
                        value = settings.directStreamThresholdMb.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(directStreamThresholdMb = v.roundToInt()) } },
                        valueRange = 4f..64f
                    )
                }
                SegmentedOptionBlock(
                    index = 1,
                    count = 3,
                    title = "Default 7z Compression Level",
                    badge = "Level ${settings.default7zLevel}"
                ) {
                    Slider(
                        value = settings.default7zLevel.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(default7zLevel = v.roundToInt()) } },
                        valueRange = 0f..9f,
                        steps = 8
                    )
                }
                SegmentedOptionBlock(
                    index = 2,
                    count = 3,
                    title = "Default ZIP Compression Level",
                    badge = "Level ${settings.defaultZipLevel}"
                ) {
                    Slider(
                        value = settings.defaultZipLevel.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(defaultZipLevel = v.roundToInt()) } },
                        valueRange = 0f..9f,
                        steps = 8
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("7z Options & Performance")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedOptionBlock(index = 0, count = 4, title = "7z Compression Method") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SevenZMethod.entries.forEach { method ->
                            FilterChip(
                                selected = settings.sevenZMethod == method,
                                onClick = { onUpdate { it.copy(sevenZMethod = method) } },
                                label = { Text(method.name) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedListItem(
                    onClick = { onUpdate { it.copy(sevenZSolidMode = !it.sevenZSolidMode) } },
                    shapes = ListItemDefaults.segmentedShapes(1, 4),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    supportingContent = { Text("Group similar files for higher compression ratio") },
                    trailingContent = { Switch(checked = settings.sevenZSolidMode, onCheckedChange = { v -> onUpdate { it.copy(sevenZSolidMode = v) } }) },
                    content = { Text("7z solid mode", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onUpdate { it.copy(forceAllCompressionLevels = !it.forceAllCompressionLevels) } },
                    shapes = ListItemDefaults.segmentedShapes(2, 4),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    supportingContent = { Text("Allow Ultra levels regardless of available RAM") },
                    trailingContent = { Switch(checked = settings.forceAllCompressionLevels, onCheckedChange = { v -> onUpdate { it.copy(forceAllCompressionLevels = v) } }) },
                    content = { Text("Force allow all compression levels", fontWeight = FontWeight.SemiBold) }
                )
                SegmentedListItem(
                    onClick = { onUpdate { it.copy(combineOpsByPipe = !it.combineOpsByPipe) } },
                    shapes = ListItemDefaults.segmentedShapes(3, 4),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    supportingContent = { Text("Stream tar → gz/xz/zst via pipe without temp files") },
                    trailingContent = { Switch(checked = settings.combineOpsByPipe, onCheckedChange = { v -> onUpdate { it.copy(combineOpsByPipe = v) } }) },
                    content = { Text("Combine operations by pipe", fontWeight = FontWeight.SemiBold) }
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Threads, Buffers & Encoding")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedOptionBlock(
                    index = 0,
                    count = 3,
                    title = "Rust Worker Threads",
                    badge = "${settings.workerThreads} threads"
                ) {
                    Slider(
                        value = settings.workerThreads.toFloat(),
                        onValueChange = { v -> onUpdate { it.copy(workerThreads = v.roundToInt().coerceIn(1, 8)) } },
                        valueRange = 1f..8f,
                        steps = 6
                    )
                }
                SegmentedOptionBlock(index = 1, count = 3, title = "Streaming I/O Buffer Size") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(64, 128, 256, 512).forEach { kb ->
                            FilterChip(
                                selected = settings.ioBufferSizeKb == kb,
                                onClick = { onUpdate { it.copy(ioBufferSizeKb = kb) } },
                                label = { Text("$kb KB") },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SegmentedOptionBlock(index = 2, count = 3, title = "Legacy ZIP Filename Encoding") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ZIP_ENCODINGS.forEach { enc ->
                            FilterChip(
                                selected = settings.zipFilenameEncoding == enc,
                                onClick = { onUpdate { it.copy(zipFilenameEncoding = enc) } },
                                label = { Text(enc) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }
        }
    }
}

/* -------------------------------------------------------------------------- */
/*                          5. STRATA & SAFEGUARDS TAB                        */
/* -------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrataSafeguardsSettingsSection(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit
) {
    val primaryRoot = remember { Environment.getExternalStorageDirectory().absolutePath }
    var pickerMode by remember { mutableStateOf<StrataPickerMode?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader(
                title = "Cleaner Behavior",
                subtitle = "Recycle Bin routing is enabled by default for cleanup & duplicates"
            )
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedListItem(
                    onClick = { onUpdate { it.copy(includeProtectedInCleaner = !it.includeProtectedInCleaner) } },
                    shapes = ListItemDefaults.segmentedShapes(0, 2),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    leadingContent = {
                        ExpressiveCategoryBadge(
                            icon = Icons.Rounded.Shield,
                            shape = MaterialShapes.Cookie6Sided.toShape()
                        )
                    },
                    supportingContent = {
                        Text(
                            if (settings.includeProtectedInCleaner) {
                                "Checking protected folders (never auto-selected)"
                            } else {
                                "Skipped completely for safety"
                            }
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = settings.includeProtectedInCleaner,
                            onCheckedChange = { v -> onUpdate { it.copy(includeProtectedInCleaner = v) } }
                        )
                    },
                    content = { Text("Scan protected folders", fontWeight = FontWeight.SemiBold) }
                )

                SegmentedOptionBlock(index = 1, count = 2, title = "Old & Unused Files Threshold") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 60, 90, 180).forEach { days ->
                            FilterChip(
                                selected = settings.staleFileDaysThreshold == days,
                                onClick = { onUpdate { it.copy(staleFileDaysThreshold = days) } },
                                label = { Text("$days days") },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader(
                title = "Protected Paths",
                subtitle = "DCIM, Pictures, Documents, Music & Movies are always protected"
            )
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                val sorted = settings.protectedPaths.sorted()
                val total = sorted.size + 1
                SegmentedListItem(
                    onClick = { pickerMode = StrataPickerMode.PROTECT },
                    shapes = ListItemDefaults.segmentedShapes(0, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    leadingContent = {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    supportingContent = { Text("Browse folders & files visually to protect") },
                    content = { Text("Pick Folder or File", fontWeight = FontWeight.SemiBold) }
                )
                sorted.forEachIndexed { idx, path ->
                    SegmentedListItem(
                        onClick = {},
                        shapes = ListItemDefaults.segmentedShapes(idx + 1, total),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        leadingContent = {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        trailingContent = {
                            IconButton(onClick = { onUpdate { it.copy(protectedPaths = it.protectedPaths - path) } }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove protected path")
                            }
                        },
                        supportingContent = { Text(formatFriendlyPath(path, primaryRoot), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        content = { Text(File(path).name.ifEmpty { formatFriendlyPath(path, primaryRoot) }, fontWeight = FontWeight.Medium, maxLines = 1) }
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader(
                title = "Excluded Scan Paths",
                subtitle = "Skipped completely during Strata analysis, cleanup & duplicates"
            )
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                val sorted = settings.excludedScanPaths.sorted()
                val total = sorted.size + 1
                SegmentedListItem(
                    onClick = { pickerMode = StrataPickerMode.EXCLUDE },
                    shapes = ListItemDefaults.segmentedShapes(0, total),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    leadingContent = {
                        Icon(Icons.Rounded.FolderOff, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    supportingContent = { Text("Browse folders & files visually to exclude") },
                    content = { Text("Pick Folder or File", fontWeight = FontWeight.SemiBold) }
                )
                sorted.forEachIndexed { idx, path ->
                    SegmentedListItem(
                        onClick = {},
                        shapes = ListItemDefaults.segmentedShapes(idx + 1, total),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        leadingContent = {
                            Icon(Icons.Rounded.FolderOff, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        },
                        trailingContent = {
                            IconButton(onClick = { onUpdate { it.copy(excludedScanPaths = it.excludedScanPaths - path) } }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove excluded path")
                            }
                        },
                        supportingContent = { Text(formatFriendlyPath(path, primaryRoot), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        content = { Text(File(path).name.ifEmpty { formatFriendlyPath(path, primaryRoot) }, fontWeight = FontWeight.Medium, maxLines = 1) }
                    )
                }
            }
        }
    }

    pickerMode?.let { mode ->
        StrataVisualPathPickerDialog(
            mode = mode,
            initialPath = primaryRoot,
            primaryRoot = primaryRoot,
            selectedPaths = if (mode == StrataPickerMode.PROTECT) settings.protectedPaths else settings.excludedScanPaths,
            onTogglePath = { path ->
                if (mode == StrataPickerMode.PROTECT) {
                    onUpdate { cur ->
                        val next = if (path in cur.protectedPaths) cur.protectedPaths - path else cur.protectedPaths + path
                        cur.copy(protectedPaths = next)
                    }
                } else {
                    onUpdate { cur ->
                        val next = if (path in cur.excludedScanPaths) cur.excludedScanPaths - path else cur.excludedScanPaths + path
                        cur.copy(excludedScanPaths = next)
                    }
                }
            },
            onDismiss = { pickerMode = null }
        )
    }
}

/* -------------------------------------------------------------------------- */
/*                           6. PRIVILEGED ACCESS TAB                         */
/* -------------------------------------------------------------------------- */

@Composable
private fun PrivilegedSettingsSection(
    settings: AppSettings,
    shizukuStatus: ShizukuStatus,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onRequestShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ShizukuStatusCard(status = shizukuStatus, onRequest = onRequestShizuku, onClick = onRefreshShizuku)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(onClick = onRequestShizuku, shape = CircleShape, modifier = Modifier.weight(1f)) {
                    Text("Authorize Shizuku")
                }
                FilledTonalButton(onClick = onRefreshShizuku, shape = CircleShape, modifier = Modifier.weight(1f)) {
                    Text("Refresh Status")
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Privileged Backends")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SegmentedOptionBlock(index = 0, count = 6, title = "Type of Root Access") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RootAccessType.entries.forEach { rt ->
                            FilterChip(
                                selected = settings.rootAccessType == rt,
                                onClick = { onUpdate { it.copy(rootAccessType = rt) } },
                                label = { Text(rt.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                val privToggles = listOf(
                    SwitchEntry(
                        "Use for Android/data & Android/obb",
                        "Use Shizuku Binder FD bridge for scoped folders",
                        settings.shizukuBridgeEnabled
                    ) { v -> onUpdate { it.copy(shizukuBridgeEnabled = v) } },
                    SwitchEntry(
                        "Privileged file operations",
                        "Allow create, rename, copy, move & delete via Shizuku/Root",
                        settings.privilegedFileOps
                    ) { v -> onUpdate { it.copy(privilegedFileOps = v) } },
                    SwitchEntry(
                        "Fix SELinux context",
                        "Run restorecon after writes to protected/system partitions",
                        settings.fixSelinuxContext
                    ) { v -> onUpdate { it.copy(fixSelinuxContext = v) } },
                    SwitchEntry(
                        "Allow root directory traversal",
                        "Navigate above /storage/emulated/0 via Shizuku",
                        settings.allowRootTraversal
                    ) { v -> onUpdate { it.copy(allowRootTraversal = v) } },
                    SwitchEntry(
                        "Root (su) fallback",
                        "Use su shell when POSIX & Shizuku cannot read",
                        settings.rootFallbackEnabled
                    ) { v -> onUpdate { it.copy(rootFallbackEnabled = v) } }
                )
                privToggles.forEachIndexed { idx, entry ->
                    SegmentedListItem(
                        onClick = { entry.onChange(!entry.checked) },
                        shapes = ListItemDefaults.segmentedShapes(idx + 1, 6),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        supportingContent = entry.subtitle?.let { { Text(it) } },
                        trailingContent = { Switch(checked = entry.checked, onCheckedChange = entry.onChange) },
                        content = { Text(entry.title, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        }
    }
}
