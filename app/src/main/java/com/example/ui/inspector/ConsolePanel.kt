package com.example.ui.inspector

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.inspector.engine.ConsoleLogEntry
import com.example.inspector.engine.ConsoleLogLevel
import com.example.inspector.engine.TabInspectionContext
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DevAmber
import com.example.ui.theme.DevAmberContainer
import com.example.ui.theme.DevCoral
import com.example.ui.theme.DevCoralContainer
import com.example.ui.theme.DevEmerald
import com.example.ui.theme.DevSky
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphitePanel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.PrismPurple
import com.example.ui.theme.PrismPurpleBright
import com.example.ui.theme.PrismPurpleContainer
import com.example.ui.theme.SubtleDivider

private enum class ConsoleFilter(val label: String) {
    ALL("All"),
    ERRORS("Errors"),
    WARNINGS("Warnings"),
    LOGS("Logs")
}

@Composable
fun ConsolePanel(
    inspection: TabInspectionContext,
    isHomePage: Boolean,
    onExecuteJs: (String) -> Unit,
    onClearConsole: () -> Unit,
    onNotify: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(ConsoleFilter.ALL) }
    var commandInput by remember { mutableStateOf("") }
    var historyCursor by remember { mutableIntStateOf(-1) }
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    val filteredLogs = remember(inspection.consoleLogs, selectedFilter) {
        when (selectedFilter) {
            ConsoleFilter.ALL -> inspection.consoleLogs
            ConsoleFilter.ERRORS -> inspection.consoleLogs.filter { it.level == ConsoleLogLevel.ERROR }
            ConsoleFilter.WARNINGS -> inspection.consoleLogs.filter { it.level == ConsoleLogLevel.WARN }
            ConsoleFilter.LOGS -> inspection.consoleLogs.filter {
                it.level == ConsoleLogLevel.LOG ||
                    it.level == ConsoleLogLevel.INFO ||
                    it.level == ConsoleLogLevel.DEBUG ||
                    it.level == ConsoleLogLevel.COMMAND ||
                    it.level == ConsoleLogLevel.RESULT
            }
        }
    }

    LaunchedEffect(filteredLogs.size) {
        if (filteredLogs.isNotEmpty()) {
            listState.animateScrollToItem(filteredLogs.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Filter & Toolbar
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
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ConsoleFilter.entries.forEach { filter ->
                    val active = selectedFilter == filter
                    val count = when (filter) {
                        ConsoleFilter.ALL -> inspection.consoleLogs.size
                        ConsoleFilter.ERRORS -> inspection.consoleLogs.count { it.level == ConsoleLogLevel.ERROR }
                        ConsoleFilter.WARNINGS -> inspection.consoleLogs.count { it.level == ConsoleLogLevel.WARN }
                        ConsoleFilter.LOGS -> inspection.consoleLogs.size
                    }
                    val label = if (filter == ConsoleFilter.LOGS) filter.label else "${filter.label} ($count)"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) PrismPurpleContainer else GraphitePanel)
                            .border(1.dp, if (active) PrismPurple else HairlineBorder, RoundedCornerShape(6.dp))
                            .clickable { selectedFilter = filter }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) PrismPurpleBright else InkSecondary
                        )
                    }
                }
            }

            IconButton(
                onClick = {
                    val allText = filteredLogs.joinToString("\n") { "[${it.level.label}] ${it.message}" }
                    clipboard.setText(AnnotatedString(allText))
                    onNotify("Console output copied")
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy console", tint = InkSecondary, modifier = Modifier.size(16.dp))
            }

            IconButton(onClick = onClearConsole, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Clear console", tint = InkSecondary, modifier = Modifier.size(17.dp))
            }
        }

        HorizontalDivider(color = SubtleDivider)

        // Log List
        if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isHomePage) {
                        "Open a webpage to capture console output and run JavaScript."
                    } else {
                        "No console entries yet. Type a JavaScript expression below."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("console_log_list")
            ) {
                items(filteredLogs, key = { it.id }) { entry ->
                    ConsoleLogRow(
                        entry = entry,
                        onCopy = {
                            clipboard.setText(AnnotatedString(entry.message))
                            onNotify("Log entry copied")
                        }
                    )
                    HorizontalDivider(color = SubtleDivider)
                }
            }
        }

        HorizontalDivider(color = HairlineBorder)

        // Interactive JS REPL Prompt
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CharcoalSurface)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "›",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 15.sp,
                color = PrismPurpleBright
            )
            Box(modifier = Modifier.weight(1f)) {
                if (commandInput.isEmpty()) {
                    Text(
                        text = if (isHomePage) "Load a site first..." else "Evaluate JS in page context (e.g. document.title)",
                        style = MonoCodeStyle,
                        color = InkMuted
                    )
                }
                BasicTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    enabled = !isHomePage,
                    singleLine = true,
                    textStyle = MonoCodeStyle.copy(color = InkPrimary),
                    cursorBrush = SolidColor(PrismPurple),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (commandInput.isNotBlank()) {
                                onExecuteJs(commandInput)
                                commandInput = ""
                                historyCursor = -1
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("console_js_input")
                )
            }

            if (inspection.consoleHistory.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val hist = inspection.consoleHistory
                        val nextIdx = if (historyCursor < 0) hist.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                        historyCursor = nextIdx
                        commandInput = hist[nextIdx]
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous command", tint = InkSecondary, modifier = Modifier.size(17.dp))
                }
            }

            IconButton(
                onClick = {
                    if (commandInput.isNotBlank()) {
                        onExecuteJs(commandInput)
                        commandInput = ""
                        historyCursor = -1
                    }
                },
                enabled = !isHomePage && commandInput.isNotBlank(),
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (!isHomePage && commandInput.isNotBlank()) PrismPurple else GraphiteElevated)
                    .testTag("console_run_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Run JS",
                    tint = if (!isHomePage && commandInput.isNotBlank()) ObsidianBase else InkMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun ConsoleLogRow(
    entry: ConsoleLogEntry,
    onCopy: () -> Unit
) {
    val bg = when (entry.level) {
        ConsoleLogLevel.ERROR -> DevCoralContainer.copy(alpha = 0.55f)
        ConsoleLogLevel.WARN -> DevAmberContainer.copy(alpha = 0.45f)
        else -> ObsidianBase
    }
    val badgeColor = when (entry.level) {
        ConsoleLogLevel.ERROR -> DevCoral
        ConsoleLogLevel.WARN -> DevAmber
        ConsoleLogLevel.INFO -> DevSky
        ConsoleLogLevel.COMMAND -> PrismPurpleBright
        ConsoleLogLevel.RESULT -> DevEmerald
        else -> InkSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable(onClick = onCopy)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = entry.level.label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.5.sp,
            color = badgeColor,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(GraphitePanel)
                .padding(horizontal = 5.dp, vertical = 1.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.message,
                style = MonoCodeStyle,
                color = if (entry.level == ConsoleLogLevel.ERROR) DevCoral else InkPrimary
            )
            if (entry.source.isNotBlank() && entry.source != "input" && entry.source != "console.eval") {
                val loc = entry.source.substringAfterLast('/').ifBlank { entry.source } +
                    (entry.lineNumber?.let { ":$it" } ?: "")
                Text(text = loc, fontFamily = JetBrainsMonoFamily, fontSize = 9.5.sp, color = InkMuted)
            }
        }
    }
}
