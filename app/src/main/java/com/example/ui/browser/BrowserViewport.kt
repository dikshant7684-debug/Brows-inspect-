package com.example.ui.browser

import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.browser.engine.BrowserTab
import com.example.browser.engine.SitePermissionRequest
import com.example.browser.engine.SslErrorPrompt
import com.example.data.BookmarkEntity
import com.example.data.SearchEngine
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DevAmber
import com.example.ui.theme.DevCoral
import com.example.ui.theme.DevCoralContainer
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
import com.example.ui.theme.PrivateVioletBorder
import com.example.ui.theme.PrivateVioletSurface
import com.example.ui.theme.SubtleDivider

private data class QuickSite(
    val label: String,
    val url: String,
    val subtitle: String
)

private val QUICK_SITES = listOf(
    QuickSite("DuckDuckGo", "https://duckduckgo.com", "Private web search"),
    QuickSite("Example.com", "https://example.com", "Clean HTML baseline"),
    QuickSite("MDN Web Docs", "https://developer.mozilla.org", "DOM & CSS docs"),
    QuickSite("Wikipedia", "https://en.m.wikipedia.org", "Large DOM & images"),
    QuickSite("Hacker News", "https://news.ycombinator.com", "Dense list layout"),
    QuickSite("React.dev", "https://react.dev", "SPA / JS app")
)

@Composable
fun BrowserViewport(
    activeTab: BrowserTab,
    searchEngine: SearchEngine,
    bookmarks: List<BookmarkEntity>,
    getWebView: (BrowserTab) -> WebView,
    onNavigateInput: (String) -> Unit,
    onNavigateUrl: (String) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onReloadTab: () -> Unit,
    onOpenInspector: () -> Unit,
    onTogglePicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBase)
    ) {
        if (activeTab.isHomePage) {
            StartPageContent(
                isPrivate = activeTab.isPrivate,
                searchEngine = searchEngine,
                bookmarks = bookmarks,
                onSearchSubmit = onNavigateInput,
                onSelectSearchEngine = onSelectSearchEngine,
                onNavigateUrl = onNavigateUrl,
                onOpenInspector = onOpenInspector
            )
        } else {
            val responsive = activeTab.inspection.responsive
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (responsive.isEmulating) ObsidianBase else Color.White),
                contentAlignment = Alignment.Center
            ) {
                val webViewContainerModifier = if (responsive.isEmulating) {
                    val targetW = responsive.effectiveWidthDp.dp
                    val targetH = responsive.effectiveHeightDp.dp
                    val fitW = minOf(targetW, maxWidth - 16.dp)
                    val fitH = minOf(targetH, maxHeight - 36.dp)
                    Modifier
                        .padding(8.dp)
                        .size(width = fitW.coerceAtLeast(200.dp), height = fitH.coerceAtLeast(200.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, PrismPurple, RoundedCornerShape(10.dp))
                } else {
                    Modifier.fillMaxSize()
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (responsive.isEmulating) {
                        Row(
                            modifier = Modifier
                                .padding(top = 6.dp, bottom = 2.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(GraphitePanel)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${responsive.preset.label} • ${responsive.effectiveWidthDp}×${responsive.effectiveHeightDp}dp • ${responsive.zoomPercent}%",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                color = PrismPurpleBright
                            )
                        }
                    }

                    Box(
                        modifier = if (responsive.isEmulating) {
                            webViewContainerModifier
                        } else {
                            Modifier.fillMaxSize()
                        }
                    ) {
                        key(activeTab.id) {
                            AndroidView(
                                factory = {
                                    getWebView(activeTab).apply {
                                        (parent as? ViewGroup)?.removeView(this)
                                    }
                                },
                                update = { view ->
                                    if (view.parent == null) {
                                        // Attached by AndroidView
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("browser_webview")
                            )
                        }
                    }
                }
            }
        }

        // Element Picker active HUD
        if (activeTab.inspection.isElementPickerActive) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(CharcoalSurface.copy(alpha = 0.95f))
                    .border(1.dp, PrismPurple, RoundedCornerShape(20.dp))
                    .clickable(onClick = onTogglePicker)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(PrismPurple)
                )
                Text(
                    text = "Picker active — tap any element on page (tap here to cancel)",
                    style = MaterialTheme.typography.labelMedium,
                    color = InkPrimary
                )
            }
        }

        // Crash or Network Error Banner
        if (activeTab.errorBanner != null && !activeTab.isHomePage) {
            Surface(
                color = DevCoralContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .fillMaxWidth()
                    .border(1.dp, DevCoral.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = DevCoral)
                    Text(
                        text = activeTab.errorBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onReloadTab) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reload")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartPageContent(
    isPrivate: Boolean,
    searchEngine: SearchEngine,
    bookmarks: List<BookmarkEntity>,
    onSearchSubmit: (String) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onNavigateUrl: (String) -> Unit,
    onOpenInspector: () -> Unit
) {
    var startSearchQuery by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isPrivate) {
                        listOf(PrivateVioletSurface, ObsidianBase)
                    } else {
                        listOf(CharcoalSurface, ObsidianBase)
                    }
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Brand Header
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isPrivate) PrivateVioletSurface else PrismPurpleContainer)
                    .border(
                        1.dp,
                        if (isPrivate) PrivateVioletBorder else PrismPurple.copy(alpha = 0.5f),
                        RoundedCornerShape(16.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPrivate) Icons.Default.VisibilityOff else Icons.Default.Code,
                    contentDescription = null,
                    tint = PrismPurpleBright,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = if (isPrivate) "Private Browsing" else "Prism Browser",
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
            Text(
                text = if (isPrivate) {
                    "History, cookies, and form data stay isolated and are wiped when private tabs close."
                } else {
                    "Fast Chromium browser with DuckDuckGo search and live DOM, CSS, Console & Network inspection."
                },
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }

        // Start Page Search Box + 1-Tap Search Engine Switcher
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(GraphitePanel)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(24.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = PrismPurpleBright,
                    modifier = Modifier.size(19.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (startSearchQuery.isEmpty()) {
                        Text(
                            text = "Search ${searchEngine.displayName} or enter URL",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = startSearchQuery,
                        onValueChange = { startSearchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = InkPrimary),
                        cursorBrush = SolidColor(PrismPurple),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (startSearchQuery.isNotBlank()) {
                                    focusManager.clearFocus()
                                    onSearchSubmit(startSearchQuery)
                                    startSearchQuery = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_page_search_input")
                    )
                }
                if (startSearchQuery.isNotBlank()) {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            onSearchSubmit(startSearchQuery)
                            startSearchQuery = ""
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Search",
                            tint = PrismPurpleBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SearchEngine.entries.forEach { engine ->
                    val selected = engine == searchEngine
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) PrismPurpleContainer else GraphitePanel)
                            .border(
                                1.dp,
                                if (selected) PrismPurple else HairlineBorder,
                                RoundedCornerShape(16.dp)
                            )
                            .clickable { onSelectSearchEngine(engine) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("search_engine_chip_${engine.id}")
                    ) {
                        Text(
                            text = engine.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) PrismPurpleBright else InkSecondary
                        )
                    }
                }
            }
        }

        // Quick Launch Sites for real-world browsing & testing
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "QUICK LAUNCH",
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 2
            ) {
                QUICK_SITES.forEach { site ->
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = true)
                            .clip(RoundedCornerShape(12.dp))
                            .background(GraphitePanel)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                            .clickable { onNavigateUrl(site.url) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GraphiteElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = null,
                                tint = PrismPurple,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = site.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = site.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Bookmarks Shelf (real Room persistence)
        if (bookmarks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "BOOKMARKS",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(GraphitePanel)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                ) {
                    bookmarks.take(6).forEachIndexed { idx, bm ->
                        if (idx > 0) HorizontalDivider(color = SubtleDivider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateUrl(bm.url) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = null,
                                tint = PrismPurple,
                                modifier = Modifier.size(17.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bm.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = bm.url,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.5.sp,
                                    color = InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Inspector Quick Info Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(GraphitePanel)
                .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenInspector)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Language,
                contentDescription = null,
                tint = PrismPurple,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Real-Time DevTools Engine Ready",
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary
                )
                Text(
                    text = "Open any URL above or enter an address, then tap </> in the toolbar to inspect live DOM, CSS, Console, Network, Performance, and Viewport.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        }
    }
}

@Composable
fun SslErrorWarningDialog(
    prompt: SslErrorPrompt,
    onGoBackSafe: () -> Unit,
    onProceedUnsafe: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onGoBackSafe,
        containerColor = GraphitePanel,
        icon = {
            Icon(Icons.Default.Security, contentDescription = null, tint = DevCoral)
        },
        title = {
            Text(stringResource(R.string.ssl_warning_title), color = InkPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = prompt.describePrimaryError(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkPrimary
                )
                Text(
                    text = prompt.url,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = DevAmber
                )
                Text(
                    text = prompt.certificateSummary,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.5.sp,
                    color = InkSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onGoBackSafe,
                colors = ButtonDefaults.buttonColors(containerColor = PrismPurple)
            ) {
                Text(stringResource(R.string.ssl_go_back), color = ObsidianBase)
            }
        },
        dismissButton = {
            TextButton(onClick = onProceedUnsafe) {
                Text("Proceed anyway (Unsafe)", color = DevCoral)
            }
        }
    )
}

@Composable
fun SitePermissionPromptDialog(
    request: SitePermissionRequest,
    onAllow: () -> Unit,
    onDeny: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDeny,
        containerColor = GraphitePanel,
        icon = {
            Icon(Icons.Default.Security, contentDescription = null, tint = PrismPurple)
        },
        title = {
            Text(stringResource(R.string.permission_dialog_title), color = InkPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${request.origin} wants to access your ${request.displayLabel}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkPrimary
                )
                Text(
                    text = "You can revoke saved permissions anytime in Menu → Website Permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAllow,
                colors = ButtonDefaults.buttonColors(containerColor = PrismPurple)
            ) {
                Text(stringResource(R.string.permission_allow), color = ObsidianBase)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDeny) {
                Text(stringResource(R.string.permission_deny), color = InkPrimary)
            }
        }
    )
}

@Composable
fun ExternalSchemePromptDialog(
    url: String,
    onOpen: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = GraphitePanel,
        title = { Text("Open external app?", color = InkPrimary) },
        text = {
            Text(
                text = "This link wants to open another app:\n$url",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
        },
        confirmButton = {
            Button(onClick = onOpen) { Text("Open") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}
