package com.example.ui.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.browser.engine.BrowserTab
import com.example.browser.engine.NavigationController
import com.example.browser.engine.PageSecurityState
import com.example.data.SearchEngine
import com.example.inspector.engine.ConsoleLogLevel
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DevAmber
import com.example.ui.theme.DevCoral
import com.example.ui.theme.DevEmerald
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphitePanel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PrismPurple
import com.example.ui.theme.PrismPurpleBright
import com.example.ui.theme.PrismPurpleContainer
import com.example.ui.theme.PrivateVioletBorder
import com.example.ui.theme.PrivateVioletSurface
import com.example.ui.theme.SubtleDivider
import com.example.viewmodel.FindInPageState

@Composable
fun BrowserTopBar(
    tab: BrowserTab,
    tabCount: Int,
    searchEngine: SearchEngine,
    isInspectorOpen: Boolean,
    findInPage: FindInPageState,
    onNavigateSubmit: (String) -> Unit,
    onCycleSearchEngine: () -> Unit,
    onReloadOrStop: () -> Unit,
    onToggleInspector: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit,
    onFindQueryChanged: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCloseFind: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }

    val displayUrl = remember(tab.url, isFocused) {
        when {
            tab.isHomePage -> ""
            isFocused -> tab.url
            else -> NavigationController.extractDisplayHost(tab.url).ifBlank { tab.url }
        }
    }

    var textFieldValue by remember { mutableStateOf(TextFieldValue(displayUrl)) }

    LaunchedEffect(tab.id, tab.url, isFocused) {
        val next = when {
            tab.isHomePage && !isFocused -> ""
            isFocused -> if (tab.isHomePage) "" else tab.url
            else -> NavigationController.extractDisplayHost(tab.url).ifBlank { tab.url }
        }
        textFieldValue = TextFieldValue(
            text = next,
            selection = if (isFocused) TextRange(0, next.length) else TextRange(next.length)
        )
    }

    val errorCount = remember(tab.inspection.consoleLogs) {
        tab.inspection.consoleLogs.count { it.level == ConsoleLogLevel.ERROR }
    }

    val barBackground = if (tab.isPrivate) PrivateVioletSurface else CharcoalSurface
    val omniboxBg = if (tab.isPrivate) GraphitePanel.copy(alpha = 0.85f) else GraphitePanel
    val omniboxBorder = when {
        isFocused -> PrismPurple
        tab.isPrivate -> PrivateVioletBorder
        else -> HairlineBorder
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBackground)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Omnibox
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(omniboxBg)
                    .border(1.dp, omniboxBorder, RoundedCornerShape(21.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecurityIndicatorIcon(
                    securityState = tab.securityState,
                    isPrivate = tab.isPrivate
                )

                Spacer(modifier = Modifier.width(6.dp))

                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (textFieldValue.text.isEmpty()) {
                        Text(
                            text = if (tab.isPrivate) {
                                "Private ${searchEngine.displayName} or URL"
                            } else {
                                "Search ${searchEngine.displayName} or URL"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = textFieldValue,
                        onValueChange = { textFieldValue = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = InkPrimary,
                            fontFamily = if (isFocused) JetBrainsMonoFamily else MaterialTheme.typography.bodyMedium.fontFamily
                        ),
                        cursorBrush = SolidColor(PrismPurple),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                val target = textFieldValue.text
                                focusManager.clearFocus()
                                onNavigateSubmit(target)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("address_bar_input")
                            .onFocusChanged { focusState ->
                                isFocused = focusState.isFocused
                            }
                    )
                }

                if (isFocused || tab.isHomePage) {
                    Text(
                        text = searchEngine.shortLabel,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PrismPurpleBright,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(PrismPurpleContainer)
                            .clickable(onClick = onCycleSearchEngine)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                            .testTag("omnibox_engine_badge")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }

                if (isFocused && textFieldValue.text.isNotEmpty()) {
                    IconButton(
                        onClick = { textFieldValue = TextFieldValue("") },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear URL",
                            tint = InkSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else if (!tab.isHomePage) {
                    IconButton(
                        onClick = onReloadOrStop,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("reload_stop_button")
                    ) {
                        Icon(
                            imageVector = if (tab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                            contentDescription = if (tab.isLoading) stringResource(R.string.action_stop) else stringResource(R.string.action_reload),
                            tint = InkSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // DevTools Inspect Toggle Button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isInspectorOpen) PrismPurpleContainer else GraphitePanel)
                    .border(
                        width = 1.dp,
                        color = if (isInspectorOpen) PrismPurple else HairlineBorder,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable(onClick = onToggleInspector)
                    .testTag("inspect_toggle_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Code,
                    contentDescription = stringResource(R.string.action_inspect),
                    tint = if (isInspectorOpen) PrismPurpleBright else InkSecondary,
                    modifier = Modifier.size(19.dp)
                )
                if (errorCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(DevCoral)
                    )
                }
            }

            // Tab Count Switcher Button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenTabs)
                    .testTag("tab_switcher_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .border(
                            width = 1.5.dp,
                            color = if (tab.isPrivate) PrismPurple else InkSecondary,
                            shape = RoundedCornerShape(5.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (tabCount > 99) "99" else tabCount.toString(),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (tab.isPrivate) PrismPurpleBright else InkPrimary
                    )
                }
            }

            // Overflow Menu Button
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("browser_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.action_menu),
                    tint = InkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Find-in-page bar
        AnimatedVisibility(visible = findInPage.isVisible) {
            FindInPageBar(
                state = findInPage,
                onQueryChanged = onFindQueryChanged,
                onPrev = { onFindNext(false) },
                onNext = { onFindNext(true) },
                onClose = onCloseFind
            )
        }

        // Progress hairline or subtle divider
        if (tab.isLoading && tab.progress in 1..99) {
            LinearProgressIndicator(
                progress = { tab.progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = PrismPurple,
                trackColor = SubtleDivider
            )
        } else {
            HorizontalDivider(thickness = 1.dp, color = SubtleDivider)
        }
    }
}

@Composable
private fun SecurityIndicatorIcon(
    securityState: PageSecurityState,
    isPrivate: Boolean
) {
    val (icon, tint, desc) = when {
        securityState == PageSecurityState.SSL_ERROR -> Triple(Icons.Default.Warning, DevCoral, "SSL certificate error")
        isPrivate && securityState == PageSecurityState.INTERNAL -> Triple(Icons.Default.VisibilityOff, PrismPurple, "Private browsing")
        securityState == PageSecurityState.SECURE_HTTPS -> Triple(Icons.Default.Lock, DevEmerald, "Secure HTTPS connection")
        securityState == PageSecurityState.INSECURE_HTTP -> Triple(Icons.Default.Warning, DevAmber, "Not secure HTTP connection")
        else -> Triple(Icons.Default.Search, InkMuted, "Search")
    }
    Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = tint,
        modifier = Modifier.size(16.dp)
    )
}

@Composable
private fun FindInPageBar(
    state: FindInPageState,
    onQueryChanged: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(GraphiteElevated)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = InkMuted,
            modifier = Modifier.size(16.dp)
        )
        Box(modifier = Modifier.weight(1f)) {
            if (state.query.isEmpty()) {
                Text(
                    text = "Find in page...",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
            }
            BasicTextField(
                value = state.query,
                onValueChange = onQueryChanged,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = InkPrimary),
                cursorBrush = SolidColor(PrismPurple),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("find_in_page_input")
            )
        }
        Text(
            text = "${state.activeOrdinal}/${state.totalMatches}",
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            color = InkSecondary
        )
        IconButton(onClick = onPrev, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match", tint = InkPrimary, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match", tint = InkPrimary, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close find", tint = InkSecondary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun BrowserBottomNavBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    isHomePage: Boolean,
    isInspectorOpen: Boolean,
    isPrivate: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onToggleInspector: () -> Unit,
    onOpenTabs: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (isPrivate) PrivateVioletSurface else CharcoalSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = SubtleDivider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = canGoBack || !isHomePage,
                    modifier = Modifier.testTag("nav_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = if (canGoBack || !isHomePage) InkPrimary else InkMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onForward,
                    enabled = canGoForward,
                    modifier = Modifier.testTag("nav_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.action_forward),
                        tint = if (canGoForward) InkPrimary else InkMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onHome,
                    modifier = Modifier.testTag("nav_home_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = "Start page",
                        tint = if (isHomePage) PrismPurple else InkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onToggleInspector,
                    modifier = Modifier.testTag("nav_inspect_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = stringResource(R.string.action_inspect),
                        tint = if (isInspectorOpen) PrismPurpleBright else InkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenTabs,
                    modifier = Modifier.testTag("nav_tabs_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = stringResource(R.string.action_tabs),
                        tint = if (isPrivate) PrismPurple else InkSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
