package com.example.inspector.engine

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import java.security.SecureRandom

interface InspectionBridgeCallbacks {
    fun onInspectorReady(tabId: String)
    fun onConsoleLog(tabId: String, entry: ConsoleLogEntry)
    fun onNetworkEvent(tabId: String, entry: NetworkRequestEntry)
    fun onElementPicked(tabId: String, nodeId: String)
    fun onDomMutated(tabId: String)
}

/**
 * Restricted, session-token-validated JS-to-Native telemetry bridge.
 * Never exposes native Android APIs, filesystem, or Room database access to untrusted webpages.
 */
class InspectorJsBridge(
    private val tabId: String,
    private val sessionToken: String,
    private val consoleModule: JavaScriptConsole,
    private val networkModule: NetworkMonitor,
    private val callbacks: InspectionBridgeCallbacks
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val allowedTypes = setOf("ready", "console", "network", "elementPicked", "domMutated")

    @JavascriptInterface
    fun post(token: String?, type: String?, payload: String?) {
        // Strict token verification prevents untrusted page scripts from spoofing bridge calls
        if (token == null || token != sessionToken) return
        if (type == null || type !in allowedTypes) return
        val body = payload?.take(64_000) ?: "{}"

        mainHandler.post {
            when (type) {
                "ready" -> callbacks.onInspectorReady(tabId)
                "console" -> {
                    consoleModule.parseBridgeConsolePayload(body)?.let { entry ->
                        callbacks.onConsoleLog(tabId, entry)
                    }
                }
                "network" -> {
                    networkModule.parseBridgeNetworkPayload(body)?.let { entry ->
                        callbacks.onNetworkEvent(tabId, entry)
                    }
                }
                "elementPicked" -> {
                    val obj = DOMInspector.parseJsonObjectFromEval(body)
                    val nodeId = obj?.optString("nodeId")?.takeIf { it.isNotBlank() }
                    if (nodeId != null) {
                        callbacks.onElementPicked(tabId, nodeId)
                    }
                }
                "domMutated" -> callbacks.onDomMutated(tabId)
            }
        }
    }

    companion object {
        const val BRIDGE_NAME = "__prismBridge"

        fun generateSessionToken(): String {
            val bytes = ByteArray(24)
            SecureRandom().nextBytes(bytes)
            val hexChars = "0123456789abcdef"
            val sb = StringBuilder(bytes.size * 2)
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                sb.append(hexChars[v ushr 4])
                sb.append(hexChars[v and 0x0F])
            }
            return sb.toString()
        }
    }
}

class InspectionEngine {
    val domInspector = DOMInspector()
    val cssInspector = CSSInspector()
    val jsConsole = JavaScriptConsole()
    val networkMonitor = NetworkMonitor()
    val performanceAnalyzer = PerformanceAnalyzer()
    val responsivePreview = ResponsivePreview()

    fun attachBridge(
        webView: WebView,
        tabId: String,
        sessionToken: String,
        callbacks: InspectionBridgeCallbacks
    ) {
        val bridge = InspectorJsBridge(
            tabId = tabId,
            sessionToken = sessionToken,
            consoleModule = jsConsole,
            networkModule = networkMonitor,
            callbacks = callbacks
        )
        webView.addJavascriptInterface(bridge, InspectorJsBridge.BRIDGE_NAME)
    }

    fun injectInstrumentation(webView: WebView, sessionToken: String) {
        val script = InspectorScripts.buildBootstrapScript(sessionToken)
        webView.evaluateJavascript(script, null)
    }

    fun detachBridge(webView: WebView) {
        runCatching {
            webView.removeJavascriptInterface(InspectorJsBridge.BRIDGE_NAME)
        }
    }
}
