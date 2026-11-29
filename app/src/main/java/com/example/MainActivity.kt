package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.engine.NavigationController
import com.example.data.SearchEngine
import com.example.ui.browser.AppUpdateAvailableDialog
import com.example.ui.browser.BookmarksOverlay
import com.example.ui.browser.BrowserBottomNavBar
import com.example.ui.browser.BrowserOverflowMenuSheet
import com.example.ui.browser.BrowserTopBar
import com.example.ui.browser.BrowserViewport
import com.example.ui.browser.DownloadsOverlay
import com.example.ui.browser.ExternalSchemePromptDialog
import com.example.ui.browser.HistoryOverlay
import com.example.ui.browser.InspectorGuideOverlay
import com.example.ui.browser.SettingsOverlay
import com.example.ui.browser.SitePermissionPromptDialog
import com.example.ui.browser.SitePermissionsOverlay
import com.example.ui.browser.SslErrorWarningDialog
import com.example.ui.browser.TabSwitcherOverlay
import com.example.ui.inspector.InspectorWorkspace
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.PrismBrowserTheme
import com.example.viewmodel.ActiveOverlayScreen
import com.example.viewmodel.BrowserEvent
import com.example.viewmodel.BrowserViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            PrismBrowserTheme {
                PrismBrowserApp(viewModel = viewModel)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.onActivityPaused()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onActivityResumed()
    }
}

@Composable
fun PrismBrowserApp(viewModel: BrowserViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val sitePermissions by viewModel.sitePermissions.collectAsStateWithLifecycle()

    val activeTab = uiState.activeTab ?: return

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { resultMap ->
        viewModel.onAndroidRuntimePermissionsResult(resultMap)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is BrowserEvent.Toast -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
                is BrowserEvent.RequestAndroidPermissions -> {
                    permissionLauncher.launch(event.permissions.toTypedArray())
                }
                is BrowserEvent.OpenExternalIntent -> {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, event.url.toUri())
                        context.startActivity(intent)
                    }.onFailure {
                        Toast.makeText(context, "No app available to open this link", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    // System bar visibility for full-screen browsing / HTML5 fullscreen video
    val isFullScreen = uiState.isFullscreenBrowsing || uiState.htmlCustomView != null
    DisposableEffect(isFullScreen) {
        val window = (context as? ComponentActivity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullScreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }

    // Intercept system Back button cleanly across overlays, find bar, WebView history, and inspector
    val shouldHandleBack = uiState.htmlCustomView != null ||
        uiState.activeOverlay != ActiveOverlayScreen.NONE ||
        uiState.isMenuOpen ||
        uiState.findInPage.isVisible ||
        !activeTab.isHomePage ||
        uiState.isInspectorOpen

    BackHandler(enabled = shouldHandleBack) {
        viewModel.goBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!uiState.isFullscreenBrowsing) {
                BrowserTopBar(
                    tab = activeTab,
                    tabCount = uiState.tabState.tabs.size,
                    searchEngine = settings.searchEngine,
                    isInspectorOpen = uiState.isInspectorOpen,
                    findInPage = uiState.findInPage,
                    onNavigateSubmit = { viewModel.navigateFromOmnibox(it) },
                    onCycleSearchEngine = {
                        val engines = SearchEngine.entries
                        val next = engines[(engines.indexOf(settings.searchEngine) + 1) % engines.size]
                        viewModel.setSearchEngine(next)
                    },
                    onReloadOrStop = { viewModel.reloadOrStop() },
                    onToggleInspector = { viewModel.toggleInspector() },
                    onOpenTabs = { viewModel.openOverlay(ActiveOverlayScreen.TABS) },
                    onOpenMenu = { viewModel.setMenuOpen(true) },
                    onFindQueryChanged = { viewModel.updateFindQuery(it) },
                    onFindNext = { viewModel.findNextMatch(it) },
                    onCloseFind = { viewModel.closeFindInPage() }
                )
            }

            // Adaptive layout: side-by-side split on wide/tablet screens (>= 720dp), vertical split on mobile
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val useHorizontalSplit = uiState.isInspectorOpen && maxWidth >= 720.dp

                if (useHorizontalSplit) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        BrowserViewport(
                            activeTab = activeTab,
                            searchEngine = settings.searchEngine,
                            bookmarks = bookmarks,
                            getWebView = { viewModel.getOrCreateActiveWebView(it) },
                            onNavigateInput = { viewModel.navigateFromOmnibox(it) },
                            onNavigateUrl = { viewModel.navigateTabToUrl(activeTab.id, it) },
                            onSelectSearchEngine = { viewModel.setSearchEngine(it) },
                            onReloadTab = { viewModel.reloadOrStop() },
                            onOpenInspector = { viewModel.setInspectorOpen(true) },
                            onTogglePicker = { viewModel.toggleElementPicker() },
                            modifier = Modifier
                                .weight(1f - uiState.inspectorHeightMode.fraction.coerceAtMost(0.65f))
                                .fillMaxHeight()
                        )
                        InspectorWorkspace(
                            activeTab = activeTab,
                            selectedTab = uiState.selectedInspectorTab,
                            heightMode = uiState.inspectorHeightMode,
                            domSearchQuery = uiState.domSearchQuery,
                            onSelectInspectorTab = { viewModel.selectInspectorTab(it) },
                            onCycleHeightMode = { viewModel.cycleInspectorHeightMode() },
                            onCloseInspector = { viewModel.setInspectorOpen(false) },
                            onDomSearchChanged = { viewModel.updateDomSearch(it) },
                            onRefreshDom = { viewModel.refreshDomTree(activeTab.id) },
                            onTogglePicker = { viewModel.toggleElementPicker() },
                            onToggleDomExpand = { viewModel.toggleDomNodeExpand(it) },
                            onSelectDomNode = { viewModel.selectDomNode(activeTab.id, it) },
                            onUpdateElementAttribute = { id, k, v, rm -> viewModel.updateElementAttribute(id, k, v, rm) },
                            onUpdateElementText = { id, t -> viewModel.updateElementText(id, t) },
                            onRefreshStyles = { viewModel.refreshCssForActiveNode(activeTab.id) },
                            onApplyCssEdit = { id, p, v -> viewModel.applyCssEdit(id, p, v) },
                            onRevertCssEdit = { id, p -> viewModel.revertCssEdit(id, p) },
                            onExecuteJs = { viewModel.executeConsoleExpression(it) },
                            onClearConsole = { viewModel.clearConsole() },
                            onClearNetwork = { viewModel.clearNetworkLogs() },
                            onRefreshPerf = { viewModel.refreshPerformance(activeTab.id) },
                            onSelectResponsivePreset = { viewModel.selectResponsivePreset(it) },
                            onApplyResponsiveCustom = { w, h -> viewModel.updateResponsiveCustomDimensions(w, h) },
                            onToggleResponsiveOrientation = { viewModel.toggleResponsiveOrientation() },
                            onUpdateResponsiveZoom = { viewModel.updateResponsiveZoom(it) },
                            onNotify = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
                            modifier = Modifier
                                .weight(uiState.inspectorHeightMode.fraction.coerceAtMost(0.65f))
                                .fillMaxHeight()
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        BrowserViewport(
                            activeTab = activeTab,
                            searchEngine = settings.searchEngine,
                            bookmarks = bookmarks,
                            getWebView = { viewModel.getOrCreateActiveWebView(it) },
                            onNavigateInput = { viewModel.navigateFromOmnibox(it) },
                            onNavigateUrl = { viewModel.navigateTabToUrl(activeTab.id, it) },
                            onSelectSearchEngine = { viewModel.setSearchEngine(it) },
                            onReloadTab = { viewModel.reloadOrStop() },
                            onOpenInspector = { viewModel.setInspectorOpen(true) },
                            onTogglePicker = { viewModel.toggleElementPicker() },
                            modifier = Modifier
                                .weight(if (uiState.isInspectorOpen) (1f - uiState.inspectorHeightMode.fraction) else 1f)
                                .fillMaxWidth()
                        )

                        if (uiState.isInspectorOpen) {
                            InspectorWorkspace(
                                activeTab = activeTab,
                                selectedTab = uiState.selectedInspectorTab,
                                heightMode = uiState.inspectorHeightMode,
                                domSearchQuery = uiState.domSearchQuery,
                                onSelectInspectorTab = { viewModel.selectInspectorTab(it) },
                                onCycleHeightMode = { viewModel.cycleInspectorHeightMode() },
                                onCloseInspector = { viewModel.setInspectorOpen(false) },
                                onDomSearchChanged = { viewModel.updateDomSearch(it) },
                                onRefreshDom = { viewModel.refreshDomTree(activeTab.id) },
                                onTogglePicker = { viewModel.toggleElementPicker() },
                                onToggleDomExpand = { viewModel.toggleDomNodeExpand(it) },
                                onSelectDomNode = { viewModel.selectDomNode(activeTab.id, it) },
                                onUpdateElementAttribute = { id, k, v, rm -> viewModel.updateElementAttribute(id, k, v, rm) },
                                onUpdateElementText = { id, t -> viewModel.updateElementText(id, t) },
                                onRefreshStyles = { viewModel.refreshCssForActiveNode(activeTab.id) },
                                onApplyCssEdit = { id, p, v -> viewModel.applyCssEdit(id, p, v) },
                                onRevertCssEdit = { id, p -> viewModel.revertCssEdit(id, p) },
                                onExecuteJs = { viewModel.executeConsoleExpression(it) },
                                onClearConsole = { viewModel.clearConsole() },
                                onClearNetwork = { viewModel.clearNetworkLogs() },
                                onRefreshPerf = { viewModel.refreshPerformance(activeTab.id) },
                                onSelectResponsivePreset = { viewModel.selectResponsivePreset(it) },
                                onApplyResponsiveCustom = { w, h -> viewModel.updateResponsiveCustomDimensions(w, h) },
                                onToggleResponsiveOrientation = { viewModel.toggleResponsiveOrientation() },
                                onUpdateResponsiveZoom = { viewModel.updateResponsiveZoom(it) },
                                onNotify = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
                                modifier = Modifier
                                    .weight(uiState.inspectorHeightMode.fraction)
                                    .fillMaxWidth()
                                    .let { mod ->
                                        if (uiState.isFullscreenBrowsing) mod.navigationBarsPadding() else mod
                                    }
                            )
                        }
                    }
                }
            }

            if (!uiState.isFullscreenBrowsing && !uiState.isInspectorOpen) {
                BrowserBottomNavBar(
                    canGoBack = activeTab.canGoBack,
                    canGoForward = activeTab.canGoForward,
                    isHomePage = activeTab.isHomePage,
                    isInspectorOpen = uiState.isInspectorOpen,
                    isPrivate = activeTab.isPrivate,
                    onBack = { viewModel.goBack() },
                    onForward = { viewModel.goForward() },
                    onHome = { viewModel.navigateTabToUrl(activeTab.id, NavigationController.HOME_URL) },
                    onToggleInspector = { viewModel.toggleInspector() },
                    onOpenTabs = { viewModel.openOverlay(ActiveOverlayScreen.TABS) }
                )
            }
        }

        // Fullscreen floating exit button
        if (uiState.isFullscreenBrowsing) {
            IconButton(
                onClick = { viewModel.toggleFullscreenBrowsing() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CharcoalSurface.copy(alpha = 0.85f))
            ) {
                Icon(
                    imageVector = Icons.Default.FullscreenExit,
                    contentDescription = stringResource(R.string.action_exit_fullscreen),
                    tint = InkPrimary
                )
            }
        }

        // HTML5 Fullscreen Video View
        uiState.htmlCustomView?.let { customView ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable(enabled = false, onClick = {})
            ) {
                AndroidView(factory = { customView }, modifier = Modifier.fillMaxSize())
            }
        }

        // Fullscreen Overlays (Tabs, Bookmarks, History, Downloads, Settings, Permissions, Guide)
        AnimatedVisibility(
            visible = uiState.activeOverlay != ActiveOverlayScreen.NONE,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            when (uiState.activeOverlay) {
                ActiveOverlayScreen.TABS -> TabSwitcherOverlay(
                    tabState = uiState.tabState,
                    onSelectTab = { viewModel.selectTab(it) },
                    onCloseTab = { viewModel.closeTab(it) },
                    onNewTab = { viewModel.createNewTab(isPrivate = false) },
                    onNewPrivateTab = { viewModel.createNewTab(isPrivate = true) },
                    onCloseAllPrivate = { viewModel.closeAllPrivateTabs() },
                    onCloseOverlay = { viewModel.closeOverlay() }
                )
                ActiveOverlayScreen.BOOKMARKS -> BookmarksOverlay(
                    bookmarks = bookmarks,
                    onOpenUrl = { viewModel.navigateTabToUrl(activeTab.id, it) },
                    onDelete = { viewModel.deleteBookmark(it) },
                    onClose = { viewModel.closeOverlay() }
                )
                ActiveOverlayScreen.HISTORY -> HistoryOverlay(
                    history = history,
                    onOpenUrl = { viewModel.navigateTabToUrl(activeTab.id, it) },
                    onDeleteItem = { viewModel.deleteHistoryItem(it) },
                    onClearAll = { viewModel.clearHistory() },
                    onClose = { viewModel.closeOverlay() }
                )
                ActiveOverlayScreen.DOWNLOADS -> DownloadsOverlay(
                    downloads = downloads,
                    onDelete = { viewModel.deleteDownload(it) },
                    onClearAll = { viewModel.clearDownloads() },
                    onClose = { viewModel.closeOverlay() }
                )
                ActiveOverlayScreen.SITE_PERMISSIONS -> SitePermissionsOverlay(
                    permissions = sitePermissions,
                    onRevoke = { origin, type -> viewModel.revokeSitePermission(origin, type) },
                    onClearAll = { viewModel.clearAllSitePermissions() },
                    onClose = { viewModel.closeOverlay() }
                )
                ActiveOverlayScreen.SETTINGS -> SettingsOverlay(
                    settings = settings,
                    isCheckingForUpdates = uiState.isCheckingForUpdates,
                    lastUpdateStatusMessage = uiState.lastUpdateStatusMessage,
                    onSelectSearchEngine = { viewModel.setSearchEngine(it) },
                    onToggleJavascript = { viewModel.setJavascriptEnabled(it) },
                    onToggleDefaultDesktop = { viewModel.setDefaultDesktopMode(it) },
                    onToggleBlockThirdPartyCookies = { viewModel.setBlockThirdPartyCookies(it) },
                    onToggleClearPrivateOnClose = { viewModel.setClearPrivateOnClose(it) },
                    onToggleAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                    onUpdateGithubRepo = { viewModel.setGithubRepo(it) },
                    onCheckForUpdates = { viewModel.checkForUpdatesManually(it) },
                    onClearBrowsingData = { h, c, ca, ws -> viewModel.clearBrowsingData(h, c, ca, ws) },
                    onClose = { viewModel.closeOverlay() }
                )
                ActiveOverlayScreen.INSPECTOR_GUIDE -> InspectorGuideOverlay(
                    onClose = { viewModel.closeOverlay() }
                )
                ActiveOverlayScreen.NONE -> Unit
            }
        }

        // Overflow Menu Bottom Sheet
        if (uiState.isMenuOpen) {
            val isBookmarked = bookmarks.any { it.url == activeTab.url }
            BrowserOverflowMenuSheet(
                activeTab = activeTab,
                isBookmarked = isBookmarked,
                isInspectorOpen = uiState.isInspectorOpen,
                onDismiss = { viewModel.setMenuOpen(false) },
                onNewTab = { viewModel.createNewTab(isPrivate = false) },
                onNewPrivateTab = { viewModel.createNewTab(isPrivate = true) },
                onToggleBookmark = { viewModel.toggleBookmarkForActiveTab() },
                onSharePage = {
                    if (activeTab.isHomePage) {
                        Toast.makeText(context, "Open a webpage to share it", Toast.LENGTH_SHORT).show()
                    } else {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
                            putExtra(Intent.EXTRA_TEXT, activeTab.url)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share page"))
                    }
                },
                onFindInPage = { viewModel.openFindInPage() },
                onToggleDesktopMode = { viewModel.toggleDesktopMode() },
                onToggleFullscreen = { viewModel.toggleFullscreenBrowsing() },
                onToggleInspector = { viewModel.toggleInspector() },
                onOpenOverlay = { viewModel.openOverlay(it) }
            )
        }

        // Security & Permission Dialogs
        uiState.pendingSslError?.let { prompt ->
            SslErrorWarningDialog(
                prompt = prompt,
                onGoBackSafe = { viewModel.handleSslDecision(proceedUnsafe = false) },
                onProceedUnsafe = { viewModel.handleSslDecision(proceedUnsafe = true) }
            )
        }

        uiState.pendingSitePermission?.let { req ->
            SitePermissionPromptDialog(
                request = req,
                onAllow = { viewModel.handleSitePermissionDecision(allow = true) },
                onDeny = { viewModel.handleSitePermissionDecision(allow = false) }
            )
        }

        uiState.pendingExternalUrl?.let { extUrl ->
            ExternalSchemePromptDialog(
                url = extUrl,
                onOpen = { viewModel.confirmExternalUrl(open = true) },
                onCancel = { viewModel.confirmExternalUrl(open = false) }
            )
        }

        uiState.pendingUpdateRelease?.let { release ->
            AppUpdateAvailableDialog(
                release = release,
                onUpdateNow = { downloadApk -> viewModel.openUpdateRelease(downloadApk) },
                onSkipVersion = { viewModel.skipUpdateVersion() },
                onDismiss = { viewModel.dismissUpdateDialog() }
            )
        }
    }
}
