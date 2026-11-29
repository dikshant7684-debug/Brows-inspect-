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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.inspector.engine.NetworkMonitor
import com.example.inspector.engine.NetworkRequestEntry
import com.example.inspector.engine.NetworkResourceType
import com.example.inspector.engine.TabInspectionContext
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DevAmber
import com.example.ui.theme.DevAmberContainer
import com.example.ui.theme.DevCoral
import com.example.ui.theme.DevEmerald
import com.example.ui.theme.DevSky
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
import java.util.Locale

@Composable
fun NetworkPanel(
    inspection: TabInspectionContext,
    isHomePage: Boolean,
    onClearNetwork: () -> Unit,
    onNotify: (String) -> Unit
) {
    if (isHomePage) {
        InspectorEmptyState(
            title = "No network session",
            subtitle = "Load a website to observe real WebView subresources, Fetch/XHR calls, and Resource Timing metrics."
        )
        return
    }

    var selectedType by remember { mutableStateOf(NetworkResourceType.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var inspectedEntry by remember { mutableStateOf<NetworkRequestEntry?>(null) }
    val clipboard = LocalClipboardManager.current

    val filterTabs = remember {
        listOf(
            NetworkResourceType.ALL,
            NetworkResourceType.API,
            NetworkResourceType.FETCH_XHR,
            NetworkResourceType.JS,
            NetworkResourceType.CSS,
            NetworkResourceType.IMAGES,
            NetworkResourceType.DOCUMENTS,
            NetworkResourceType.FONTS,
            NetworkResourceType.MEDIA
        )
    }

    val apiCount = remember(inspection.networkRequests) {
        inspection.networkRequests.count { NetworkMonitor.isApiRequest(it) }
    }

    val filteredRequests = remember(inspection.networkRequests, selectedType, searchQuery) {
        inspection.networkRequests.filter { req ->
            val typeOk = when (selectedType) {
                NetworkResourceType.ALL -> true
                NetworkResourceType.API -> NetworkMonitor.isApiRequest(req)
                else -> req.resourceType == selectedType
            }
            val queryOk = searchQuery.isBlank() ||
                req.url.contains(searchQuery, ignoreCase = true) ||
                req.method.contains(searchQuery, ignoreCase = true)
            typeOk && queryOk
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search + Clear Row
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
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(GraphitePanel)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = InkMuted, modifier = Modifier.size(14.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) Text("Filter URL or method", style = MonoSmallStyle, color = InkMuted)
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MonoSmallStyle.copy(color = InkPrimary),
                        cursorBrush = SolidColor(PrismPurple),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Clear filter",
                        tint = InkMuted,
                        modifier = Modifier
                            .size(14.dp)
                            .clickable { searchQuery = "" }
                    )
                }
            }
            Text(
                text = "${filteredRequests.size} req",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                color = InkSecondary
            )
            IconButton(onClick = onClearNetwork, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Clear network log", tint = InkSecondary, modifier = Modifier.size(17.dp))
            }
        }

        // Resource Type Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CharcoalSurface)
                .horizontalScroll(rememberScrollState())
                .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filterTabs.forEach { type ->
                val active = selectedType == type
                val chipLabel = if (type == NetworkResourceType.API && apiCount > 0) {
                    "${type.label} ($apiCount)"
                } else {
                    type.label
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) PrismPurpleContainer else GraphitePanel)
                        .border(1.dp, if (active) PrismPurple else HairlineBorder, RoundedCornerShape(6.dp))
                        .clickable { selectedType = type }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                        .testTag("network_filter_${type.name.lowercase(Locale.US)}")
                ) {
                    Text(
                        text = chipLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) PrismPurpleBright else InkSecondary
                    )
                }
            }
        }

        HorizontalDivider(color = SubtleDivider)

        // WebView Limitation / API Filter Disclosure
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GraphitePanel)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Default.Info, contentDescription = null, tint = DevSky, modifier = Modifier.size(14.dp))
            Text(
                text = if (selectedType == NetworkResourceType.API) {
                    "Showing all detected API requests (Fetch, XHR, JSON, GraphQL, REST, and non-GET calls)."
                } else {
                    "Fetch/XHR exposes full status, headers & body; passive WebView subresources omit response status/body where restricted by Android WebView."
                },
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                maxLines = 2
            )
        }

        HorizontalDivider(color = SubtleDivider)

        if (filteredRequests.isEmpty()) {
            InspectorEmptyState(
                title = if (selectedType == NetworkResourceType.API) "No API requests yet" else "No matching requests",
                subtitle = if (selectedType == NetworkResourceType.API) {
                    "Interact with the page or reload to capture live Fetch, XHR, JSON, and REST API requests."
                } else {
                    "Reload the page or trigger Fetch/XHR activity to capture live requests."
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("network_request_list")
            ) {
                items(filteredRequests, key = { it.id }) { req ->
                    NetworkRequestRow(req = req, onClick = { inspectedEntry = req })
                    HorizontalDivider(color = SubtleDivider)
                }
            }
        }
    }

    inspectedEntry?.let { entry ->
        NetworkDetailDialog(
            entry = entry,
            onCopyText = { label, text ->
                clipboard.setText(AnnotatedString(text))
                onNotify("$label copied")
            },
            onClose = { inspectedEntry = null }
        )
    }
}

@Composable
private fun NetworkRequestRow(
    req: NetworkRequestEntry,
    onClick: () -> Unit
) {
    val statusStr = req.statusCode?.toString() ?: "—"
    val statusColor = when {
        req.statusCode == null -> InkMuted
        req.statusCode in 200..299 -> DevEmerald
        req.statusCode in 300..399 -> DevSky
        req.statusCode == 0 || req.statusCode >= 400 -> DevCoral
        else -> InkPrimary
    }
    val sizeStr = formatBytes(req.responseSizeBytes)
    val durStr = req.durationMs?.let { "${it.toInt()}ms" } ?: "—"
    val shortName = remember(req.url) {
        val afterSlash = req.url.substringAfterLast('/').substringBefore('?')
        afterSlash.ifBlank { req.url }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianBase)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = statusStr,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = statusColor
        )
        Text(
            text = req.method,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.5.sp,
            color = PrismPurpleBright
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = shortName,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.5.sp,
                color = InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${req.resourceType.label} • ${req.sourceLayer} • $sizeStr • $durStr",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NetworkDetailDialog(
    entry: NetworkRequestEntry,
    onCopyText: (String, String) -> Unit,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = GraphitePanel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${entry.method} • ${entry.statusCode?.toString() ?: "Status N/A"}", color = InkPrimary, modifier = Modifier.weight(1f))
                IconButton(onClick = { onCopyText("Request URL", entry.url) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy URL", tint = PrismPurpleBright, modifier = Modifier.size(16.dp))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(entry.url, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = PrismPurpleBright)
                Text(
                    text = "Type: ${entry.resourceType.label} | Layer: ${entry.sourceLayer} | Duration: ${entry.durationMs?.let { "${it}ms" } ?: "Unavailable"} | Size: ${formatBytes(entry.responseSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )

                if (entry.limitationNote != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(DevAmberContainer)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = DevAmber, modifier = Modifier.size(15.dp))
                        Text(entry.limitationNote, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    }
                }

                HeaderBlock("REQUEST HEADERS", entry.requestHeaders)

                if (!entry.requestBodyPreview.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("REQUEST BODY", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        IconButton(onClick = { onCopyText("Request body", entry.requestBodyPreview) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy request body", tint = PrismPurpleBright, modifier = Modifier.size(14.dp))
                        }
                    }
                    Text(
                        text = entry.requestBodyPreview,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        color = InkPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianBase)
                            .padding(8.dp)
                    )
                }

                HeaderBlock("RESPONSE HEADERS", entry.responseHeaders)

                if (!entry.responsePreview.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("RESPONSE PREVIEW", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        IconButton(onClick = { onCopyText("Response preview", entry.responsePreview) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy response", tint = PrismPurpleBright, modifier = Modifier.size(14.dp))
                        }
                    }
                    Text(
                        text = entry.responsePreview,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        color = InkPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianBase)
                            .padding(8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text("Close") }
        }
    )
}

@Composable
private fun HeaderBlock(title: String, headers: Map<String, String>) {
    Text("$title (${headers.size})", style = MaterialTheme.typography.labelSmall, color = InkMuted)
    if (headers.isEmpty()) {
        Text("Unavailable or none sent.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianBase)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            headers.forEach { (k, v) ->
                Text("$k: $v", fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = InkSecondary)
            }
        }
    }
}

fun formatBytes(bytes: Long?): String {
    if (bytes == null || bytes < 0L) return "N/A"
    return when {
        bytes < 1024 -> "${bytes}B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1fKB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2fMB", bytes / (1024.0 * 1024.0))
    }
}
