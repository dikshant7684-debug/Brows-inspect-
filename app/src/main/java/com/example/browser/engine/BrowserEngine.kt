package com.example.browser.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.BrowserSettings
import com.example.inspector.engine.ConsoleLogEntry
import com.example.inspector.engine.InspectionBridgeCallbacks
import com.example.inspector.engine.InspectionEngine
import com.example.inspector.engine.InspectorJsBridge
import com.example.inspector.engine.NetworkRequestEntry

data class SslErrorPrompt(
    val tabId: String,
    val url: String,
    val primaryError: Int,
    val certificateSummary: String,
    val handler: SslErrorHandler
) {
    fun describePrimaryError(): String = when (primaryError) {
        SslError.SSL_EXPIRED -> "The website's security certificate has expired."
        SslError.SSL_IDMISMATCH -> "The certificate hostname does not match this domain."
        SslError.SSL_NOTYETVALID -> "The security certificate is not yet valid."
        SslError.SSL_UNTRUSTED -> "The certificate authority is not trusted on this device."
        SslError.SSL_DATE_INVALID -> "The certificate date is invalid."
        else -> "The TLS/SSL certificate could not be verified."
    }
}

sealed class SitePermissionRequest {
    abstract val tabId: String
    abstract val origin: String
    abstract val displayLabel: String

    data class WebResourcePermission(
        override val tabId: String,
        override val origin: String,
        override val displayLabel: String,
        val requestedResources: List<String>,
        val androidPermissions: List<String>,
        val request: PermissionRequest
    ) : SitePermissionRequest()

    data class GeolocationPermission(
        override val tabId: String,
        override val origin: String,
        override val displayLabel: String = "Location",
        val callback: GeolocationPermissions.Callback
    ) : SitePermissionRequest()
}

data class DownloadRequestInfo(
    val tabId: String,
    val url: String,
    val userAgent: String,
    val contentDisposition: String?,
    val mimeType: String?,
    val contentLength: Long
)

interface BrowserEngineListener {
    fun onPageStarted(tabId: String, url: String)
    fun onPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onProgressChanged(tabId: String, progress: Int)
    fun onTitleChanged(tabId: String, title: String)
    fun onMainFrameError(tabId: String, url: String, errorCode: Int, description: String)
    fun onSslError(prompt: SslErrorPrompt)
    fun onSitePermissionRequested(request: SitePermissionRequest)
    fun onDownloadRequested(info: DownloadRequestInfo)
    fun onExternalSchemeRequested(tabId: String, url: String)
    fun onPassiveNetworkObserved(tabId: String, entry: NetworkRequestEntry)
    fun onChromeConsoleFallback(tabId: String, entry: ConsoleLogEntry)
    fun onFindMatchesUpdated(tabId: String, activeOrdinal: Int, totalMatches: Int)
    fun onRenderProcessCrashed(tabId: String, didCrash: Boolean)
    fun onCustomViewChanged(view: View?, callback: WebChromeClient.CustomViewCallback?)
}

/**
 * Manages Chromium WebView instances per tab with lifecycle safety, desktop/mobile UA switching,
 * Chrome DevTools USB debugging, crash recovery, and isolated inspector instrumentation.
 */
class BrowserEngine(
    private val appContext: Context,
    private val inspectionEngine: InspectionEngine,
    private val bridgeCallbacks: InspectionBridgeCallbacks,
    private val listener: BrowserEngineListener
) {
    private val webViews = linkedMapOf<String, WebView>()
    private val sessionTokens = linkedMapOf<String, String>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var defaultMobileUserAgent: String? = null
    private var debuggingEnabled = false

    private fun ensureWebContentsDebugging() {
        if (!debuggingEnabled) {
            debuggingEnabled = true
            runCatching { WebView.setWebContentsDebuggingEnabled(true) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateWebView(
        tab: BrowserTab,
        settings: BrowserSettings
    ): WebView {
        webViews[tab.id]?.let { existing ->
            applySettings(existing, tab, settings)
            return existing
        }

        ensureWebContentsDebugging()

        val webView = WebView(appContext).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.WHITE)
        }

        if (defaultMobileUserAgent == null) {
            defaultMobileUserAgent = webView.settings.userAgentString
        }

        val token = InspectorJsBridge.generateSessionToken()
        sessionTokens[tab.id] = token

        configureWebView(webView, tab, settings, token)
        webViews[tab.id] = webView

        if (!tab.isHomePage) {
            webView.loadUrl(tab.url)
        }
        return webView
    }

    fun getWebView(tabId: String): WebView? = webViews[tabId]

    fun getAllWebViews(): Collection<WebView> = webViews.values

    fun getSessionToken(tabId: String): String? = sessionTokens[tabId]

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(
        webView: WebView,
        tab: BrowserTab,
        browserSettings: BrowserSettings,
        sessionToken: String
    ) {
        val ws = webView.settings
        ws.javaScriptEnabled = browserSettings.javascriptEnabled
        ws.domStorageEnabled = !tab.isPrivate
        ws.builtInZoomControls = true
        ws.displayZoomControls = false
        ws.setSupportZoom(true)
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
        ws.mediaPlaybackRequiresUserGesture = true
        ws.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

        // Strict file & cross-origin isolation
        ws.allowFileAccess = false
        ws.allowContentAccess = false
        @Suppress("DEPRECATION")
        ws.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        ws.allowUniversalAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        ws.saveFormData = !tab.isPrivate

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ws.safeBrowsingEnabled = true
        }

        applyUserAgent(ws, tab.isDesktopMode)
        applyCookiePolicy(webView, tab.isPrivate, browserSettings.blockThirdPartyCookies)

        inspectionEngine.attachBridge(webView, tab.id, sessionToken, bridgeCallbacks)

        webView.setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
            listener.onFindMatchesUpdated(tab.id, activeMatchOrdinal, numberOfMatches)
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
            if (NavigationController.isSafeDownloadUrl(url)) {
                listener.onDownloadRequested(
                    DownloadRequestInfo(
                        tabId = tab.id,
                        url = url,
                        userAgent = userAgent,
                        contentDisposition = contentDisposition,
                        mimeType = mimetype,
                        contentLength = contentLength
                    )
                )
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val targetUrl = request?.url?.toString() ?: return false
                if (NavigationController.isAllowedWebNavigation(targetUrl)) {
                    return false
                }
                if (NavigationController.isExternalPromptScheme(targetUrl)) {
                    listener.onExternalSchemeRequested(tab.id, targetUrl)
                }
                // Block disallowed schemes (file://, content://, javascript:, intent://) from navigating
                return true
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): android.webkit.WebResourceResponse? {
                if (request != null) {
                    val url = request.url?.toString()
                    if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                        val entry = inspectionEngine.networkMonitor.fromWebResourceRequest(request)
                        mainHandler.post {
                            listener.onPassiveNetworkObserved(tab.id, entry)
                        }
                    }
                }
                return null // Always let Chromium perform genuine network loading
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val targetUrl = url ?: return
                listener.onPageStarted(tab.id, targetUrl)
                if (view != null && targetUrl.startsWith("http")) {
                    inspectionEngine.injectInstrumentation(view, sessionToken)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val targetUrl = url ?: return
                if (view != null && targetUrl.startsWith("http")) {
                    inspectionEngine.injectInstrumentation(view, sessionToken)
                }
                listener.onPageFinished(
                    tabId = tab.id,
                    url = targetUrl,
                    title = view?.title.orEmpty(),
                    canGoBack = view?.canGoBack() ?: false,
                    canGoForward = view?.canGoForward() ?: false
                )
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    listener.onMainFrameError(
                        tabId = tab.id,
                        url = request.url?.toString().orEmpty(),
                        errorCode = error?.errorCode ?: -1,
                        description = error?.description?.toString() ?: "Failed to load page"
                    )
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                // Never silently bypass SSL errors. Surface explicit user warning.
                if (handler == null || error == null) {
                    handler?.cancel()
                    return
                }
                val cert = error.certificate
                val summary = buildString {
                    append("Issued to: ").append(cert?.issuedTo?.cName ?: "Unknown")
                    append("\nIssued by: ").append(cert?.issuedBy?.cName ?: "Unknown")
                }
                listener.onSslError(
                    SslErrorPrompt(
                        tabId = tab.id,
                        url = error.url ?: view?.url.orEmpty(),
                        primaryError = error.primaryError,
                        certificateSummary = summary,
                        handler = handler
                    )
                )
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail?.didCrash() ?: true
                } else {
                    true
                }
                destroyWebView(tab.id)
                listener.onRenderProcessCrashed(tab.id, didCrash)
                return true // Handled gracefully without killing the host app
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                listener.onProgressChanged(tab.id, newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    listener.onTitleChanged(tab.id, title)
                }
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null) {
                    val entry = inspectionEngine.jsConsole.fromChromeConsoleMessage(consoleMessage)
                    listener.onChromeConsoleFallback(tab.id, entry)
                }
                return super.onConsoleMessage(consoleMessage)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val resources = request.resources?.toList().orEmpty()
                val androidPerms = mutableListOf<String>()
                val labels = mutableListOf<String>()
                resources.forEach { res ->
                    when (res) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                            androidPerms.add(android.Manifest.permission.CAMERA)
                            labels.add("Camera")
                        }
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
                            androidPerms.add(android.Manifest.permission.RECORD_AUDIO)
                            labels.add("Microphone")
                        }
                        PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> {
                            labels.add("Protected Media")
                        }
                    }
                }
                if (labels.isEmpty()) {
                    request.deny()
                    return
                }
                listener.onSitePermissionRequested(
                    SitePermissionRequest.WebResourcePermission(
                        tabId = tab.id,
                        origin = request.origin?.toString().orEmpty(),
                        displayLabel = labels.joinToString(" & "),
                        requestedResources = resources,
                        androidPermissions = androidPerms,
                        request = request
                    )
                )
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                if (origin.isNullOrBlank() || callback == null) {
                    callback?.invoke(origin, false, false)
                    return
                }
                listener.onSitePermissionRequested(
                    SitePermissionRequest.GeolocationPermission(
                        tabId = tab.id,
                        origin = origin,
                        callback = callback
                    )
                )
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                listener.onCustomViewChanged(view, callback)
            }

            override fun onHideCustomView() {
                listener.onCustomViewChanged(null, null)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(webView: WebView, tab: BrowserTab, settings: BrowserSettings) {
        webView.settings.javaScriptEnabled = settings.javascriptEnabled
        applyUserAgent(webView.settings, tab.isDesktopMode)
        applyCookiePolicy(webView, tab.isPrivate, settings.blockThirdPartyCookies)
    }

    private fun applyUserAgent(ws: WebSettings, desktopMode: Boolean) {
        ws.userAgentString = if (desktopMode) {
            DESKTOP_USER_AGENT
        } else {
            defaultMobileUserAgent ?: ws.userAgentString
        }
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
    }

    private fun applyCookiePolicy(webView: WebView, isPrivate: Boolean, blockThirdParty: Boolean) {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(!isPrivate)
            cm.setAcceptThirdPartyCookies(webView, !isPrivate && !blockThirdParty)
        }
    }

    fun loadUrl(tabId: String, url: String) {
        webViews[tabId]?.let { wv ->
            if (url == NavigationController.HOME_URL) {
                wv.stopLoading()
                wv.loadUrl(NavigationController.BLANK_URL)
            } else {
                wv.loadUrl(url)
            }
        }
    }

    fun reload(tabId: String) {
        webViews[tabId]?.reload()
    }

    fun stopLoading(tabId: String) {
        webViews[tabId]?.stopLoading()
    }

    fun goBack(tabId: String): Boolean {
        val wv = webViews[tabId] ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun goForward(tabId: String): Boolean {
        val wv = webViews[tabId] ?: return false
        return if (wv.canGoForward()) {
            wv.goForward()
            true
        } else {
            false
        }
    }

    fun setDesktopMode(tabId: String, enabled: Boolean) {
        webViews[tabId]?.let { wv ->
            applyUserAgent(wv.settings, enabled)
            if (!wv.url.isNullOrBlank() && wv.url != NavigationController.BLANK_URL) {
                wv.reload()
            }
        }
    }

    fun findInPage(tabId: String, query: String) {
        val wv = webViews[tabId] ?: return
        if (query.isBlank()) {
            wv.clearMatches()
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(tabId: String, forward: Boolean) {
        webViews[tabId]?.findNext(forward)
    }

    fun clearFindMatches(tabId: String) {
        webViews[tabId]?.clearMatches()
    }

    fun pauseAll() {
        webViews.values.forEach { wv ->
            runCatching { wv.onPause() }
        }
    }

    fun resumeActive(activeTabId: String) {
        webViews[activeTabId]?.let { wv ->
            runCatching { wv.onResume() }
        }
    }

    fun destroyWebView(tabId: String, isPrivate: Boolean = false) {
        sessionTokens.remove(tabId)
        val wv = webViews.remove(tabId) ?: return
        runCatching {
            inspectionEngine.detachBridge(wv)
            wv.stopLoading()
            if (isPrivate) {
                wv.clearCache(true)
                wv.clearHistory()
                wv.clearFormData()
            }
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.loadUrl(NavigationController.BLANK_URL)
            wv.removeAllViews()
            wv.destroy()
        }
    }

    fun destroyAll() {
        val ids = webViews.keys.toList()
        ids.forEach { destroyWebView(it) }
    }

    companion object {
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
