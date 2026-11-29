package com.example.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.browser.engine.BrowserEngine
import com.example.browser.engine.BrowserEngineListener
import com.example.browser.engine.BrowserTab
import com.example.browser.engine.DownloadRequestInfo
import com.example.browser.engine.NavigationController
import com.example.browser.engine.PageSecurityState
import com.example.browser.engine.SitePermissionRequest
import com.example.browser.engine.SslErrorPrompt
import com.example.browser.engine.TabManager
import com.example.browser.engine.TabManagerState
import com.example.data.AppReleaseInfo
import com.example.data.AppUpdateChecker
import com.example.data.BookmarkEntity
import com.example.data.BrowserDatabase
import com.example.data.BrowserSettings
import com.example.data.BrowserStorage
import com.example.data.DownloadEntity
import com.example.data.HistoryEntity
import com.example.data.SearchEngine
import com.example.data.SettingsManager
import com.example.data.SitePermissionEntity
import com.example.data.UpdateCheckResult
import com.example.inspector.engine.ConsoleLogEntry
import com.example.inspector.engine.ConsoleLogLevel
import com.example.inspector.engine.InspectionBridgeCallbacks
import com.example.inspector.engine.InspectionEngine
import com.example.inspector.engine.InspectorTab
import com.example.inspector.engine.JavaScriptConsole
import com.example.inspector.engine.NetworkRequestEntry
import com.example.inspector.engine.ResponsivePreset
import com.example.inspector.engine.TabInspectionContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ActiveOverlayScreen {
    NONE,
    TABS,
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    SETTINGS,
    SITE_PERMISSIONS,
    INSPECTOR_GUIDE
}

enum class InspectorHeightMode(val fraction: Float, val label: String) {
    COMPACT(0.46f, "Split"),
    EXPANDED(0.68f, "Tall"),
    FULL(0.90f, "Max")
}

data class FindInPageState(
    val isVisible: Boolean = false,
    val query: String = "",
    val activeOrdinal: Int = 0,
    val totalMatches: Int = 0
)

data class BrowserUiState(
    val tabState: TabManagerState = TabManagerState(),
    val isInspectorOpen: Boolean = false,
    val selectedInspectorTab: InspectorTab = InspectorTab.ELEMENTS,
    val inspectorHeightMode: InspectorHeightMode = InspectorHeightMode.COMPACT,
    val isFullscreenBrowsing: Boolean = false,
    val findInPage: FindInPageState = FindInPageState(),
    val activeOverlay: ActiveOverlayScreen = ActiveOverlayScreen.NONE,
    val isMenuOpen: Boolean = false,
    val pendingSslError: SslErrorPrompt? = null,
    val pendingSitePermission: SitePermissionRequest? = null,
    val pendingExternalUrl: String? = null,
    val domSearchQuery: String = "",
    val htmlCustomView: View? = null,
    val pendingUpdateRelease: AppReleaseInfo? = null,
    val isCheckingForUpdates: Boolean = false,
    val lastUpdateStatusMessage: String? = null
) {
    val activeTab: BrowserTab?
        get() = tabState.activeTab
}

sealed class BrowserEvent {
    data class Toast(val message: String) : BrowserEvent()
    data class RequestAndroidPermissions(val permissions: List<String>) : BrowserEvent()
    data class OpenExternalIntent(val url: String) : BrowserEvent()
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val database: BrowserDatabase by lazy { BrowserDatabase.getInstance(application) }
    val storage: BrowserStorage by lazy { BrowserStorage(database) }
    val settingsManager = SettingsManager(application)
    val inspectionEngine = InspectionEngine()
    private val tabManager = TabManager()

    private val _uiState = MutableStateFlow(BrowserUiState(tabState = tabManager.currentState()))
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<BrowserEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<BrowserEvent> = _events.asSharedFlow()

    val settings: StateFlow<BrowserSettings> = settingsManager.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BrowserSettings()
    )

    val bookmarks: StateFlow<List<BookmarkEntity>> = storage.bookmarks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val history: StateFlow<List<HistoryEntity>> = storage.history.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val downloads: StateFlow<List<DownloadEntity>> = storage.downloads.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val sitePermissions: StateFlow<List<SitePermissionEntity>> = storage.sitePermissions.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var pendingRuntimePermissionSiteRequest: SitePermissionRequest? = null

    private val bridgeCallbacks = object : InspectionBridgeCallbacks {
        override fun onInspectorReady(tabId: String) {
            updateTabInspection(tabId) { it.copy(isInstrumented = true) }
            val state = _uiState.value
            if (state.isInspectorOpen && state.activeTab?.id == tabId) {
                refreshActiveInspectionData()
            }
        }

        override fun onConsoleLog(tabId: String, entry: ConsoleLogEntry) {
            updateTabInspection(tabId) { ctx ->
                val updated = (ctx.consoleLogs + entry).takeLast(JavaScriptConsole.MAX_LOGS_PER_TAB)
                ctx.copy(consoleLogs = updated)
            }
        }

        override fun onNetworkEvent(tabId: String, entry: NetworkRequestEntry) {
            updateTabInspection(tabId) { ctx ->
                ctx.copy(
                    networkRequests = inspectionEngine.networkMonitor.mergeNetworkEntry(
                        ctx.networkRequests,
                        entry
                    )
                )
            }
        }

        override fun onElementPicked(tabId: String, nodeId: String) {
            updateTabInspection(tabId) { it.copy(isElementPickerActive = false) }
            selectDomNode(tabId, nodeId)
            _uiState.update { it.copy(isInspectorOpen = true) }
        }

        override fun onDomMutated(tabId: String) {
            updateTabInspection(tabId) { it.copy(domVersion = it.domVersion + 1) }
            val state = _uiState.value
            if (state.isInspectorOpen &&
                state.activeTab?.id == tabId &&
                state.selectedInspectorTab == InspectorTab.ELEMENTS
            ) {
                refreshDomTree(tabId)
            }
        }
    }

    private val engineListener = object : BrowserEngineListener {
        override fun onPageStarted(tabId: String, url: String) {
            val updated = tabManager.updateTab(tabId) { tab ->
                val resetInspection = tab.inspection.copy(
                    isInstrumented = false,
                    domNodes = emptyList(),
                    expandedNodeIds = emptySet(),
                    selectedElement = null,
                    cssInspection = null,
                    isElementPickerActive = false,
                    networkRequests = emptyList(),
                    lastErrorMessage = null
                )
                tab.copy(
                    url = url,
                    isLoading = true,
                    progress = 10,
                    hasCrashed = false,
                    errorBanner = null,
                    securityState = NavigationController.classifySecurityState(url, false),
                    inspection = resetInspection
                )
            }
            _uiState.update { it.copy(tabState = updated) }
        }

        override fun onPageFinished(
            tabId: String,
            url: String,
            title: String,
            canGoBack: Boolean,
            canGoForward: Boolean
        ) {
            var isPrivateTab = false
            val updated = tabManager.updateTab(tabId) { tab ->
                isPrivateTab = tab.isPrivate
                tab.copy(
                    url = url,
                    title = title.ifBlank { NavigationController.extractDisplayHost(url).ifBlank { url } },
                    isLoading = false,
                    progress = 100,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward,
                    securityState = NavigationController.classifySecurityState(
                        url,
                        tab.securityState == PageSecurityState.SSL_ERROR
                    )
                )
            }
            _uiState.update { it.copy(tabState = updated) }

            if (!isPrivateTab && url.startsWith("http")) {
                viewModelScope.launch {
                    storage.recordHistory(title.ifBlank { url }, url)
                }
            }

            // Re-apply responsive viewport state if active on this tab
            val tab = updated.tabs.firstOrNull { it.id == tabId }
            val wv = browserEngine.getWebView(tabId)
            if (tab != null && wv != null && tab.inspection.responsive.isEmulating) {
                inspectionEngine.responsivePreview.applyViewportToWebView(wv, tab.inspection.responsive)
            }

            if (_uiState.value.isInspectorOpen && _uiState.value.activeTab?.id == tabId) {
                refreshActiveInspectionData()
            } else if (wv != null && url.startsWith("http")) {
                inspectionEngine.performanceAnalyzer.collectSnapshot(wv) { snapshot ->
                    updateTabInspection(tabId) { it.copy(performance = snapshot) }
                }
            }
        }

        override fun onProgressChanged(tabId: String, progress: Int) {
            val updated = tabManager.updateTab(tabId) { tab ->
                tab.copy(progress = progress, isLoading = progress in 1..99)
            }
            _uiState.update { it.copy(tabState = updated) }
        }

        override fun onTitleChanged(tabId: String, title: String) {
            val updated = tabManager.updateTab(tabId) { it.copy(title = title) }
            _uiState.update { it.copy(tabState = updated) }
        }

        override fun onMainFrameError(tabId: String, url: String, errorCode: Int, description: String) {
            val updated = tabManager.updateTab(tabId) {
                it.copy(
                    isLoading = false,
                    errorBanner = "Unable to load ${NavigationController.extractDisplayHost(url)}: $description"
                )
            }
            _uiState.update { it.copy(tabState = updated) }
        }

        override fun onSslError(prompt: SslErrorPrompt) {
            val updated = tabManager.updateTab(prompt.tabId) {
                it.copy(securityState = PageSecurityState.SSL_ERROR)
            }
            _uiState.update { it.copy(tabState = updated, pendingSslError = prompt) }
        }

        override fun onSitePermissionRequested(request: SitePermissionRequest) {
            viewModelScope.launch {
                val origin = NavigationController.extractOrigin(request.origin)
                val saved = storage.getSitePermission(origin, request.displayLabel)
                if (saved != null && !saved.granted) {
                    denySitePermissionInternal(request)
                    return@launch
                }
                _uiState.update { it.copy(pendingSitePermission = request) }
            }
        }

        override fun onDownloadRequested(info: DownloadRequestInfo) {
            startDownload(info)
        }

        override fun onExternalSchemeRequested(tabId: String, url: String) {
            _uiState.update { it.copy(pendingExternalUrl = url) }
        }

        override fun onPassiveNetworkObserved(tabId: String, entry: NetworkRequestEntry) {
            updateTabInspection(tabId) { ctx ->
                ctx.copy(
                    networkRequests = inspectionEngine.networkMonitor.mergeNetworkEntry(
                        ctx.networkRequests,
                        entry
                    )
                )
            }
        }

        override fun onChromeConsoleFallback(tabId: String, entry: ConsoleLogEntry) {
            updateTabInspection(tabId) { ctx ->
                // Avoid duplicate entry if our JS hook already posted the exact same message moments ago
                val recentDup = ctx.consoleLogs.takeLast(6).any {
                    it.message == entry.message &&
                        it.level == entry.level &&
                        kotlin.math.abs(it.timestamp - entry.timestamp) < 1200L
                }
                if (recentDup) {
                    ctx
                } else {
                    ctx.copy(
                        consoleLogs = (ctx.consoleLogs + entry).takeLast(JavaScriptConsole.MAX_LOGS_PER_TAB)
                    )
                }
            }
        }

        override fun onFindMatchesUpdated(tabId: String, activeOrdinal: Int, totalMatches: Int) {
            if (_uiState.value.activeTab?.id == tabId) {
                _uiState.update {
                    it.copy(
                        findInPage = it.findInPage.copy(
                            activeOrdinal = if (totalMatches > 0) activeOrdinal + 1 else 0,
                            totalMatches = totalMatches
                        )
                    )
                }
            }
        }

        override fun onRenderProcessCrashed(tabId: String, didCrash: Boolean) {
            val updated = tabManager.updateTab(tabId) {
                it.copy(
                    isLoading = false,
                    hasCrashed = true,
                    errorBanner = if (didCrash) {
                        "Web rendering process crashed. Reload to recover safely."
                    } else {
                        "Web tab was reclaimed by the system due to low memory."
                    }
                )
            }
            _uiState.update { it.copy(tabState = updated) }
        }

        override fun onCustomViewChanged(view: View?, callback: WebChromeClient.CustomViewCallback?) {
            customViewCallback = callback
            _uiState.update { it.copy(htmlCustomView = view) }
        }
    }

    val browserEngine: BrowserEngine = BrowserEngine(
        appContext = application.applicationContext,
        inspectionEngine = inspectionEngine,
        bridgeCallbacks = bridgeCallbacks,
        listener = engineListener
    )

    init {
        viewModelScope.launch {
            settings.collect { loaded ->
                _uiState.update {
                    if (it.selectedInspectorTab.index != loaded.lastInspectorTabIndex) {
                        it.copy(selectedInspectorTab = InspectorTab.fromIndex(loaded.lastInspectorTabIndex))
                    } else {
                        it
                    }
                }
            }
        }
        viewModelScope.launch {
            delay(600)
            val initialSettings = settingsManager.settings.first()
            if (initialSettings.autoCheckUpdates && initialSettings.githubRepo.isNotBlank()) {
                checkForUpdatesInternal(
                    repoInput = initialSettings.githubRepo,
                    skippedTag = initialSettings.skippedUpdateTag,
                    manual = false
                )
            }
        }
    }

    fun getOrCreateActiveWebView(tab: BrowserTab): WebView =
        browserEngine.getOrCreateWebView(tab, settings.value)

    // --- Navigation & Tabs ---

    fun navigateFromOmnibox(rawInput: String) {
        val active = _uiState.value.activeTab ?: return
        val resolved = NavigationController.resolveInputToUrl(rawInput, settings.value.searchEngine)
        navigateTabToUrl(active.id, resolved)
    }

    fun navigateTabToUrl(tabId: String, url: String) {
        if (!NavigationController.isAllowedWebNavigation(url)) {
            emitToast("Blocked unsupported URL scheme")
            return
        }
        val updated = tabManager.updateTab(tabId) { tab ->
            tab.copy(
                url = url,
                title = if (url == NavigationController.HOME_URL) {
                    if (tab.isPrivate) "Private Tab" else "Start Page"
                } else {
                    NavigationController.extractDisplayHost(url).ifBlank { url }
                },
                isLoading = url != NavigationController.HOME_URL,
                hasCrashed = false,
                errorBanner = null,
                securityState = NavigationController.classifySecurityState(url, false)
            )
        }
        _uiState.update {
            it.copy(
                tabState = updated,
                activeOverlay = ActiveOverlayScreen.NONE,
                isMenuOpen = false
            )
        }
        val tab = updated.tabs.firstOrNull { it.id == tabId } ?: return
        if (url != NavigationController.HOME_URL) {
            val wv = browserEngine.getOrCreateWebView(tab, settings.value)
            wv.loadUrl(url)
        } else {
            browserEngine.loadUrl(tabId, NavigationController.HOME_URL)
        }
    }

    fun createNewTab(url: String = NavigationController.HOME_URL, isPrivate: Boolean = false) {
        val (newTab, updated) = tabManager.createTab(
            url = url,
            isPrivate = isPrivate,
            defaultDesktopMode = settings.value.defaultDesktopMode
        )
        _uiState.update {
            it.copy(
                tabState = updated,
                activeOverlay = ActiveOverlayScreen.NONE,
                isMenuOpen = false
            )
        }
        if (url != NavigationController.HOME_URL) {
            browserEngine.getOrCreateWebView(newTab, settings.value)
        }
    }

    fun selectTab(tabId: String) {
        val updated = tabManager.selectTab(tabId)
        _uiState.update {
            it.copy(
                tabState = updated,
                activeOverlay = ActiveOverlayScreen.NONE,
                findInPage = FindInPageState()
            )
        }
        browserEngine.resumeActive(tabId)
        if (_uiState.value.isInspectorOpen) {
            refreshActiveInspectionData()
        }
    }

    fun closeTab(tabId: String) {
        val closing = _uiState.value.tabState.tabs.firstOrNull { it.id == tabId }
        browserEngine.destroyWebView(tabId, isPrivate = closing?.isPrivate ?: false)
        val (wasLastPrivate, updated) = tabManager.closeTab(tabId)
        _uiState.update { it.copy(tabState = updated) }
        if (wasLastPrivate && settings.value.clearPrivateDataOnClose) {
            viewModelScope.launch {
                storage.clearCookies()
                storage.clearWebStorage()
                emitToast("Private session cleared")
            }
        }
    }

    fun closeAllPrivateTabs() {
        val (closedIds, updated) = tabManager.closeAllPrivateTabs()
        closedIds.forEach { browserEngine.destroyWebView(it, isPrivate = true) }
        _uiState.update { it.copy(tabState = updated) }
        if (closedIds.isNotEmpty()) {
            viewModelScope.launch {
                storage.clearCookies()
                storage.clearWebStorage()
                emitToast("Closed ${closedIds.size} private tab(s) & cleared session data")
            }
        }
    }

    fun goBack(): Boolean {
        val state = _uiState.value
        if (state.htmlCustomView != null) {
            exitHtmlCustomView()
            return true
        }
        if (state.activeOverlay != ActiveOverlayScreen.NONE) {
            closeOverlay()
            return true
        }
        if (state.isMenuOpen) {
            setMenuOpen(false)
            return true
        }
        if (state.findInPage.isVisible) {
            closeFindInPage()
            return true
        }
        val active = state.activeTab ?: return false
        if (!active.isHomePage && browserEngine.goBack(active.id)) {
            return true
        }
        if (!active.isHomePage) {
            navigateTabToUrl(active.id, NavigationController.HOME_URL)
            return true
        }
        if (state.isInspectorOpen) {
            setInspectorOpen(false)
            return true
        }
        return false
    }

    fun goForward() {
        val active = _uiState.value.activeTab ?: return
        browserEngine.goForward(active.id)
    }

    fun reloadOrStop() {
        val active = _uiState.value.activeTab ?: return
        if (active.isHomePage) return
        if (active.isLoading) {
            browserEngine.stopLoading(active.id)
            val updated = tabManager.updateTab(active.id) { it.copy(isLoading = false) }
            _uiState.update { it.copy(tabState = updated) }
        } else if (active.hasCrashed) {
            navigateTabToUrl(active.id, active.url)
        } else {
            browserEngine.reload(active.id)
        }
    }

    fun toggleDesktopMode() {
        val active = _uiState.value.activeTab ?: return
        val next = !active.isDesktopMode
        val updated = tabManager.updateTab(active.id) { it.copy(isDesktopMode = next) }
        _uiState.update { it.copy(tabState = updated, isMenuOpen = false) }
        browserEngine.setDesktopMode(active.id, next)
        emitToast(if (next) "Desktop site enabled" else "Mobile site restored")
    }

    fun toggleFullscreenBrowsing() {
        _uiState.update {
            it.copy(
                isFullscreenBrowsing = !it.isFullscreenBrowsing,
                isMenuOpen = false
            )
        }
    }

    fun exitHtmlCustomView() {
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        _uiState.update { it.copy(htmlCustomView = null) }
    }

    // --- Find in Page ---

    fun openFindInPage() {
        _uiState.update {
            it.copy(
                findInPage = it.findInPage.copy(isVisible = true),
                isMenuOpen = false
            )
        }
    }

    fun updateFindQuery(query: String) {
        val active = _uiState.value.activeTab ?: return
        _uiState.update { it.copy(findInPage = it.findInPage.copy(query = query)) }
        browserEngine.findInPage(active.id, query)
    }

    fun findNextMatch(forward: Boolean) {
        val active = _uiState.value.activeTab ?: return
        browserEngine.findNext(active.id, forward)
    }

    fun closeFindInPage() {
        val active = _uiState.value.activeTab
        if (active != null) browserEngine.clearFindMatches(active.id)
        _uiState.update { it.copy(findInPage = FindInPageState()) }
    }

    // --- Bookmarks, History, Downloads, Settings ---

    fun toggleBookmarkForActiveTab() {
        val active = _uiState.value.activeTab ?: return
        if (active.isHomePage) {
            emitToast("Open a webpage to bookmark it")
            return
        }
        viewModelScope.launch {
            val added = storage.toggleBookmark(active.title, active.url)
            emitToast(if (added) "Bookmark saved" else "Bookmark removed")
        }
    }

    fun deleteBookmark(id: Long) = viewModelScope.launch { storage.deleteBookmark(id) }
    fun deleteHistoryItem(id: Long) = viewModelScope.launch { storage.deleteHistoryItem(id) }
    fun clearHistory() = viewModelScope.launch {
        storage.clearHistory()
        emitToast("Browsing history cleared")
    }

    fun deleteDownload(id: Long) = viewModelScope.launch { storage.deleteDownload(id) }
    fun clearDownloads() = viewModelScope.launch { storage.clearDownloads() }

    private fun startDownload(info: DownloadRequestInfo) {
        if (!NavigationController.isSafeDownloadUrl(info.url)) {
            emitToast("Blocked unsafe download URL")
            return
        }
        val fileName = NavigationController.sanitizeFileName(
            rawName = info.contentDisposition?.substringAfter("filename=", "")?.trim('"', ' '),
            fallbackUrl = info.url,
            mimeType = info.mimeType
        )
        viewModelScope.launch {
            try {
                val dm = getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val req = DownloadManager.Request(info.url.toUri()).apply {
                    setTitle(fileName)
                    setDescription("Downloading via Prism Browser")
                    if (!info.mimeType.isNullOrBlank()) setMimeType(info.mimeType)
                    val cookies = runCatching { CookieManager.getInstance().getCookie(info.url) }.getOrNull()
                    if (!cookies.isNullOrBlank()) addRequestHeader("Cookie", cookies)
                    addRequestHeader("User-Agent", info.userAgent)
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
                val dmId = dm.enqueue(req)
                storage.recordDownload(
                    DownloadEntity(
                        fileName = fileName,
                        url = info.url,
                        mimeType = info.mimeType ?: "application/octet-stream",
                        sizeBytes = info.contentLength,
                        downloadManagerId = dmId,
                        status = "Downloading"
                    )
                )
                emitToast("Downloading $fileName")
            } catch (e: Exception) {
                emitToast("Download failed: ${e.message ?: "Unable to start"}")
            }
        }
    }

    fun clearBrowsingData(
        clearHistory: Boolean,
        clearCookies: Boolean,
        clearCache: Boolean,
        clearWebStorage: Boolean
    ) {
        viewModelScope.launch {
            if (clearHistory) storage.clearHistory()
            if (clearCookies) storage.clearCookies()
            if (clearCache) storage.clearCache(browserEngine.getAllWebViews())
            if (clearWebStorage) storage.clearWebStorage()
            emitToast("Selected browsing data cleared")
        }
    }

    fun setSearchEngine(engine: SearchEngine) = viewModelScope.launch {
        settingsManager.setSearchEngine(engine)
    }

    fun setJavascriptEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsManager.setJavascriptEnabled(enabled)
        _uiState.value.tabState.tabs.forEach { tab ->
            browserEngine.getWebView(tab.id)?.let { wv ->
                browserEngine.applySettings(wv, tab, settings.value.copy(javascriptEnabled = enabled))
            }
        }
    }

    fun setDefaultDesktopMode(enabled: Boolean) = viewModelScope.launch {
        settingsManager.setDefaultDesktopMode(enabled)
    }

    fun setBlockThirdPartyCookies(blocked: Boolean) = viewModelScope.launch {
        settingsManager.setBlockThirdPartyCookies(blocked)
        _uiState.value.tabState.tabs.forEach { tab ->
            browserEngine.getWebView(tab.id)?.let { wv ->
                browserEngine.applySettings(wv, tab, settings.value.copy(blockThirdPartyCookies = blocked))
            }
        }
    }

    fun setClearPrivateOnClose(enabled: Boolean) = viewModelScope.launch {
        settingsManager.setClearPrivateDataOnClose(enabled)
    }

    fun setGithubRepo(repo: String) = viewModelScope.launch {
        settingsManager.setGithubRepo(repo)
        _uiState.update { it.copy(lastUpdateStatusMessage = null) }
    }

    fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch {
        settingsManager.setAutoCheckUpdates(enabled)
    }

    fun checkForUpdatesManually(repoOverride: String? = null) = viewModelScope.launch {
        val currentSettings = settingsManager.settings.first()
        val targetRepo = (repoOverride ?: currentSettings.githubRepo).trim()
        if (repoOverride != null && targetRepo != currentSettings.githubRepo) {
            settingsManager.setGithubRepo(targetRepo)
        }
        checkForUpdatesInternal(
            repoInput = targetRepo,
            skippedTag = "",
            manual = true
        )
    }

    private suspend fun checkForUpdatesInternal(
        repoInput: String,
        skippedTag: String,
        manual: Boolean
    ) {
        if (manual) {
            _uiState.update { it.copy(isCheckingForUpdates = true, lastUpdateStatusMessage = null) }
        }
        when (val result = AppUpdateChecker.checkLatestRelease(repoInput, BuildConfig.VERSION_NAME)) {
            is UpdateCheckResult.UpdateAvailable -> {
                if (!manual && result.release.tagName == skippedTag) {
                    _uiState.update { it.copy(isCheckingForUpdates = false) }
                } else {
                    _uiState.update {
                        it.copy(
                            isCheckingForUpdates = false,
                            pendingUpdateRelease = result.release,
                            lastUpdateStatusMessage = "Update available: ${result.release.tagName}"
                        )
                    }
                }
            }
            is UpdateCheckResult.UpToDate -> {
                val msg = if (result.latestTag != null) {
                    "Up to date (installed v${result.currentVersion}, latest ${result.latestTag})"
                } else {
                    "No published releases found yet (installed v${result.currentVersion})"
                }
                _uiState.update {
                    it.copy(
                        isCheckingForUpdates = false,
                        lastUpdateStatusMessage = msg
                    )
                }
                if (manual) emitToast(msg)
            }
            is UpdateCheckResult.RepoNotConfigured -> {
                val msg = "Enter a GitHub repository (owner/repo) to check releases"
                _uiState.update {
                    it.copy(
                        isCheckingForUpdates = false,
                        lastUpdateStatusMessage = msg
                    )
                }
                if (manual) emitToast(msg)
            }
            is UpdateCheckResult.Error -> {
                _uiState.update {
                    it.copy(
                        isCheckingForUpdates = false,
                        lastUpdateStatusMessage = result.message
                    )
                }
                if (manual) emitToast("Update check failed: ${result.message}")
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(pendingUpdateRelease = null) }
    }

    fun skipUpdateVersion() {
        val release = _uiState.value.pendingUpdateRelease ?: return
        _uiState.update { it.copy(pendingUpdateRelease = null) }
        viewModelScope.launch {
            settingsManager.setSkippedUpdateTag(release.tagName)
            emitToast("Skipped ${release.tagName}. You can still update from Settings.")
        }
    }

    fun openUpdateRelease(downloadApk: Boolean) {
        val release = _uiState.value.pendingUpdateRelease ?: return
        _uiState.update { it.copy(pendingUpdateRelease = null) }
        val activeTabId = _uiState.value.activeTab?.id ?: "tab-default"
        val apkUrl = release.apkDownloadUrl
        if (downloadApk && !apkUrl.isNullOrBlank()) {
            startDownload(
                DownloadRequestInfo(
                    tabId = activeTabId,
                    url = apkUrl,
                    userAgent = "PrismBrowser/${BuildConfig.VERSION_NAME}",
                    contentDisposition = "attachment; filename=\"${release.apkFileName ?: "prism-browser-${release.versionName}.apk"}\"",
                    mimeType = "application/vnd.android.package-archive",
                    contentLength = release.apkSizeBytes ?: -1L
                )
            )
        } else {
            createNewTab(url = release.htmlUrl, isPrivate = false)
        }
    }

    fun revokeSitePermission(origin: String, permissionType: String) = viewModelScope.launch {
        storage.revokeSitePermission(origin, permissionType)
        emitToast("Permission revoked for $origin")
    }

    fun clearAllSitePermissions() = viewModelScope.launch {
        storage.clearAllSitePermissions()
        emitToast("All saved site permissions cleared")
    }

    // --- Security & Permission Dialog Handlers ---

    fun handleSslDecision(proceedUnsafe: Boolean) {
        val prompt = _uiState.value.pendingSslError ?: return
        _uiState.update { it.copy(pendingSslError = null) }
        if (proceedUnsafe) {
            prompt.handler.proceed()
        } else {
            prompt.handler.cancel()
        }
    }

    fun handleSitePermissionDecision(allow: Boolean) {
        val req = _uiState.value.pendingSitePermission ?: return
        _uiState.update { it.copy(pendingSitePermission = null) }
        val origin = NavigationController.extractOrigin(req.origin)

        viewModelScope.launch {
            storage.saveSitePermission(origin, req.displayLabel, allow)
        }

        if (!allow) {
            denySitePermissionInternal(req)
            return
        }

        val androidPerms = when (req) {
            is SitePermissionRequest.WebResourcePermission -> req.androidPermissions
            is SitePermissionRequest.GeolocationPermission -> listOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }

        if (androidPerms.isNotEmpty()) {
            pendingRuntimePermissionSiteRequest = req
            _events.tryEmit(BrowserEvent.RequestAndroidPermissions(androidPerms))
        } else {
            grantSitePermissionInternal(req)
        }
    }

    fun onAndroidRuntimePermissionsResult(results: Map<String, Boolean>) {
        val req = pendingRuntimePermissionSiteRequest ?: return
        pendingRuntimePermissionSiteRequest = null
        val anyGranted = results.values.any { it }
        if (anyGranted) {
            grantSitePermissionInternal(req)
        } else {
            denySitePermissionInternal(req)
            emitToast("Android system permission denied")
        }
    }

    private fun grantSitePermissionInternal(req: SitePermissionRequest) {
        when (req) {
            is SitePermissionRequest.WebResourcePermission -> {
                runCatching { req.request.grant(req.requestedResources.toTypedArray()) }
            }
            is SitePermissionRequest.GeolocationPermission -> {
                runCatching { req.callback.invoke(req.origin, true, false) }
            }
        }
    }

    private fun denySitePermissionInternal(req: SitePermissionRequest) {
        when (req) {
            is SitePermissionRequest.WebResourcePermission -> runCatching { req.request.deny() }
            is SitePermissionRequest.GeolocationPermission -> runCatching { req.callback.invoke(req.origin, false, false) }
        }
    }

    fun confirmExternalUrl(open: Boolean) {
        val url = _uiState.value.pendingExternalUrl ?: return
        _uiState.update { it.copy(pendingExternalUrl = null) }
        if (open) {
            _events.tryEmit(BrowserEvent.OpenExternalIntent(url))
        }
    }

    // --- Overlays & Menu ---

    fun openOverlay(screen: ActiveOverlayScreen) {
        _uiState.update { it.copy(activeOverlay = screen, isMenuOpen = false) }
    }

    fun closeOverlay() {
        _uiState.update { it.copy(activeOverlay = ActiveOverlayScreen.NONE) }
    }

    fun setMenuOpen(open: Boolean) {
        _uiState.update { it.copy(isMenuOpen = open) }
    }

    // --- Real-Time Inspection Engine Controls ---

    fun toggleInspector() {
        setInspectorOpen(!_uiState.value.isInspectorOpen)
    }

    fun setInspectorOpen(open: Boolean) {
        val active = _uiState.value.activeTab
        _uiState.update { it.copy(isInspectorOpen = open, isMenuOpen = false) }
        if (open && active != null && !active.isHomePage) {
            ensureInstrumentation(active.id)
            refreshActiveInspectionData()
        } else if (!open && active != null) {
            browserEngine.getWebView(active.id)?.let { wv ->
                inspectionEngine.domInspector.setPickerActive(wv, false)
                inspectionEngine.domInspector.clearHighlight(wv)
            }
            updateTabInspection(active.id) { it.copy(isElementPickerActive = false) }
        }
    }

    fun selectInspectorTab(tab: InspectorTab) {
        _uiState.update { it.copy(selectedInspectorTab = tab) }
        viewModelScope.launch {
            settingsManager.setLastInspectorTabIndex(tab.index)
        }
        refreshActiveInspectionData()
    }

    fun cycleInspectorHeightMode() {
        val next = when (_uiState.value.inspectorHeightMode) {
            InspectorHeightMode.COMPACT -> InspectorHeightMode.EXPANDED
            InspectorHeightMode.EXPANDED -> InspectorHeightMode.FULL
            InspectorHeightMode.FULL -> InspectorHeightMode.COMPACT
        }
        _uiState.update { it.copy(inspectorHeightMode = next) }
    }

    private fun ensureInstrumentation(tabId: String) {
        val wv = browserEngine.getWebView(tabId) ?: return
        val token = browserEngine.getSessionToken(tabId) ?: return
        inspectionEngine.injectInstrumentation(wv, token)
    }

    fun refreshActiveInspectionData() {
        val active = _uiState.value.activeTab ?: return
        if (active.isHomePage) return
        ensureInstrumentation(active.id)
        when (_uiState.value.selectedInspectorTab) {
            InspectorTab.ELEMENTS -> refreshDomTree(active.id)
            InspectorTab.STYLES -> refreshCssForActiveNode(active.id)
            InspectorTab.PERFORMANCE -> refreshPerformance(active.id)
            else -> Unit
        }
    }

    // 1. Elements / DOM
    fun updateDomSearch(query: String) {
        _uiState.update { it.copy(domSearchQuery = query) }
        val active = _uiState.value.activeTab ?: return
        refreshDomTree(active.id, query)
    }

    fun refreshDomTree(tabId: String, filterOverride: String? = null) {
        val wv = browserEngine.getWebView(tabId) ?: return
        val tab = _uiState.value.tabState.tabs.firstOrNull { it.id == tabId } ?: return
        val filter = filterOverride ?: _uiState.value.domSearchQuery
        inspectionEngine.domInspector.requestDomTree(
            webView = wv,
            expandedIds = tab.inspection.expandedNodeIds,
            searchFilter = filter
        ) { nodes, expandedIds ->
            updateTabInspection(tabId) {
                it.copy(
                    isInstrumented = true,
                    domNodes = nodes,
                    expandedNodeIds = expandedIds
                )
            }
        }
    }

    fun toggleDomNodeExpand(nodeId: String) {
        val active = _uiState.value.activeTab ?: return
        val currentExpanded = active.inspection.expandedNodeIds
        val nextExpanded = if (nodeId in currentExpanded) {
            currentExpanded - nodeId
        } else {
            currentExpanded + nodeId
        }
        updateTabInspection(active.id) { it.copy(expandedNodeIds = nextExpanded) }
        refreshDomTree(active.id)
    }

    fun selectDomNode(tabId: String, nodeId: String) {
        val wv = browserEngine.getWebView(tabId) ?: return
        inspectionEngine.domInspector.requestElementDetail(wv, nodeId) { detail ->
            updateTabInspection(tabId) { it.copy(selectedElement = detail) }
            if (detail != null) {
                inspectionEngine.cssInspector.requestCssInspection(wv, nodeId) { css ->
                    updateTabInspection(tabId) { it.copy(cssInspection = css) }
                }
            }
        }
    }

    fun toggleElementPicker() {
        val active = _uiState.value.activeTab ?: return
        if (active.isHomePage) {
            emitToast("Load a website first to pick elements")
            return
        }
        val wv = browserEngine.getWebView(active.id) ?: return
        ensureInstrumentation(active.id)
        val next = !active.inspection.isElementPickerActive
        inspectionEngine.domInspector.setPickerActive(wv, next)
        updateTabInspection(active.id) { it.copy(isElementPickerActive = next) }
        if (next) {
            emitToast("Tap any element on the webpage to inspect it")
        }
    }

    fun updateElementAttribute(nodeId: String, name: String, value: String, remove: Boolean = false) {
        val active = _uiState.value.activeTab ?: return
        val wv = browserEngine.getWebView(active.id) ?: return
        inspectionEngine.domInspector.updateAttribute(wv, nodeId, name, value, remove) { ok, err ->
            if (ok) {
                selectDomNode(active.id, nodeId)
                refreshDomTree(active.id)
            } else {
                emitToast(err ?: "Unable to update attribute")
            }
        }
    }

    fun updateElementText(nodeId: String, text: String) {
        val active = _uiState.value.activeTab ?: return
        val wv = browserEngine.getWebView(active.id) ?: return
        inspectionEngine.domInspector.updateTextContent(wv, nodeId, text) { ok, err ->
            if (ok) {
                selectDomNode(active.id, nodeId)
                refreshDomTree(active.id)
            } else {
                emitToast(err ?: "Unable to update element text")
            }
        }
    }

    // 2. CSS Inspector
    fun refreshCssForActiveNode(tabId: String) {
        val wv = browserEngine.getWebView(tabId) ?: return
        val tab = _uiState.value.tabState.tabs.firstOrNull { it.id == tabId } ?: return
        val targetNodeId = tab.inspection.selectedElement?.nodeId
            ?: tab.inspection.domNodes.firstOrNull { it.tagName == "body" }?.nodeId
            ?: tab.inspection.domNodes.firstOrNull()?.nodeId

        if (targetNodeId != null) {
            selectDomNode(tabId, targetNodeId)
        } else {
            refreshDomTree(tabId)
        }
    }

    fun applyCssEdit(nodeId: String, propertyName: String, propertyValue: String) {
        val active = _uiState.value.activeTab ?: return
        val wv = browserEngine.getWebView(active.id) ?: return
        inspectionEngine.cssInspector.setCssProperty(wv, nodeId, propertyName, propertyValue) { ok ->
            if (ok) {
                inspectionEngine.cssInspector.requestCssInspection(wv, nodeId) { css ->
                    updateTabInspection(active.id) { it.copy(cssInspection = css) }
                }
            } else {
                emitToast("Could not apply CSS property")
            }
        }
    }

    fun revertCssEdit(nodeId: String, propertyName: String? = null) {
        val active = _uiState.value.activeTab ?: return
        val wv = browserEngine.getWebView(active.id) ?: return
        inspectionEngine.cssInspector.revertCssProperty(wv, nodeId, propertyName) { ok ->
            if (ok) {
                inspectionEngine.cssInspector.requestCssInspection(wv, nodeId) { css ->
                    updateTabInspection(active.id) { it.copy(cssInspection = css) }
                }
                emitToast(if (propertyName == null) "Reverted all local CSS overrides" else "Reverted $propertyName")
            }
        }
    }

    // 3. JavaScript Console
    fun executeConsoleExpression(expression: String) {
        val active = _uiState.value.activeTab ?: return
        if (active.isHomePage) {
            emitToast("Navigate to a website to execute JavaScript in page context")
            return
        }
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return
        val wv = browserEngine.getWebView(active.id) ?: return
        ensureInstrumentation(active.id)

        val cmdEntry = inspectionEngine.jsConsole.createCommandEntry(trimmed)
        updateTabInspection(active.id) { ctx ->
            val updatedHistory = (ctx.consoleHistory.filterNot { it == trimmed } + trimmed).takeLast(50)
            ctx.copy(
                consoleLogs = (ctx.consoleLogs + cmdEntry).takeLast(JavaScriptConsole.MAX_LOGS_PER_TAB),
                consoleHistory = updatedHistory
            )
        }

        inspectionEngine.jsConsole.evaluateInPage(wv, trimmed) { resultEntry ->
            updateTabInspection(active.id) { ctx ->
                ctx.copy(
                    consoleLogs = (ctx.consoleLogs + resultEntry).takeLast(JavaScriptConsole.MAX_LOGS_PER_TAB)
                )
            }
        }
    }

    fun clearConsole() {
        val active = _uiState.value.activeTab ?: return
        updateTabInspection(active.id) { it.copy(consoleLogs = emptyList()) }
    }

    // 4. Network
    fun clearNetworkLogs() {
        val active = _uiState.value.activeTab ?: return
        updateTabInspection(active.id) { it.copy(networkRequests = emptyList()) }
    }

    // 5. Performance
    fun refreshPerformance(tabId: String? = null) {
        val targetId = tabId ?: _uiState.value.activeTab?.id ?: return
        val wv = browserEngine.getWebView(targetId) ?: return
        ensureInstrumentation(targetId)
        inspectionEngine.performanceAnalyzer.collectSnapshot(wv) { snapshot ->
            updateTabInspection(targetId) { it.copy(performance = snapshot) }
        }
    }

    // 6. Responsive Viewport Preview
    fun selectResponsivePreset(preset: ResponsivePreset) {
        val active = _uiState.value.activeTab ?: return
        val next = inspectionEngine.responsivePreview.applyPreset(active.inspection.responsive, preset)
        updateTabInspection(active.id) { it.copy(responsive = next) }
        browserEngine.getWebView(active.id)?.let { wv ->
            inspectionEngine.responsivePreview.applyViewportToWebView(wv, next)
        }
    }

    fun updateResponsiveCustomDimensions(widthDp: Int, heightDp: Int) {
        val active = _uiState.value.activeTab ?: return
        val next = inspectionEngine.responsivePreview.updateCustomDimensions(
            active.inspection.responsive,
            widthDp,
            heightDp
        )
        updateTabInspection(active.id) { it.copy(responsive = next) }
        browserEngine.getWebView(active.id)?.let { wv ->
            inspectionEngine.responsivePreview.applyViewportToWebView(wv, next)
        }
    }

    fun toggleResponsiveOrientation() {
        val active = _uiState.value.activeTab ?: return
        val next = inspectionEngine.responsivePreview.toggleOrientation(active.inspection.responsive)
        updateTabInspection(active.id) { it.copy(responsive = next) }
        browserEngine.getWebView(active.id)?.let { wv ->
            inspectionEngine.responsivePreview.applyViewportToWebView(wv, next)
        }
    }

    fun updateResponsiveZoom(zoomPercent: Int) {
        val active = _uiState.value.activeTab ?: return
        val next = inspectionEngine.responsivePreview.updateZoom(active.inspection.responsive, zoomPercent)
        updateTabInspection(active.id) { it.copy(responsive = next) }
        browserEngine.getWebView(active.id)?.let { wv ->
            inspectionEngine.responsivePreview.applyViewportToWebView(wv, next)
        }
    }

    fun onActivityPaused() {
        browserEngine.pauseAll()
    }

    fun onActivityResumed() {
        _uiState.value.activeTab?.let { browserEngine.resumeActive(it.id) }
    }

    private fun updateTabInspection(
        tabId: String,
        transform: (TabInspectionContext) -> TabInspectionContext
    ) {
        val updated = tabManager.updateInspection(tabId, transform)
        _uiState.update { it.copy(tabState = updated) }
    }

    private fun emitToast(message: String) {
        _events.tryEmit(BrowserEvent.Toast(message))
    }

    override fun onCleared() {
        super.onCleared()
        browserEngine.destroyAll()
    }
}
