package com.example

import com.example.browser.engine.NavigationController
import com.example.browser.engine.PageSecurityState
import com.example.browser.engine.TabManager
import com.example.data.AppUpdateChecker
import com.example.data.SearchEngine
import com.example.inspector.engine.InspectorJsBridge
import com.example.inspector.engine.NetworkMonitor
import com.example.inspector.engine.NetworkRequestEntry
import com.example.inspector.engine.NetworkResourceType
import com.example.inspector.engine.PerformanceSnapshot
import com.example.inspector.engine.ResponsivePreset
import com.example.inspector.engine.ResponsivePreview
import com.example.inspector.engine.ResponsiveViewportState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrismBrowserTests {

    @Test
    fun `navigation controller resolves domains, localhost, and duckduckgo default search safely`() {
        assertEquals(SearchEngine.DUCKDUCKGO, com.example.data.BrowserSettings().searchEngine)
        assertEquals(SearchEngine.DUCKDUCKGO, SearchEngine.fromId(null))
        assertEquals("https://example.com", NavigationController.resolveInputToUrl("example.com", SearchEngine.DUCKDUCKGO))
        assertEquals("http://localhost:3000/app", NavigationController.resolveInputToUrl("localhost:3000/app", SearchEngine.DUCKDUCKGO))
        assertEquals(
            "https://duckduckgo.com/?q=compose+webview",
            NavigationController.resolveInputToUrl("compose webview", SearchEngine.DUCKDUCKGO)
        )
        assertEquals(
            "https://www.startpage.com/do/search?q=privacy+search",
            NavigationController.resolveInputToUrl("privacy search", SearchEngine.STARTPAGE)
        )
        // Unsafe javascript: scheme from omnibox is treated as a search query instead of executing
        assertTrue(
            NavigationController.resolveInputToUrl("javascript:alert(1)", SearchEngine.DUCKDUCKGO)
                .startsWith("https://duckduckgo.com/?q=")
        )
        assertFalse(NavigationController.isAllowedWebNavigation("file:///etc/passwd"))
        assertFalse(NavigationController.isAllowedWebNavigation("javascript:alert(1)"))
        assertTrue(NavigationController.isAllowedWebNavigation("https://react.dev"))
    }

    @Test
    fun `navigation controller sanitizes download filenames and classifies security states`() {
        assertEquals("report_file.pdf", NavigationController.sanitizeFileName("../../report/file.pdf", "https://example.com/a"))
        assertEquals(PageSecurityState.SECURE_HTTPS, NavigationController.classifySecurityState("https://example.com", false))
        assertEquals(PageSecurityState.INSECURE_HTTP, NavigationController.classifySecurityState("http://example.com", false))
        assertEquals(PageSecurityState.SSL_ERROR, NavigationController.classifySecurityState("https://example.com", true))
    }

    @Test
    fun `tab manager isolates regular and private tabs and resets gracefully`() {
        val manager = TabManager()
        val initial = manager.currentState()
        assertEquals(1, initial.tabs.size)

        val (privTab, afterPriv) = manager.createTab("https://example.com", isPrivate = true)
        assertTrue(privTab.isPrivate)
        assertEquals(2, afterPriv.tabs.size)
        assertEquals(1, afterPriv.privateTabsCount)

        val (wasLastPrivate, afterClose) = manager.closeTab(privTab.id)
        assertTrue(wasLastPrivate)
        assertEquals(1, afterClose.tabs.size)
        assertEquals(0, afterClose.privateTabsCount)
    }

    @Test
    fun `network monitor classifies resource types and correlates passive intercept with fetch hook`() {
        val monitor = NetworkMonitor()
        assertEquals(NetworkResourceType.JS, NetworkMonitor.classifyResourceType("https://cdn.example.com/app.mjs?v=1", "script"))
        assertEquals(NetworkResourceType.CSS, NetworkMonitor.classifyResourceType("https://cdn.example.com/site.css", "link"))
        assertEquals(NetworkResourceType.IMAGES, NetworkMonitor.classifyResourceType("https://cdn.example.com/logo.webp", "img"))
        assertEquals(NetworkResourceType.FETCH_XHR, NetworkMonitor.classifyResourceType("https://api.example.com/v1", "fetch"))

        val passive = NetworkRequestEntry(
            id = "p1",
            url = "https://api.example.com/data.json",
            method = "GET",
            resourceType = NetworkResourceType.OTHER,
            sourceLayer = "WebView Intercept",
            timestamp = 1000L
        )
        val fetchEntry = NetworkRequestEntry(
            id = "f1",
            url = "https://api.example.com/data.json",
            method = "GET",
            statusCode = 200,
            statusText = "OK",
            resourceType = NetworkResourceType.FETCH_XHR,
            durationMs = 42.5,
            responseSizeBytes = 512L,
            requestHeaders = mapOf("Accept" to "application/json"),
            responseHeaders = mapOf("content-type" to "application/json"),
            responsePreview = "{\"ok\":true}",
            sourceLayer = "Fetch Hook",
            timestamp = 1100L
        )
        val merged = monitor.mergeNetworkEntry(listOf(passive), fetchEntry)

        assertEquals(1, merged.size)
        assertEquals(200, merged.first().statusCode)
        assertEquals(NetworkResourceType.FETCH_XHR, merged.first().resourceType)
        assertEquals("Fetch Hook", merged.first().sourceLayer)
    }

    @Test
    fun `performance snapshot keeps unavailable metrics null instead of fabricating`() {
        val snapshot = PerformanceSnapshot(
            navigationDurationMs = 320.4,
            domContentLoadedMs = 180.0,
            ttfbMs = null,
            lcpMs = null,
            clsScore = 0.012,
            jsHeapUsedBytes = null,
            jsErrorCount = 2
        )
        assertEquals(320.4, snapshot.navigationDurationMs!!, 0.01)
        assertEquals(180.0, snapshot.domContentLoadedMs!!, 0.01)
        assertNull(snapshot.ttfbMs)
        assertNull(snapshot.lcpMs)
        assertNull(snapshot.jsHeapUsedBytes)
        assertEquals(2, snapshot.jsErrorCount)
    }

    @Test
    fun `responsive preview updates presets, orientation, and session tokens uniquely`() {
        val preview = ResponsivePreview()
        val tablet = preview.applyPreset(ResponsiveViewportState(), ResponsivePreset.TABLET)
        assertEquals(768, tablet.effectiveWidthDp)
        assertEquals(1024, tablet.effectiveHeightDp)

        val rotated = preview.toggleOrientation(tablet)
        assertEquals(1024, rotated.effectiveWidthDp)
        assertEquals(768, rotated.effectiveHeightDp)

        val t1 = InspectorJsBridge.generateSessionToken()
        val t2 = InspectorJsBridge.generateSessionToken()
        assertNotEquals(t1, t2)
    }

    @Test
    fun `app update checker compares semantic versions and normalizes github repo slugs`() {
        assertEquals("octocat/prism-browser", AppUpdateChecker.normalizeRepoSlug("octocat/prism-browser"))
        assertEquals("octocat/prism-browser", AppUpdateChecker.normalizeRepoSlug("https://github.com/octocat/prism-browser/releases"))
        assertEquals("octocat/prism-browser", AppUpdateChecker.normalizeRepoSlug("https://github.com/octocat/prism-browser.git"))
        assertNull(AppUpdateChecker.normalizeRepoSlug("not-a-valid-repo"))

        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.2", "1.0.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.10", "1.0.2"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.1", "1.0.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("v2.0.0", "1.9.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.2", "1.0.2-beta"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.1", "1.0.1"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.0", "1.0.2"))
    }

    @Test
    fun `app update checker parses github release json and selects release apk asset`() {
        val sampleJson = """
            {
              "tag_name": "v1.0.4",
              "name": "Prism Browser v1.0.4",
              "body": "## Changes\n- Added DuckDuckGo default\n- Faster launch",
              "html_url": "https://github.com/octocat/prism-browser/releases/tag/v1.0.4",
              "published_at": "2026-11-29T05:00:00Z",
              "prerelease": false,
              "draft": false,
              "assets": [
                {
                  "name": "app-debug.apk",
                  "size": 12000000,
                  "browser_download_url": "https://github.com/octocat/prism-browser/releases/download/v1.0.4/app-debug.apk"
                },
                {
                  "name": "app-release.apk",
                  "size": 9500000,
                  "browser_download_url": "https://github.com/octocat/prism-browser/releases/download/v1.0.4/app-release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateChecker.parseLatestReleaseJson(sampleJson)!!
        assertEquals("v1.0.4", parsed.tagName)
        assertEquals("1.0.4", parsed.versionName)
        assertEquals("Prism Browser v1.0.4", parsed.title)
        assertEquals("app-release.apk", parsed.apkFileName)
        assertEquals(
            "https://github.com/octocat/prism-browser/releases/download/v1.0.4/app-release.apk",
            parsed.apkDownloadUrl
        )
        assertEquals(9500000L, parsed.apkSizeBytes)
        assertFalse(parsed.isPrerelease)

        val draftJson = """{"tag_name":"v1.0.5","html_url":"https://github.com/a/b","draft":true}"""
        assertNull(AppUpdateChecker.parseLatestReleaseJson(draftJson))
    }

    @Test
    fun `network monitor identifies all API requests accurately while excluding static assets`() {
        val fetchCall = NetworkRequestEntry(
            id = "1",
            url = "https://example.com/custom-endpoint",
            method = "GET",
            resourceType = NetworkResourceType.FETCH_XHR,
            sourceLayer = "Fetch Hook"
        )
        val passiveApiPath = NetworkRequestEntry(
            id = "2",
            url = "https://example.com/api/v2/users?page=1",
            method = "GET",
            resourceType = NetworkResourceType.OTHER,
            sourceLayer = "WebView Intercept"
        )
        val graphqlPost = NetworkRequestEntry(
            id = "3",
            url = "https://example.com/graphql",
            method = "POST",
            resourceType = NetworkResourceType.OTHER,
            sourceLayer = "WebView Intercept"
        )
        val jsonHeaderCall = NetworkRequestEntry(
            id = "4",
            url = "https://example.com/data",
            method = "GET",
            resourceType = NetworkResourceType.OTHER,
            responseHeaders = mapOf("Content-Type" to "application/json; charset=utf-8"),
            sourceLayer = "Resource Timing API"
        )
        val staticJs = NetworkRequestEntry(
            id = "5",
            url = "https://cdn.example.com/api/bundle.js",
            method = "GET",
            resourceType = NetworkResourceType.JS,
            sourceLayer = "WebView Intercept"
        )
        val staticImage = NetworkRequestEntry(
            id = "6",
            url = "https://example.com/logo.png",
            method = "GET",
            resourceType = NetworkResourceType.IMAGES,
            sourceLayer = "WebView Intercept"
        )

        assertTrue(NetworkMonitor.isApiRequest(fetchCall))
        assertTrue(NetworkMonitor.isApiRequest(passiveApiPath))
        assertTrue(NetworkMonitor.isApiRequest(graphqlPost))
        assertTrue(NetworkMonitor.isApiRequest(jsonHeaderCall))
        assertFalse(NetworkMonitor.isApiRequest(staticJs))
        assertFalse(NetworkMonitor.isApiRequest(staticImage))
    }
}
