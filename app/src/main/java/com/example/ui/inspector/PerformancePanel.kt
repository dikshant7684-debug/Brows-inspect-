package com.example.ui.inspector

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.inspector.engine.PerformanceSnapshot
import com.example.inspector.engine.TabInspectionContext
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DevAmber
import com.example.ui.theme.DevCoral
import com.example.ui.theme.DevEmerald
import com.example.ui.theme.GraphitePanel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PrismPurpleBright
import com.example.ui.theme.SubtleDivider
import java.util.Locale

@Composable
fun PerformancePanel(
    inspection: TabInspectionContext,
    isHomePage: Boolean,
    onRefreshPerf: () -> Unit
) {
    if (isHomePage) {
        InspectorEmptyState(
            title = "No performance trace",
            subtitle = "Load a live website to measure real Navigation Timing, Resource Timing, LCP, CLS, and memory metrics."
        )
        return
    }

    val perf: PerformanceSnapshot = inspection.performance

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CharcoalSurface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "REAL BROWSER TIMING & WEB VITALS",
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRefreshPerf, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh metrics", tint = InkSecondary, modifier = Modifier.size(16.dp))
            }
        }
        HorizontalDivider(color = SubtleDivider)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(2.dp)) }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricTile(
                            label = "Page Load",
                            value = perf.navigationDurationMs?.let { "${it.toInt()} ms" } ?: "Unavailable",
                            accent = if (perf.navigationDurationMs != null) DevEmerald else InkMuted,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "DOMContentLoaded",
                            value = perf.domContentLoadedMs?.let { "${it.toInt()} ms" } ?: "Unavailable",
                            accent = if (perf.domContentLoadedMs != null) PrismPurpleBright else InkMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricTile(
                            label = "TTFB",
                            value = perf.ttfbMs?.let { "${it.toInt()} ms" } ?: "Unavailable",
                            accent = if (perf.ttfbMs != null) InkPrimary else InkMuted,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "DOM Interactive",
                            value = perf.domInteractiveMs?.let { "${it.toInt()} ms" } ?: "Unavailable",
                            accent = if (perf.domInteractiveMs != null) InkPrimary else InkMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricTile(
                            label = "LCP",
                            value = perf.lcpMs?.let { "${it.toInt()} ms" } ?: "Unavailable",
                            accent = when {
                                perf.lcpMs == null -> InkMuted
                                perf.lcpMs <= 2500 -> DevEmerald
                                perf.lcpMs <= 4000 -> DevAmber
                                else -> DevCoral
                            },
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "CLS",
                            value = perf.clsScore?.let { String.format(Locale.US, "%.3f", it) } ?: "Unavailable",
                            accent = when {
                                perf.clsScore == null -> InkMuted
                                perf.clsScore <= 0.1 -> DevEmerald
                                perf.clsScore <= 0.25 -> DevAmber
                                else -> DevCoral
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricTile(
                            label = "JS Heap Used",
                            value = if (perf.jsHeapUsedBytes != null) {
                                "${formatBytes(perf.jsHeapUsedBytes)} / ${formatBytes(perf.jsHeapTotalBytes)}"
                            } else {
                                "Unavailable"
                            },
                            accent = if (perf.jsHeapUsedBytes != null) InkPrimary else InkMuted,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "JS Errors",
                            value = perf.jsErrorCount.toString(),
                            accent = if (perf.jsErrorCount > 0) DevCoral else DevEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                Text(
                    text = "RESOURCE TIMING (${perf.resourceTimings.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
            }

            if (perf.resourceTimings.isEmpty()) {
                item {
                    Text(
                        text = "No Resource Timing entries reported yet. Tap Refresh after page load completes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                }
            } else {
                items(perf.resourceTimings) { res ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GraphitePanel)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = res.initiatorType.uppercase(),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.5.sp,
                            color = PrismPurpleBright
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = res.name.substringAfterLast('/').substringBefore('?').ifBlank { res.name },
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Transfer: ${formatBytes(res.transferSizeBytes)} • Encoded: ${formatBytes(res.encodedBodySizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted
                            )
                        }
                        Text(
                            text = "${res.durationMs.toInt()}ms",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = DevEmerald
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(GraphitePanel)
            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent
        )
    }
}
