package com.example.inspector.engine

enum class InspectorTab(val index: Int, val label: String) {
    ELEMENTS(0, "Elements"),
    STYLES(1, "Styles"),
    CONSOLE(2, "Console"),
    NETWORK(3, "Network"),
    PERFORMANCE(4, "Perf"),
    RESPONSIVE(5, "Device");

    companion object {
        fun fromIndex(index: Int): InspectorTab =
            entries.firstOrNull { it.index == index } ?: ELEMENTS
    }
}

data class BreadcrumbNode(
    val nodeId: String,
    val label: String
)

data class DomNodeItem(
    val nodeId: String,
    val tagName: String,
    val idAttr: String,
    val classes: List<String>,
    val attributes: Map<String, String>,
    val textPreview: String,
    val childCount: Int,
    val depth: Int,
    val isExpanded: Boolean,
    val hasChildren: Boolean,
    val cssSelector: String
)

data class SelectedElementDetail(
    val nodeId: String,
    val tagName: String,
    val idAttr: String,
    val classes: List<String>,
    val attributes: Map<String, String>,
    val textContent: String,
    val outerHtml: String,
    val cssSelector: String,
    val breadcrumb: List<BreadcrumbNode>,
    val widthPx: Double,
    val heightPx: Double,
    val xPx: Double,
    val yPx: Double
)

data class BoxModelData(
    val contentWidth: Double = 0.0,
    val contentHeight: Double = 0.0,
    val paddingTop: String = "0",
    val paddingRight: String = "0",
    val paddingBottom: String = "0",
    val paddingLeft: String = "0",
    val borderTop: String = "0",
    val borderRight: String = "0",
    val borderBottom: String = "0",
    val borderLeft: String = "0",
    val marginTop: String = "0",
    val marginRight: String = "0",
    val marginBottom: String = "0",
    val marginLeft: String = "0",
    val boxSizing: String = "content-box"
)

data class CssPropertyEntry(
    val name: String,
    val value: String,
    val isImportant: Boolean = false,
    val isLocalOverride: Boolean = false
)

data class CssRuleMatch(
    val selector: String,
    val source: String,
    val properties: List<CssPropertyEntry>
)

data class CssInspectionData(
    val nodeId: String,
    val selector: String,
    val boxModel: BoxModelData = BoxModelData(),
    val inlineStyles: List<CssPropertyEntry> = emptyList(),
    val matchedRules: List<CssRuleMatch> = emptyList(),
    val computedStyles: Map<String, String> = emptyMap(),
    val inheritedStyles: Map<String, String> = emptyMap(),
    val corsRestrictedSheetsCount: Int = 0,
    val localOverrides: Map<String, String?> = emptyMap() // prop -> original inline value (null if newly added)
)

enum class ConsoleLogLevel(val label: String) {
    LOG("LOG"),
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERR"),
    DEBUG("DBG"),
    COMMAND("IN"),
    RESULT("OUT")
}

data class ConsoleLogEntry(
    val id: Long,
    val level: ConsoleLogLevel,
    val message: String,
    val source: String = "",
    val lineNumber: Int? = null,
    val timestamp: Long = System.currentTimeMillis()
)

enum class NetworkResourceType(val label: String) {
    ALL("All"),
    API("API"),
    FETCH_XHR("Fetch/XHR"),
    JS("JS"),
    CSS("CSS"),
    IMAGES("Images"),
    DOCUMENTS("Documents"),
    FONTS("Fonts"),
    MEDIA("Media"),
    OTHER("Other")
}

data class NetworkRequestEntry(
    val id: String,
    val url: String,
    val method: String = "GET",
    val statusCode: Int? = null,
    val statusText: String = "",
    val resourceType: NetworkResourceType = NetworkResourceType.OTHER,
    val durationMs: Double? = null,
    val responseSizeBytes: Long? = null,
    val requestHeaders: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val requestBodyPreview: String? = null,
    val responsePreview: String? = null,
    val sourceLayer: String = "WebView",
    val limitationNote: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class ResourceTimingEntry(
    val name: String,
    val initiatorType: String,
    val durationMs: Double,
    val transferSizeBytes: Long?,
    val encodedBodySizeBytes: Long?,
    val decodedBodySizeBytes: Long?
)

data class PerformanceSnapshot(
    val navigationDurationMs: Double? = null,
    val domContentLoadedMs: Double? = null,
    val ttfbMs: Double? = null,
    val domInteractiveMs: Double? = null,
    val transferSizeBytes: Long? = null,
    val lcpMs: Double? = null,
    val clsScore: Double? = null,
    val jsHeapUsedBytes: Long? = null,
    val jsHeapTotalBytes: Long? = null,
    val jsHeapLimitBytes: Long? = null,
    val jsErrorCount: Int = 0,
    val resourceTimings: List<ResourceTimingEntry> = emptyList(),
    val collectedAt: Long = 0L
)

enum class ResponsivePreset(
    val label: String,
    val widthDp: Int,
    val heightDp: Int,
    val dpr: Float
) {
    NATIVE("Native", 0, 0, 0f),
    MOBILE("Mobile", 390, 844, 3f),
    SMALL_MOBILE("Small Mobile", 320, 568, 2f),
    TABLET("Tablet", 768, 1024, 2f),
    DESKTOP("Desktop", 1280, 800, 1f),
    CUSTOM("Custom", 412, 915, 2.5f)
}

data class ResponsiveViewportState(
    val preset: ResponsivePreset = ResponsivePreset.NATIVE,
    val widthDp: Int = 390,
    val heightDp: Int = 844,
    val isLandscape: Boolean = false,
    val zoomPercent: Int = 100,
    val dpr: Float = 3f
) {
    val isEmulating: Boolean
        get() = preset != ResponsivePreset.NATIVE

    val effectiveWidthDp: Int
        get() = if (isLandscape) heightDp else widthDp

    val effectiveHeightDp: Int
        get() = if (isLandscape) widthDp else heightDp
}

data class TabInspectionContext(
    val isInstrumented: Boolean = false,
    val domNodes: List<DomNodeItem> = emptyList(),
    val expandedNodeIds: Set<String> = emptySet(),
    val selectedElement: SelectedElementDetail? = null,
    val cssInspection: CssInspectionData? = null,
    val isElementPickerActive: Boolean = false,
    val consoleLogs: List<ConsoleLogEntry> = emptyList(),
    val consoleHistory: List<String> = emptyList(),
    val networkRequests: List<NetworkRequestEntry> = emptyList(),
    val performance: PerformanceSnapshot = PerformanceSnapshot(),
    val responsive: ResponsiveViewportState = ResponsiveViewportState(),
    val domVersion: Long = 0L,
    val lastErrorMessage: String? = null
)
