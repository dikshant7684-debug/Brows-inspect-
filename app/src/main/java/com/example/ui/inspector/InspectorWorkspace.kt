package com.example.ui.inspector

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.browser.engine.BrowserTab
import com.example.inspector.engine.ConsoleLogLevel
import com.example.inspector.engine.InspectorTab
import com.example.inspector.engine.ResponsivePreset
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DevCoral
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphitePanel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.PrismPurple
import com.example.ui.theme.PrismPurpleBright
import com.example.ui.theme.PrismPurpleContainer
import com.example.ui.theme.SubtleDivider
import com.example.viewmodel.InspectorHeightMode

@Composable
fun InspectorWorkspace(
    activeTab: BrowserTab,
    selectedTab: InspectorTab,
    heightMode: InspectorHeightMode,
    domSearchQuery: String,
    onSelectInspectorTab: (InspectorTab) -> Unit,
    onCycleHeightMode: () -> Unit,
    onCloseInspector: () -> Unit,
    onDomSearchChanged: (String) -> Unit,
    onRefreshDom: () -> Unit,
    onTogglePicker: () -> Unit,
    onToggleDomExpand: (String) -> Unit,
    onSelectDomNode: (String) -> Unit,
    onUpdateElementAttribute: (String, String, String, Boolean) -> Unit,
    onUpdateElementText: (String, String) -> Unit,
    onRefreshStyles: () -> Unit,
    onApplyCssEdit: (String, String, String) -> Unit,
    onRevertCssEdit: (String, String?) -> Unit,
    onExecuteJs: (String) -> Unit,
    onClearConsole: () -> Unit,
    onClearNetwork: () -> Unit,
    onRefreshPerf: () -> Unit,
    onSelectResponsivePreset: (ResponsivePreset) -> Unit,
    onApplyResponsiveCustom: (Int, Int) -> Unit,
    onToggleResponsiveOrientation: () -> Unit,
    onUpdateResponsiveZoom: (Int) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val inspection = activeTab.inspection
    val errorCount = inspection.consoleLogs.count { it.level == ConsoleLogLevel.ERROR }

    Surface(
        color = ObsidianBase,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, HairlineBorder)
            .testTag("inspector_workspace")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top DevTools Header + Compact Panel Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CharcoalSurface)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InspectorTab.entries.forEach { tab ->
                        val isSelected = selectedTab == tab
                        val badge = when (tab) {
                            InspectorTab.CONSOLE -> errorCount
                            InspectorTab.NETWORK -> inspection.networkRequests.size
                            else -> 0
                        }
                        InspectorTabPill(
                            tab = tab,
                            selected = isSelected,
                            badgeCount = badge,
                            hasErrorBadge = tab == InspectorTab.CONSOLE && errorCount > 0,
                            onClick = { onSelectInspectorTab(tab) }
                        )
                    }
                }

                // Height mode toggle
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(GraphitePanel)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
                        .clickable(onClick = onCycleHeightMode)
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Default.Height, contentDescription = "Resize inspector", tint = InkSecondary, modifier = Modifier.size(14.dp))
                    Text(heightMode.label, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                }

                IconButton(
                    onClick = onCloseInspector,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("close_inspector_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close inspector", tint = InkSecondary, modifier = Modifier.size(17.dp))
                }
            }

            HorizontalDivider(color = SubtleDivider)

            // Active Inspector Panel Content
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Crossfade(targetState = selectedTab, label = "inspector_panel_switch") { tab ->
                    when (tab) {
                        InspectorTab.ELEMENTS -> ElementsPanel(
                            inspection = inspection,
                            domSearchQuery = domSearchQuery,
                            isHomePage = activeTab.isHomePage,
                            onSearchChanged = onDomSearchChanged,
                            onRefreshDom = onRefreshDom,
                            onTogglePicker = onTogglePicker,
                            onToggleExpand = onToggleDomExpand,
                            onSelectNode = onSelectDomNode,
                            onUpdateAttribute = onUpdateElementAttribute,
                            onUpdateText = onUpdateElementText,
                            onOpenStyles = { onSelectInspectorTab(InspectorTab.STYLES) },
                            onNotify = onNotify
                        )
                        InspectorTab.STYLES -> StylesPanel(
                            inspection = inspection,
                            isHomePage = activeTab.isHomePage,
                            onRefreshStyles = onRefreshStyles,
                            onApplyCssEdit = onApplyCssEdit,
                            onRevertCssEdit = onRevertCssEdit
                        )
                        InspectorTab.CONSOLE -> ConsolePanel(
                            inspection = inspection,
                            isHomePage = activeTab.isHomePage,
                            onExecuteJs = onExecuteJs,
                            onClearConsole = onClearConsole,
                            onNotify = onNotify
                        )
                        InspectorTab.NETWORK -> NetworkPanel(
                            inspection = inspection,
                            isHomePage = activeTab.isHomePage,
                            onClearNetwork = onClearNetwork,
                            onNotify = onNotify
                        )
                        InspectorTab.PERFORMANCE -> PerformancePanel(
                            inspection = inspection,
                            isHomePage = activeTab.isHomePage,
                            onRefreshPerf = onRefreshPerf
                        )
                        InspectorTab.RESPONSIVE -> ResponsivePanel(
                            inspection = inspection,
                            isHomePage = activeTab.isHomePage,
                            onSelectPreset = onSelectResponsivePreset,
                            onApplyCustomDimensions = onApplyResponsiveCustom,
                            onToggleOrientation = onToggleResponsiveOrientation,
                            onUpdateZoom = onUpdateResponsiveZoom
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorTabPill(
    tab: InspectorTab,
    selected: Boolean,
    badgeCount: Int,
    hasErrorBadge: Boolean,
    onClick: () -> Unit
) {
    val icon: ImageVector = when (tab) {
        InspectorTab.ELEMENTS -> Icons.Default.Code
        InspectorTab.STYLES -> Icons.Default.Palette
        InspectorTab.CONSOLE -> Icons.Default.Terminal
        InspectorTab.NETWORK -> Icons.Default.Wifi
        InspectorTab.PERFORMANCE -> Icons.Default.Speed
        InspectorTab.RESPONSIVE -> Icons.Default.PhonelinkSetup
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) PrismPurpleContainer else GraphitePanel)
            .border(
                1.dp,
                if (selected) PrismPurple else HairlineBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .testTag("inspector_tab_${tab.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tab.label,
            tint = if (selected) PrismPurpleBright else InkSecondary,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) PrismPurpleBright else InkPrimary
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (hasErrorBadge) DevCoral else GraphiteElevated)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.5.sp,
                    color = if (hasErrorBadge) ObsidianBase else InkSecondary
                )
            }
        }
    }
}
