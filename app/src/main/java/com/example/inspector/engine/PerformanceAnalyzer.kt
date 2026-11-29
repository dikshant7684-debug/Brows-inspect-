package com.example.inspector.engine

import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject

class PerformanceAnalyzer {

    fun collectSnapshot(
        webView: WebView,
        onResult: (PerformanceSnapshot) -> Unit
    ) {
        val script = "window.__prismApi ? window.__prismApi.getPerformanceSnapshot() : null;"
        webView.evaluateJavascript(script) { raw ->
            val obj = DOMInspector.parseJsonObjectFromEval(raw) ?: return@evaluateJavascript
            onResult(parsePerformanceSnapshot(obj))
        }
    }

    companion object {
        fun parsePerformanceSnapshot(obj: JSONObject): PerformanceSnapshot {
            val resArr = obj.optJSONArray("resourceTimings") ?: JSONArray()
            val resources = buildList {
                for (i in 0 until resArr.length()) {
                    val r = resArr.optJSONObject(i) ?: continue
                    add(
                        ResourceTimingEntry(
                            name = r.optString("name", ""),
                            initiatorType = r.optString("initiatorType", "other"),
                            durationMs = r.optDouble("durationMs", 0.0),
                            transferSizeBytes = if (r.isNull("transferSizeBytes")) null else r.optLong("transferSizeBytes"),
                            encodedBodySizeBytes = if (r.isNull("encodedBodySizeBytes")) null else r.optLong("encodedBodySizeBytes"),
                            decodedBodySizeBytes = if (r.isNull("decodedBodySizeBytes")) null else r.optLong("decodedBodySizeBytes")
                        )
                    )
                }
            }

            return PerformanceSnapshot(
                navigationDurationMs = obj.optNullableDouble("navigationDurationMs"),
                domContentLoadedMs = obj.optNullableDouble("domContentLoadedMs"),
                ttfbMs = obj.optNullableDouble("ttfbMs"),
                domInteractiveMs = obj.optNullableDouble("domInteractiveMs"),
                transferSizeBytes = obj.optNullableLong("transferSizeBytes"),
                lcpMs = obj.optNullableDouble("lcpMs"),
                clsScore = obj.optNullableDouble("clsScore"),
                jsHeapUsedBytes = obj.optNullableLong("jsHeapUsedBytes"),
                jsHeapTotalBytes = obj.optNullableLong("jsHeapTotalBytes"),
                jsHeapLimitBytes = obj.optNullableLong("jsHeapLimitBytes"),
                jsErrorCount = obj.optInt("jsErrorCount", 0),
                resourceTimings = resources,
                collectedAt = obj.optLong("collectedAt", System.currentTimeMillis())
            )
        }

        private fun JSONObject.optNullableDouble(key: String): Double? =
            if (!has(key) || isNull(key)) null else optDouble(key).takeIf { !it.isNaN() }

        private fun JSONObject.optNullableLong(key: String): Long? =
            if (!has(key) || isNull(key)) null else optLong(key)
    }
}
