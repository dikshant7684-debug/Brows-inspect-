# Prism Browser — Architecture, Capabilities & Testing Guide

## 1. Modular Architecture

### Browser Layer (`com.example.browser.engine`)
- **`BrowserEngine`**: Manages Chromium `WebView` lifecycles per tab, mobile/desktop user-agent switching, cookie & third-party cookie policy, Chrome DevTools Protocol USB debugging (`WebView.setWebContentsDebuggingEnabled(true)`), SSL certificate warning prompts, runtime site permission prompts, download listener, passive subresource interception, and graceful render-process crash recovery.
- **`TabManager`**: Immutable state management for regular and private tabs, active tab tracking, and per-tab `TabInspectionContext` isolation.
- **`NavigationController`**: Omnibox query/URL resolution, strict scheme allowlisting (`http`, `https`, `about`, `prism://home`), external app confirmation (`mailto:`, `tel:`), security state classification, and download filename sanitization.

### Real-Time Inspection Engine (`com.example.inspector.engine`)
- **`InspectionEngine` & `InspectorJsBridge`**: Injects idempotent, per-tab session-token-authenticated instrumentation (`InspectorScripts`) and routes events over `@JavascriptInterface` without exposing any native Android APIs, filesystem, or Room database access to webpages.
- **`DOMInspector`**: Live DOM tree walking/expansion, selector/tag/id/class filtering, tap-to-pick element overlay, bounding box highlight, live attribute editing, textContent editing, HTML & CSS selector copying, and debounced `MutationObserver` sync.
- **`CSSInspector`**: Live `getComputedStyle` box model, matched stylesheet rules, inline style overrides with per-property revert & full reset, inherited styles, and explicit reporting of CORS-restricted external stylesheets.
- **`JavaScriptConsole`**: In-page REPL via `WebView.evaluateJavascript()`, command history, real-time `console.{log,info,warn,error,debug}` interception, uncaught `error` and `unhandledrejection` capture, filtering, and copy/clear actions.
- **`NetworkMonitor`**: Correlates Fetch hooks, XMLHttpRequest hooks, Resource Timing API entries, and passive `WebViewClient.shouldInterceptRequest` observations.
- **`PerformanceAnalyzer`**: Collects genuine Navigation Timing, `DOMContentLoaded`, TTFB, DOM Interactive, LCP (`PerformanceObserver`), CLS (`PerformanceObserver`), JS heap (`performance.memory` where exposed), JS error count, and Resource Timing entries. Unavailable metrics are explicitly labeled `Unavailable`.
- **`ResponsivePreview`**: Resizes the live WebView viewport frame (`Native`, `Mobile`, `Small Mobile`, `Tablet`, `Desktop`, `Custom`), portrait/landscape orientation, zoom (`25%–200%`), and syncs `<meta name="viewport">` + `resize` events.

### Persistence & State (`com.example.data`, `com.example.viewmodel`)
- **`BrowserStorage`**: Room database (`bookmarks`, `history`, `downloads`, `site_permissions`) plus cookie, cache, and WebStorage clearing.
- **`SettingsManager`**: DataStore Preferences for search engine, JavaScript toggle, default desktop mode, third-party cookie blocking, private tab auto-wipe, and persistent selected inspector tab.
- **`BrowserViewModel`**: Coordinates all browser, storage, and inspection flows asynchronously.

### GitHub CI/CD Release Workflow (`.github/workflows/android-build-release.yml`)
- Runs on `push` to `main`/`master`, `v*` tags, `pull_request`, and `workflow_dispatch`.
- Executes `gradle :app:testDebugUnitTest`, `:app:assembleDebug`, `:app:assembleRelease`, and `:app:bundleRelease` using Gradle `9.3.1` + JDK 21.
- Automatically publishes a GitHub Release with Debug APK, Release APK, and Release AAB attached.
- Optional repository secrets for production signing: `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` (alias `upload`). When unset, falls back cleanly to an ephemeral CI keystore so releases never fail.

---

## 2. Supported vs. Unsupported Features (Android WebView Constraints)

| Feature | Status | Technical Notes / Limitation |
|---|---|---|
| Live DOM Tree, Element Picker, Highlight & Edits | **Supported** | Backed by live DOM + `MutationObserver` + `evaluateJavascript()`. Edits affect only the active tab's memory. |
| CSS Box Model, Computed/Inherited, Live Editing & Revert | **Supported** | Same-origin & `<style>` rules are fully readable; cross-origin stylesheets without CORS `Access-Control-Allow-Origin` block `cssRules` in JS (reported in UI). |
| JavaScript Console REPL & Error Capture | **Supported** | Hooks `console.*`, `window.onerror`, `unhandledrejection`, and evaluates commands in page context. |
| Network Monitoring (Fetch/XHR + Subresources) | **Supported with Disclosure** | Fetch/XHR captures status, duration, headers, and text/JSON preview. Passive WebView subresources via `shouldInterceptRequest` cannot expose HTTP response status, response headers, or body without replacing Chromium's network stack. |
| Performance Timing, Web Vitals & Memory | **Supported with Disclosure** | Reports genuine Navigation Timing, Resource Timing, LCP, CLS, and `performance.memory` where supported by the device's Chromium WebView; missing values display `Unavailable`. |
| Responsive Viewport Testing | **Supported** | Resizes actual WebView container + updates viewport meta & fires `resize`. Device Pixel Ratio (DPR) override at hardware GPU level is not exposed by Android `WebView` API; target DPR is shown for reference. |
| Chrome DevTools Protocol (USB Remote Debugging) | **Supported** | Enabled via `WebView.setWebContentsDebuggingEnabled(true)` for `chrome://inspect` over USB. |

---

## 3. Manual Real-Website Testing Checklist

Test on a real Android device or streaming emulator against:
1. **Simple HTML (`https://example.com`)**: Verify DOM tree expands `html > body > div`, pick `h1`, edit `color` in Styles, revert edit, and verify `Unavailable` vs measured Navigation Timing in Perf.
2. **Complex JS / React (`https://react.dev`)**: Verify SPA navigation updates inspection context, `MutationObserver` updates DOM tree, and `document.title` evaluates in Console.
3. **Vue App (`https://vuejs.org`)**: Verify responsive breakpoints (`Mobile 390×844` vs `Desktop 1280×800`) trigger real media query layout changes.
4. **Heavy Network & Large DOM (`https://en.m.wikipedia.org`)**: Verify virtualized DOM scrolling stays smooth, Network filters (`Images`, `CSS`, `JS`, `Fetch/XHR`) filter live requests, and Find-in-Page highlights matches.
5. **E-Commerce & Console Errors**: Run `console.warn('test'); throw new Error('boom')` in Console REPL and verify error badge appears on the `</>` Inspect icon and Logs filter isolates errors.
6. **Private Mode & Security**: Open a Private Tab, browse a page, close it, and confirm History remains untouched and cookies/storage wipe when enabled.
