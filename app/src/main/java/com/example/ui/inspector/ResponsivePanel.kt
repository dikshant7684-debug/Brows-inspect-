package com.example.ui.inspector

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.inspector.engine.ResponsivePreset
import com.example.inspector.engine.TabInspectionContext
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResponsivePanel(
    inspection: TabInspectionContext,
    isHomePage: Boolean,
    onSelectPreset: (ResponsivePreset) -> Unit,
    onApplyCustomDimensions: (Int, Int) -> Unit,
    onToggleOrientation: () -> Unit,
    onUpdateZoom: (Int) -> Unit
) {
    if (isHomePage) {
        InspectorEmptyState(
            title = "No webpage loaded",
            subtitle = "Load a website to test real responsive breakpoints, viewport meta resizing, orientation, and zoom."
        )
        return
    }

    val state = inspection.responsive
    var customWidthText by remember(state.widthDp) { mutableStateOf(state.widthDp.toString()) }
    var customHeightText by remember(state.heightDp) { mutableStateOf(state.heightDp.toString()) }

    LaunchedEffect(state.widthDp, state.heightDp) {
        customWidthText = state.widthDp.toString()
        customHeightText = state.heightDp.toString()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("DEVICE VIEWPORT PRESETS", style = MaterialTheme.typography.labelSmall, color = InkMuted)

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ResponsivePreset.entries.forEach { preset ->
                val active = state.preset == preset
                val subtitle = if (preset == ResponsivePreset.NATIVE) {
                    "Full device"
                } else {
                    "${preset.widthDp}×${preset.heightDp}"
                }
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) PrismPurpleContainer else GraphitePanel)
                        .border(1.dp, if (active) PrismPurple else HairlineBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelectPreset(preset) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) PrismPurpleBright else InkPrimary
                    )
                    Text(
                        text = subtitle,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = InkMuted
                    )
                }
            }
        }

        if (state.isEmulating) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customWidthText,
                    onValueChange = { customWidthText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Width (dp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = customHeightText,
                    onValueChange = { customHeightText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Height (dp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val w = customWidthText.toIntOrNull() ?: state.widthDp
                        val h = customHeightText.toIntOrNull() ?: state.heightDp
                        onApplyCustomDimensions(w, h)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrismPurple)
                ) {
                    Text("Set", color = ObsidianBase)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (state.isLandscape) "Orientation: Landscape" else "Orientation: Portrait",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkPrimary
                )
                OutlinedButton(onClick = onToggleOrientation) {
                    Icon(Icons.Default.ScreenRotation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Rotate")
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(GraphitePanel)
                .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Viewport Zoom", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                Text("${state.zoomPercent}%", fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, color = PrismPurpleBright)
            }
            Slider(
                value = state.zoomPercent.toFloat(),
                onValueChange = { onUpdateZoom(it.toInt()) },
                valueRange = 25f..200f
            )
            Text(
                text = if (state.isEmulating) {
                    "Active viewport: ${state.effectiveWidthDp}×${state.effectiveHeightDp}dp • Target DPR ${state.dpr}x (CSS media queries & resize events respond directly inside WebView)."
                } else {
                    "Using native device viewport dimensions."
                },
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
        }

        Spacer(Modifier.height(4.dp))
    }
}
