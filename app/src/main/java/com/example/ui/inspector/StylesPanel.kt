package com.example.ui.inspector

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.inspector.engine.BoxModelData
import com.example.inspector.engine.CssPropertyEntry
import com.example.inspector.engine.TabInspectionContext
import com.example.ui.theme.BoxBorderBg
import com.example.ui.theme.BoxBorderStroke
import com.example.ui.theme.BoxContentBg
import com.example.ui.theme.BoxContentBorder
import com.example.ui.theme.BoxMarginBg
import com.example.ui.theme.BoxMarginBorder
import com.example.ui.theme.BoxPaddingBg
import com.example.ui.theme.BoxPaddingBorder
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DevAmber
import com.example.ui.theme.DevAmberContainer
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphitePanel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.PrismPurple
import com.example.ui.theme.PrismPurpleBright
import com.example.ui.theme.PrismPurpleContainer
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.SyntaxAttrName
import com.example.ui.theme.SyntaxAttrValue
import com.example.ui.theme.SyntaxSelector

@Composable
fun StylesPanel(
    inspection: TabInspectionContext,
    isHomePage: Boolean,
    onRefreshStyles: () -> Unit,
    onApplyCssEdit: (nodeId: String, property: String, value: String) -> Unit,
    onRevertCssEdit: (nodeId: String, property: String?) -> Unit
) {
    if (isHomePage) {
        InspectorEmptyState(
            title = "No webpage loaded",
            subtitle = "Load a website and select an element to inspect or edit live CSS rules."
        )
        return
    }

    val css = inspection.cssInspection
    if (css == null) {
        InspectorEmptyState(
            title = "Select a DOM element",
            subtitle = "Use Pick or select a node in Elements to view computed styles, box model, and matched rules."
        )
        return
    }

    var computedFilter by remember { mutableStateOf("") }
    var editingCss by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showAddCssDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Local Edit Notice + Selector Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CharcoalSurface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = css.selector,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrismPurpleBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.inspector_local_edits_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SmallActionChip(icon = Icons.Default.Add, label = "CSS", onClick = { showAddCssDialog = true })
            if (css.localOverrides.isNotEmpty()) {
                SmallActionChip(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    label = "Reset (${css.localOverrides.size})",
                    onClick = { onRevertCssEdit(css.nodeId, null) }
                )
            }
            IconButton(onClick = onRefreshStyles, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh styles", tint = InkSecondary, modifier = Modifier.size(16.dp))
            }
        }

        HorizontalDivider(color = SubtleDivider)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            // 1. Box Model Visualizer
            item {
                Text("BOX MODEL (${css.boxModel.boxSizing})", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                Spacer(Modifier.height(6.dp))
                BoxModelDiagram(css.boxModel)
            }

            // 2. Inline Styles & Local Overrides
            item {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ELEMENT.STYLE (INLINE / LOCAL EDITS)",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (css.inlineStyles.isEmpty()) {
                    Text(
                        text = "No inline styles. Tap + CSS above to test a temporary rule.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                } else {
                    CssPropertyCard(
                        properties = css.inlineStyles,
                        onEdit = { prop, valStr -> editingCss = prop to valStr },
                        onRevert = { prop -> onRevertCssEdit(css.nodeId, prop) }
                    )
                }
            }

            // 3. Matched Stylesheet Rules
            item {
                Text("MATCHED CSS RULES (${css.matchedRules.size})", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                if (css.corsRestrictedSheetsCount > 0) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(DevAmberContainer)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = DevAmber, modifier = Modifier.size(15.dp))
                        Text(
                            text = "${css.corsRestrictedSheetsCount} cross-origin stylesheet(s) hide cssRules under browser CORS policy; computed styles below still reflect all applied CSS.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (css.matchedRules.isEmpty()) {
                    Text("No readable matched stylesheet rules.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        css.matchedRules.forEach { rule ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(GraphitePanel)
                                    .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = rule.selector,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        color = SyntaxSelector,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(rule.source, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkMuted)
                                }
                                rule.properties.forEach { prop ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { editingCss = prop.name to prop.value }
                                            .padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("${prop.name}:", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = SyntaxAttrName)
                                        Text(
                                            text = prop.value + if (prop.isImportant) " !important" else "",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 11.sp,
                                            color = SyntaxAttrValue,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Computed Styles (Searchable)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("COMPUTED STYLES", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(30.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(GraphitePanel)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, tint = InkMuted, modifier = Modifier.size(13.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (computedFilter.isEmpty()) Text("Filter property", style = MonoSmallStyle, color = InkMuted)
                            BasicTextField(
                                value = computedFilter,
                                onValueChange = { computedFilter = it },
                                singleLine = true,
                                textStyle = MonoSmallStyle.copy(color = InkPrimary),
                                cursorBrush = SolidColor(PrismPurple),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                val filteredComputed = css.computedStyles.entries.filter {
                    computedFilter.isBlank() ||
                        it.key.contains(computedFilter, ignoreCase = true) ||
                        it.value.contains(computedFilter, ignoreCase = true)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(GraphitePanel)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                ) {
                    filteredComputed.forEachIndexed { idx, (k, v) ->
                        if (idx > 0) HorizontalDivider(color = SubtleDivider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingCss = k to v }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(k, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = SyntaxAttrName, modifier = Modifier.weight(0.45f))
                            Text(v, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = InkPrimary, modifier = Modifier.weight(0.55f))
                        }
                    }
                }
            }

            // 5. Inherited Styles
            if (css.inheritedStyles.isNotEmpty()) {
                item {
                    Text("INHERITED FROM PARENT", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GraphitePanel)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                    ) {
                        css.inheritedStyles.entries.forEachIndexed { idx, (k, v) ->
                            if (idx > 0) HorizontalDivider(color = SubtleDivider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(k, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = InkSecondary, modifier = Modifier.weight(0.45f))
                                Text(v, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = InkPrimary, modifier = Modifier.weight(0.55f))
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    editingCss?.let { (propName, propValue) ->
        var newVal by remember(propName) { mutableStateOf(propValue) }
        AlertDialog(
            onDismissRequest = { editingCss = null },
            containerColor = GraphitePanel,
            title = { Text("Override $propName", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Temporary local inline override on this tab.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    OutlinedTextField(
                        value = newVal,
                        onValueChange = { newVal = it },
                        label = { Text("CSS value") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onApplyCssEdit(css.nodeId, propName, newVal)
                        editingCss = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrismPurple)
                ) { Text("Apply", color = ObsidianBase) }
            },
            dismissButton = {
                TextButton(onClick = { editingCss = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddCssDialog) {
        var propName by remember { mutableStateOf("") }
        var propValue by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCssDialog = false },
            containerColor = GraphitePanel,
            title = { Text("Add Inline CSS Property", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = propName,
                        onValueChange = { propName = it },
                        label = { Text("Property (e.g. background-color)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = propValue,
                        onValueChange = { propValue = it },
                        label = { Text("Value (e.g. #1a1a2e)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (propName.isNotBlank()) {
                            onApplyCssEdit(css.nodeId, propName.trim(), propValue.trim())
                        }
                        showAddCssDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrismPurple)
                ) { Text("Apply", color = ObsidianBase) }
            },
            dismissButton = {
                TextButton(onClick = { showAddCssDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CssPropertyCard(
    properties: List<CssPropertyEntry>,
    onEdit: (String, String) -> Unit,
    onRevert: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(GraphitePanel)
            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
    ) {
        properties.forEachIndexed { idx, prop ->
            if (idx > 0) HorizontalDivider(color = SubtleDivider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (prop.isLocalOverride) PrismPurpleContainer.copy(alpha = 0.35f) else GraphitePanel)
                    .clickable { onEdit(prop.name, prop.value) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("${prop.name}:", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = SyntaxAttrName)
                Text(
                    text = prop.value + if (prop.isImportant) " !important" else "",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = SyntaxAttrValue,
                    modifier = Modifier.weight(1f)
                )
                if (prop.isLocalOverride) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Revert property",
                        tint = PrismPurpleBright,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onRevert(prop.name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxModelDiagram(box: BoxModelData) {
    fun shortPx(v: String): String = v.removeSuffix("px").trim().ifBlank { "0" }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(BoxMarginBg)
            .border(1.dp, BoxMarginBorder, RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            BoxMetricRow("margin", shortPx(box.marginTop))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(shortPx(box.marginLeft), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary, modifier = Modifier.padding(horizontal = 6.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(BoxBorderBg)
                        .border(1.dp, BoxBorderStroke, RoundedCornerShape(6.dp))
                        .padding(6.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        BoxMetricRow("border", shortPx(box.borderTop))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(shortPx(box.borderLeft), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary, modifier = Modifier.padding(horizontal = 4.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(BoxPaddingBg)
                                    .border(1.dp, BoxPaddingBorder, RoundedCornerShape(5.dp))
                                    .padding(6.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                    BoxMetricRow("padding", shortPx(box.paddingTop))
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        Text(shortPx(box.paddingLeft), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary, modifier = Modifier.padding(horizontal = 4.dp))
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(BoxContentBg)
                                                .border(1.dp, BoxContentBorder, RoundedCornerShape(4.dp))
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${box.contentWidth.toInt()} × ${box.contentHeight.toInt()}",
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = InkPrimary
                                            )
                                        }
                                        Text(shortPx(box.paddingRight), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary, modifier = Modifier.padding(horizontal = 4.dp))
                                    }
                                    Text(shortPx(box.paddingBottom), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary)
                                }
                            }
                            Text(shortPx(box.borderRight), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                        Text(shortPx(box.borderBottom), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary)
                    }
                }
                Text(shortPx(box.marginRight), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary, modifier = Modifier.padding(horizontal = 6.dp))
            }
            Text(shortPx(box.marginBottom), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary)
        }
    }
}

@Composable
private fun BoxMetricRow(label: String, topValue: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontFamily = JetBrainsMonoFamily, fontSize = 9.sp, color = InkSecondary)
        Text(topValue, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkPrimary)
        Spacer(Modifier.size(28.dp))
    }
}
