package com.arca.expressive.ui.viewers

import androidx.compose.runtime.Composable
import com.arca.expressive.strata.StrataDeletePlan
import com.arca.expressive.strata.StrataDuplicateGroup
import com.arca.expressive.strata.StrataFolderAnalysis
import com.arca.expressive.strata.StrataReclaimResult
import com.arca.expressive.ui.strata.StrataScreen

@Deprecated("Use StrataScreen directly", ReplaceWith("StrataScreen"))
@Composable
fun StorageAnalyzerScreen(
    primaryRoot: String,
    exploreStack: List<String>,
    analysis: StrataFolderAnalysis?,
    reclaimResult: StrataReclaimResult?,
    duplicates: List<StrataDuplicateGroup>,
    isExploring: Boolean,
    isScanningReclaim: Boolean,
    isScanningDuplicates: Boolean,
    protectedPaths: Set<String>,
    excludedScanPaths: Set<String>,
    staleDaysThreshold: Int,
    onExploreDrillDown: (String) -> Unit,
    onExplorePopTo: (Int) -> Unit,
    onExplorePop: () -> Unit,
    onRefreshExplore: (String) -> Unit,
    onScanReclaim: (String) -> Unit,
    onScanDuplicates: (String) -> Unit,
    onChangeStaleDays: (Int, String) -> Unit,
    onExecuteDeletePlan: (StrataDeletePlan, String) -> Unit,
    onToggleProtectPath: (String) -> Unit,
    onToggleExcludePath: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onBack: () -> Unit
) {
    StrataScreen(
        primaryRoot = primaryRoot,
        exploreStack = exploreStack,
        analysis = analysis,
        reclaimResult = reclaimResult,
        duplicates = duplicates,
        isExploring = isExploring,
        isScanningReclaim = isScanningReclaim,
        isScanningDuplicates = isScanningDuplicates,
        protectedPaths = protectedPaths,
        excludedScanPaths = excludedScanPaths,
        staleDaysThreshold = staleDaysThreshold,
        onExploreDrillDown = onExploreDrillDown,
        onExplorePopTo = onExplorePopTo,
        onExplorePop = onExplorePop,
        onRefreshExplore = onRefreshExplore,
        onScanReclaim = onScanReclaim,
        onScanDuplicates = onScanDuplicates,
        onChangeStaleDays = onChangeStaleDays,
        onExecuteDeletePlan = onExecuteDeletePlan,
        onToggleProtectPath = onToggleProtectPath,
        onToggleExcludePath = onToggleExcludePath,
        onOpenInBrowser = onOpenInBrowser,
        onBack = onBack
    )
}
