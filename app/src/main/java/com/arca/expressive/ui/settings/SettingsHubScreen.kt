package com.arca.expressive.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arca.expressive.data.AppSettings
import com.arca.expressive.data.ArchiveTapBehavior
import com.arca.expressive.data.BackBehavior
import com.arca.expressive.data.ContrastLevel
import com.arca.expressive.data.FolderStyle
import com.arca.expressive.data.ListDensity
import com.arca.expressive.data.OverwritePolicy
import com.arca.expressive.data.SortField
import com.arca.expressive.storage.ShizukuStatus
import com.arca.expressive.ui.components.ArcaDynamicLogo
import com.arca.expressive.ui.theme.PresetSeeds
import com.arca.expressive.ui.viewmodel.SettingsViewModel
import kotlin.math.roundToInt

private enum class SettingsCategory(val title: String, val subtitle: String) {
    HUB("Settings", "Customize Arca"),
    GENERAL("General", "Startup folder, tap actions, conflict policy"),
    APPEARANCE("Appearance", "Material 3 Expressive colors, contrast, navigation pill"),
    FILE_LIST("File List", "Sorting, hidden files, metadata columns, system paths"),
    ARCHIVE_ENGINE("Archive Engine & Performance", "Rust threads, I/O buffers, ZIP encodings"),
    PRIVILEGED("Privileged Access", "Shizuku Android/data bridge, root traversal & Root")
}

private val ZIP_ENCODINGS = listOf("UTF-8", "IBM866", "windows-1251", "Shift_JIS", "GBK", "Big5", "EUC-KR", "windows-1252")

@Composable
fun SettingsHubScreen(
    viewModel: SettingsViewModel,
    onBackToBrowser: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    var category by remember { mutableStateOf(SettingsCategory.HUB) }

    BackHandler {
        if (category == SettingsCategory.HUB) onBackToBrowser()
        else category = SettingsCategory.HUB
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(category.title)
                        Text(
                            text = category.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (category == SettingsCategory.HUB) onBackToBrowser()
                        else category = SettingsCategory.HUB
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (category) {
                SettingsCategory.HUB -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                ArcaDynamicLogo(size = 56.dp)
                                Column {
                                    Text(
                                        text = "Arca",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Expressive Archiver & Storage Engine",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        val cats = listOf(
                            Triple(SettingsCategory.GENERAL, Icons.Rounded.Tune, "Home folder, single-tap behavior, conflicts"),
                            Triple(SettingsCategory.APPEARANCE, Icons.Rounded.Palette, "Dynamic color, seed color, contrast, density"),
                            Triple(SettingsCategory.FILE_LIST, Icons.Rounded.ViewList, "Default sort, folders-first, metadata"),
                            Triple(SettingsCategory.ARCHIVE_ENGINE, Icons.Rounded.Speed, "7z/ZIP levels, non-UTF8 encoding, threads, buffers"),
                            Triple(SettingsCategory.PRIVILEGED, Icons.Rounded.Security, "Shizuku IPC bridge & optional Root su")
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                            cats.forEachIndexed { idx, (cat, icon, desc) ->
                                SegmentedListItem(
                                    onClick = { category = cat },
                                    shapes = ListItemDefaults.segmentedShapes(idx, cats.size),
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
                                    supportingContent = { Text(desc) },
                                    content = { Text(cat.title, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                    }
                }
                SettingsCategory.GENERAL -> item { GeneralSettingsSection(settings) { viewModel.updateSettings(it) } }
                SettingsCategory.APPEARANCE -> item { AppearanceSettingsSection(settings) { viewModel.updateSettings(it) } }
                SettingsCategory.FILE_LIST -> item { FileListSettingsSection(settings, shizukuStatus) { viewModel.updateSettings(it) } }
                SettingsCategory.ARCHIVE_ENGINE -> item { ArchiveEngineSettingsSection(settings) { viewModel.updateSettings(it) } }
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

@Composable
private fun ShizukuStatusCard(
    status: ShizukuStatus,
    onRequest: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (status.isReady) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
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
                Icon(Icons.Rounded.Security, contentDescription = null)
                Column {
                    Text(
                        text = when {
                            status.isReady -> "Shizuku IPC Active (UID ${status.uid})"
                            status.binderAlive -> "Shizuku Running • Permission Needed"
                            else -> "Shizuku Daemon Not Running"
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
                Button(onClick = onRequest) { Text("Grant") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneralSettingsSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OutlinedTextField(
            value = settings.homeFolder,
            onValueChange = { v -> onUpdate { it.copy(homeFolder = v) } },
            label = { Text("Home Folder") },
            leadingIcon = { Icon(Icons.Rounded.Folder, null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Single-Tap Archive Behavior", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ArchiveTapBehavior.entries.forEach { b ->
                FilterChip(
                    selected = settings.archiveTapBehavior == b,
                    onClick = { onUpdate { it.copy(archiveTapBehavior = b) } },
                    label = { Text(b.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) }
                )
            }
        }

        Text("Overwrite Conflict Policy", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OverwritePolicy.entries.forEach { p ->
                FilterChip(
                    selected = settings.overwritePolicy == p,
                    onClick = { onUpdate { it.copy(overwritePolicy = p) } },
                    label = { Text(p.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) }
                )
            }
        }

        Text("Back Navigation Behavior", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackBehavior.entries.forEach { b ->
                FilterChip(
                    selected = settings.backBehavior == b,
                    onClick = { onUpdate { it.copy(backBehavior = b) } },
                    label = { Text(b.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) }
                )
            }
        }

        SwitchRow("Confirm before aborting jobs", settings.confirmAbort) { v ->
            onUpdate { it.copy(confirmAbort = v) }
        }
        SwitchRow("Delete source after compression (default)", settings.deleteAfterCompressionDefault) { v ->
            onUpdate { it.copy(deleteAfterCompressionDefault = v) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSettingsSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SwitchRow("Dynamic Wallpaper Color (Material You)", settings.dynamicColor) { v ->
            onUpdate { it.copy(dynamicColor = v) }
        }

        if (!settings.dynamicColor) {
            Text("Custom Seed Color", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PresetSeeds.forEach { (name, argb) ->
                    val selected = settings.seedColorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(argb.toInt()))
                            .clickable { onUpdate { it.copy(seedColorArgb = argb) } },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = name, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        Text("Theme Mode", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System" to 0, "Light" to 1, "Dark" to 2).forEach { (label, mode) ->
                FilterChip(
                    selected = settings.darkModeOverride == mode,
                    onClick = { onUpdate { it.copy(darkModeOverride = mode) } },
                    label = { Text(label) }
                )
            }
        }

        Text("Contrast Level", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContrastLevel.entries.forEach { lvl ->
                FilterChip(
                    selected = settings.contrastLevel == lvl,
                    onClick = { onUpdate { it.copy(contrastLevel = lvl) } },
                    label = { Text(lvl.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                )
            }
        }

        Text("Folder Icon Style", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FolderStyle.entries.forEach { st ->
                FilterChip(
                    selected = settings.folderStyle == st,
                    onClick = { onUpdate { it.copy(folderStyle = st) } },
                    label = { Text(st.name.replace('_', ' ').lowercase().replaceFirstChar { c -> c.uppercase() }) }
                )
            }
        }

        Text("Folder Tint", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PresetSeeds.forEach { (name, argb) ->
                val selected = settings.folderTintArgb == argb
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(argb.toInt()))
                        .clickable { onUpdate { it.copy(folderTintArgb = argb) } },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) Icon(Icons.Rounded.Check, name, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }

        Text("List Density", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ListDensity.entries.forEach { d ->
                FilterChip(
                    selected = settings.listDensity == d,
                    onClick = { onUpdate { it.copy(listDensity = d) } },
                    label = { Text(d.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                )
            }
        }

        SwitchRow("Match Material You theme colors for folders", settings.matchThemeFolderColor) { v ->
            onUpdate { it.copy(matchThemeFolderColor = v) }
        }
        SwitchRow("Show image & video thumbnails", settings.showThumbnails) { v ->
            onUpdate { it.copy(showThumbnails = v) }
        }
        SwitchRow("Extract inline APK app icons", settings.showApkIcons) { v ->
            onUpdate { it.copy(showApkIcons = v) }
        }
        SwitchRow("Bottom floating navigation pill", settings.bottomNavigationPill) { v ->
            onUpdate { it.copy(bottomNavigationPill = v) }
        }
        SwitchRow("Two-tab layout", settings.twoTabLayout) { v ->
            onUpdate { it.copy(twoTabLayout = v) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FileListSettingsSection(
    settings: AppSettings,
    shizukuStatus: ShizukuStatus,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Default Sort Field", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SortField.entries.forEach { sf ->
                FilterChip(
                    selected = settings.defaultSortField == sf,
                    onClick = { onUpdate { it.copy(defaultSortField = sf) } },
                    label = { Text(sf.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                )
            }
        }
        SwitchRow("Sort ascending by default", settings.sortAscending) { v -> onUpdate { it.copy(sortAscending = v) } }
        SwitchRow("Show folders before files", settings.foldersFirst) { v -> onUpdate { it.copy(foldersFirst = v) } }
        SwitchRow("Show '..' parent directory row", settings.showParentRow) { v -> onUpdate { it.copy(showParentRow = v) } }
        SwitchRow("Show hidden '.' files", settings.showHiddenFiles) { v -> onUpdate { it.copy(showHiddenFiles = v) } }
        SwitchRow("Show file sizes", settings.showSizeMeta) { v -> onUpdate { it.copy(showSizeMeta = v) } }
        SwitchRow("Show modified date", settings.showDateMeta) { v -> onUpdate { it.copy(showDateMeta = v) } }
        SwitchRow("Show modified time", settings.showTimeMeta) { v -> onUpdate { it.copy(showTimeMeta = v) } }
        SwitchRow("Show POSIX permissions", settings.showPermissionsMeta) { v -> onUpdate { it.copy(showPermissionsMeta = v) } }

        if (shizukuStatus.permissionGranted && settings.allowRootTraversal) {
            SwitchRow("Show full system paths", settings.showFullSystemPaths) { v -> onUpdate { it.copy(showFullSystemPaths = v) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArchiveEngineSettingsSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Direct Stream-Open Threshold: ${settings.directStreamThresholdMb} MB", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = settings.directStreamThresholdMb.toFloat(),
            onValueChange = { v -> onUpdate { it.copy(directStreamThresholdMb = v.roundToInt()) } },
            valueRange = 4f..64f
        )

        Text("Default 7z Level: ${settings.default7zLevel}", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = settings.default7zLevel.toFloat(),
            onValueChange = { v -> onUpdate { it.copy(default7zLevel = v.roundToInt()) } },
            valueRange = 0f..9f,
            steps = 8
        )

        Text("Default ZIP Level: ${settings.defaultZipLevel}", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = settings.defaultZipLevel.toFloat(),
            onValueChange = { v -> onUpdate { it.copy(defaultZipLevel = v.roundToInt()) } },
            valueRange = 0f..9f,
            steps = 8
        )

        Text("Rust Worker Threads: ${settings.workerThreads}", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = settings.workerThreads.toFloat(),
            onValueChange = { v -> onUpdate { it.copy(workerThreads = v.roundToInt().coerceIn(1, 8)) } },
            valueRange = 1f..8f,
            steps = 6
        )

        Text("Streaming I/O Buffer Size", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(64, 128, 256, 512).forEach { kb ->
                FilterChip(
                    selected = settings.ioBufferSizeKb == kb,
                    onClick = { onUpdate { it.copy(ioBufferSizeKb = kb) } },
                    label = { Text("$kb KB") }
                )
            }
        }

        Text("Legacy Non-Unicode ZIP Filename Encoding", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZIP_ENCODINGS.forEach { enc ->
                FilterChip(
                    selected = settings.zipFilenameEncoding == enc,
                    onClick = { onUpdate { it.copy(zipFilenameEncoding = enc) } },
                    label = { Text(enc) }
                )
            }
        }
    }
}

@Composable
private fun PrivilegedSettingsSection(
    settings: AppSettings,
    shizukuStatus: ShizukuStatus,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onRequestShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ShizukuStatusCard(status = shizukuStatus, onRequest = onRequestShizuku, onClick = onRefreshShizuku)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onRequestShizuku) { Text("Authorize Shizuku") }
            Button(onClick = onRefreshShizuku) { Text("Refresh Status") }
        }

        SwitchRow("Enable Android/data & Android/obb Shizuku Bridge", settings.shizukuBridgeEnabled) { v ->
            onUpdate { it.copy(shizukuBridgeEnabled = v) }
        }
        SwitchRow("Allow navigating above storage root (Shizuku)", settings.allowRootTraversal) { v ->
            onUpdate { it.copy(allowRootTraversal = v) }
        }
        SwitchRow("Enable optional Root (su) fallback", settings.rootFallbackEnabled) { v ->
            onUpdate { it.copy(rootFallbackEnabled = v) }
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
