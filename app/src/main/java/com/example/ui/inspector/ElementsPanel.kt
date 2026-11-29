package com.example.ui.inspector

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MyLocation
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.inspector.engine.DomNodeItem
import com.example.inspector.engine.SelectedElementDetail
import com.example.inspector.engine.TabInspectionContext
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DevCoral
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
import com.example.ui.theme.SyntaxTag
import com.example.ui.theme.SyntaxText

@Composable
fun ElementsPanel(
    inspection: TabInspectionContext,
    domSearchQuery: String,
    isHomePage: Boolean,
    onSearchChanged: (String) -> Unit,
    onRefreshDom: () -> Unit,
    onTogglePicker: () -> Unit,
    onToggleExpand: (String) -> Unit,
    onSelectNode: (String) -> Unit,
    onUpdateAttribute: (nodeId: String, name: String, value: String, remove: Boolean) -> Unit,
    onUpdateText: (nodeId: String, text: String) -> Unit,
    onOpenStyles: () -> Unit,
    onNotify: (String) -> Unit
) {
    if (isHomePage) {
        InspectorEmptyState(
            title = "No webpage loaded",
            subtitle = "Navigate to any live website to inspect its DOM tree, attributes, and layout."
        )
        return
    }

    val clipboard = LocalClipboardManager.current
    var editingAttr by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var addingAttrForNode by remember { mutableStateOf<String?>(null) }
    var editingTextForNode by remember { mutableStateOf<Pair<String, String>?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Toolbar: Picker + Search + Refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CharcoalSurface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (inspection.isElementPickerActive) PrismPurpleContainer else GraphitePanel)
                    .border(
                        1.dp,
                        if (inspection.isElementPickerActive) PrismPurple else HairlineBorder,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onTogglePicker)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("element_picker_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Pick element",
                    tint = if (inspection.isElementPickerActive) PrismPurpleBright else InkSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (inspection.isElementPickerActive) "Picking" else "Pick",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (inspection.isElementPickerActive) PrismPurpleBright else InkPrimary
                )
            }

            // DOM Search
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(GraphitePanel)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = InkMuted, modifier = Modifier.size(14.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (domSearchQuery.isEmpty()) {
                        Text("Filter tag, #id, .class", style = MonoSmallStyle, color = InkMuted)
                    }
                    BasicTextField(
                        value = domSearchQuery,
                        onValueChange = onSearchChanged,
                        singleLine = true,
                        textStyle = MonoSmallStyle.copy(color = InkPrimary),
                        cursorBrush = SolidColor(PrismPurple),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (domSearchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear filter",
                        tint = InkMuted,
                        modifier = Modifier
                            .size(15.dp)
                            .clickable { onSearchChanged("") }
                    )
                }
            }

            IconButton(onClick = onRefreshDom, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh DOM", tint = InkSecondary, modifier = Modifier.size(17.dp))
            }
        }

        HorizontalDivider(color = SubtleDivider)

        // Breadcrumb Trail
        val selected = inspection.selectedElement
        if (selected != null && selected.breadcrumb.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GraphitePanel)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                selected.breadcrumb.forEachIndexed { idx, crumb ->
                    if (idx > 0) {
                        Text("›", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = InkMuted)
                    }
                    val isCurrent = crumb.nodeId == selected.nodeId
                    Text(
                        text = crumb.label,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = if (isCurrent) PrismPurpleBright else InkSecondary,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onSelectNode(crumb.nodeId) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
            HorizontalDivider(color = SubtleDivider)
        }

        // Virtualized DOM Tree + Selected Node Inspector
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dom_tree_list")
        ) {
            if (inspection.domNodes.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (domSearchQuery.isNotEmpty()) "No matching DOM nodes." else "Loading live DOM tree...",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }
                }
            } else {
                items(inspection.domNodes, key = { it.nodeId }) { node ->
                    DomNodeRow(
                        node = node,
                        isSelected = selected?.nodeId == node.nodeId,
                        onToggleExpand = { onToggleExpand(node.nodeId) },
                        onSelect = { onSelectNode(node.nodeId) }
                    )
                }
            }

            if (selected != null) {
                item(key = "selected_detail_${selected.nodeId}") {
                    HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
                    SelectedNodeDetailCard(
                        detail = selected,
                        onCopyHtml = {
                            clipboard.setText(AnnotatedString(selected.outerHtml))
                            onNotify("Element HTML copied")
                        },
                        onCopySelector = {
                            clipboard.setText(AnnotatedString(selected.cssSelector))
                            onNotify("CSS selector copied")
                        },
                        onEditAttr = { name, value ->
                            editingAttr = Triple(selected.nodeId, name, value)
                        },
                        onRemoveAttr = { name ->
                            onUpdateAttribute(selected.nodeId, name, "", true)
                        },
                        onAddAttr = {
                            addingAttrForNode = selected.nodeId
                        },
                        onEditText = {
                            editingTextForNode = selected.nodeId to selected.textContent
                        },
                        onOpenStyles = onOpenStyles
                    )
                }
            }
        }
    }

    // Edit attribute dialog
    editingAttr?.let { (nodeId, attrName, attrVal) ->
        var newVal by remember(nodeId, attrName) { mutableStateOf(attrVal) }
        AlertDialog(
            onDismissRequest = { editingAttr = null },
            containerColor = GraphitePanel,
            title = { Text("Edit @$attrName", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Temporary live DOM edit in this tab only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    OutlinedTextField(
                        value = newVal,
                        onValueChange = { newVal = it },
                        label = { Text("Attribute value") },
                        singleLine = false,
                        maxLines = 4
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateAttribute(nodeId, attrName, newVal, false)
                        editingAttr = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrismPurple)
                ) { Text("Apply", color = ObsidianBase) }
            },
            dismissButton = {
                TextButton(onClick = { editingAttr = null }) { Text("Cancel") }
            }
        )
    }

    // Add attribute dialog
    addingAttrForNode?.let { nodeId ->
        var attrName by remember { mutableStateOf("") }
        var attrVal by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingAttrForNode = null },
            containerColor = GraphitePanel,
            title = { Text("Add HTML Attribute", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = attrName,
                        onValueChange = { attrName = it },
                        label = { Text("Attribute name (e.g. data-test)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = attrVal,
                        onValueChange = { attrVal = it },
                        label = { Text("Value") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (attrName.isNotBlank()) {
                            onUpdateAttribute(nodeId, attrName.trim(), attrVal, false)
                        }
                        addingAttrForNode = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrismPurple)
                ) { Text("Add", color = ObsidianBase) }
            },
            dismissButton = {
                TextButton(onClick = { addingAttrForNode = null }) { Text("Cancel") }
            }
        )
    }

    // Edit textContent dialog
    editingTextForNode?.let { (nodeId, currentText) ->
        var textVal by remember(nodeId) { mutableStateOf(currentText) }
        AlertDialog(
            onDismissRequest = { editingTextForNode = null },
            containerColor = GraphitePanel,
            title = { Text("Edit Text Content", color = InkPrimary) },
            text = {
                OutlinedTextField(
                    value = textVal,
                    onValueChange = { textVal = it },
                    label = { Text("textContent") },
                    maxLines = 5
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateText(nodeId, textVal)
                        editingTextForNode = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrismPurple)
                ) { Text("Save", color = ObsidianBase) }
            },
            dismissButton = {
                TextButton(onClick = { editingTextForNode = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DomNodeRow(
    node: DomNodeItem,
    isSelected: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit
) {
    val indentDp = (node.depth.coerceAtMost(10) * 14).dp
    val annotated = remember(node) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = InkMuted)) { append("<") }
            withStyle(SpanStyle(color = SyntaxTag, fontWeight = FontWeight.Medium)) { append(node.tagName) }
            if (node.idAttr.isNotBlank()) {
                withStyle(SpanStyle(color = SyntaxAttrName)) { append(" id=") }
                withStyle(SpanStyle(color = SyntaxAttrValue)) { append("\"${node.idAttr}\"") }
            }
            if (node.classes.isNotEmpty()) {
                withStyle(SpanStyle(color = SyntaxAttrName)) { append(" class=") }
                withStyle(SpanStyle(color = SyntaxAttrValue)) {
                    append("\"${node.classes.take(3).joinToString(" ")}\"")
                }
            }
            withStyle(SpanStyle(color = InkMuted)) { append(">") }
            if (node.textPreview.isNotBlank()) {
                withStyle(SpanStyle(color = SyntaxText)) { append(" ${node.textPreview}") }
            } else if (node.hasChildren && !node.isExpanded) {
                withStyle(SpanStyle(color = InkMuted)) { append(" … (${node.childCount})") }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) PrismPurpleContainer.copy(alpha = 0.65f) else ObsidianBase)
            .clickable(onClick = onSelect)
            .padding(start = 6.dp + indentDp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (node.hasChildren) {
            Icon(
                imageVector = if (node.isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (node.isExpanded) "Collapse" else "Expand",
                tint = InkSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onToggleExpand)
            )
        } else {
            Spacer(modifier = Modifier.width(18.dp))
        }
        Text(
            text = annotated,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SelectedNodeDetailCard(
    detail: SelectedElementDetail,
    onCopyHtml: () -> Unit,
    onCopySelector: () -> Unit,
    onEditAttr: (String, String) -> Unit,
    onRemoveAttr: (String) -> Unit,
    onAddAttr: () -> Unit,
    onEditText: () -> Unit,
    onOpenStyles: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CharcoalSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "<${detail.tagName}>  ${detail.widthPx.toInt()}×${detail.heightPx.toInt()}px",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrismPurpleBright
                )
                Text(
                    text = detail.cssSelector,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.5.sp,
                    color = InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SmallActionChip(icon = Icons.Default.ContentCopy, label = "HTML", onClick = onCopyHtml)
            SmallActionChip(icon = Icons.Default.ContentCopy, label = "Selector", onClick = onCopySelector)
            SmallActionChip(icon = Icons.Default.Edit, label = "Styles", onClick = onOpenStyles)
        }

        // Attributes section
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("ATTRIBUTES (${detail.attributes.size})", style = MaterialTheme.typography.labelSmall, color = InkMuted, modifier = Modifier.weight(1f))
            SmallActionChip(icon = Icons.Default.Add, label = "Attr", onClick = onAddAttr)
        }

        if (detail.attributes.isEmpty()) {
            Text("No HTML attributes on this element.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(GraphitePanel)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
            ) {
                detail.attributes.entries.forEachIndexed { idx, (k, v) ->
                    if (idx > 0) HorizontalDivider(color = SubtleDivider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditAttr(k, v) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(k, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = SyntaxAttrName)
                        Text("=", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = InkMuted)
                        Text(
                            text = "\"$v\"",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = SyntaxAttrValue,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Remove attribute",
                            tint = DevCoral.copy(alpha = 0.8f),
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onRemoveAttr(k) }
                        )
                    }
                }
            }
        }

        if (detail.textContent.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(GraphitePanel)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                    .clickable(onClick = onEditText)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("TEXT CONTENT", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    Text(
                        text = detail.textContent,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = InkPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.Edit, contentDescription = "Edit text", tint = PrismPurple, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun SmallActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(GraphiteElevated)
            .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = InkSecondary, modifier = Modifier.size(13.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = InkPrimary)
    }
}

@Composable
fun InspectorEmptyState(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
    }
}
