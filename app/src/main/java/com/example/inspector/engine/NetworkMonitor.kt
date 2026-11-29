package com.example.inspector.engine

import android.webkit.WebResourceRequest
import org.json.JSONObject
import java.util.UUID

class NetworkMonitor {

    fun parseBridgeNetworkPayload(jsonStr: String): NetworkRequestEntry? {
        return try {
            val obj = JSONObject(jsonStr)
            val url = obj.optString("url", "")
            if (url.isBlank()) return null

            val rawType = obj.optString("resourceType", "other")
            val resourceType = classifyResourceType(url, rawType)
            val statusCode = if (obj.isNull("status")) null else obj.optInt("status", -1).takeIf { it >= 0 }
            val durationMs = if (obj.isNull("durationMs")) null else obj.optDouble("durationMs", -1.0).takeIf { it >= 0 }
            val sizeBytes = if (obj.isNull("size")) null else obj.optLong("size", -1L).takeIf { it >= 0 }

            NetworkRequestEntry(
                id = UUID.randomUUID().toString(),
                url = url,
                method = obj.optString("method", "GET").uppercase(),
                statusCode = statusCode,
                statusText = obj.optString("statusText", ""),
                resourceType = resourceType,
                durationMs = durationMs,
                responseSizeBytes = sizeBytes,
                requestHeaders = parseHeaderMap(obj.optJSONObject("requestHeaders")),
                responseHeaders = parseHeaderMap(obj.optJSONObject("responseHeaders")),
                requestBodyPreview = if (obj.isNull("requestBodyPreview")) null else obj.optString("requestBodyPreview").takeIf { it.isNotBlank() },
                responsePreview = if (obj.isNull("responsePreview")) null else obj.optString("responsePreview").takeIf { it.isNotBlank() },
                sourceLayer = obj.optString("sourceLayer", "Page Hook"),
                limitationNote = if (obj.isNull("limitationNote")) null else obj.optString("limitationNote").takeIf { it.isNotBlank() },
                timestamp = obj.optLong("ts", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    fun fromWebResourceRequest(request: WebResourceRequest): NetworkRequestEntry {
        val url = request.url?.toString().orEmpty()
        val acceptHeader = request.requestHeaders?.entries
            ?.firstOrNull { it.key.equals("accept", ignoreCase = true) }?.value.orEmpty()
        val resourceType = if (request.isForMainFrame) {
            NetworkResourceType.DOCUMENTS
        } else {
            classifyResourceType(url, acceptHeader)
        }
        return NetworkRequestEntry(
            id = UUID.randomUUID().toString(),
            url = url,
            method = request.method ?: "GET",
            statusCode = null,
            statusText = "",
            resourceType = resourceType,
            durationMs = null,
            responseSizeBytes = null,
            requestHeaders = request.requestHeaders?.toMap() ?: emptyMap(),
            responseHeaders = emptyMap(),
            requestBodyPreview = null,
            responsePreview = null,
            sourceLayer = "WebView Intercept",
            limitationNote = "Observed via WebViewClient.shouldInterceptRequest: Android WebView does not expose HTTP status, response headers, or body for passively observed subresources without replacing Chromium's network stack.",
            timestamp = System.currentTimeMillis()
        )
    }

    fun mergeNetworkEntry(
        existing: List<NetworkRequestEntry>,
        incoming: NetworkRequestEntry
    ): List<NetworkRequestEntry> {
        // Avoid adding a passive Resource Timing entry when Fetch/XHR hook already captured richer details
        if (incoming.sourceLayer == "Resource Timing API") {
            val richerExists = existing.any {
                it.url == incoming.url &&
                    (it.sourceLayer == "Fetch Hook" || it.sourceLayer == "XHR Hook") &&
                    kotlin.math.abs(it.timestamp - incoming.timestamp) < 5000L
            }
            if (richerExists) return existing
        }

        // Correlate a richer Fetch/XHR or Resource Timing entry with an earlier passive WebView Intercept entry
        val matchIdx = existing.indexOfLast {
            it.url == incoming.url &&
                kotlin.math.abs(it.timestamp - incoming.timestamp) < 5000L &&
                it.sourceLayer == "WebView Intercept" &&
                incoming.sourceLayer != "WebView Intercept"
        }
        val updated = if (matchIdx >= 0) {
            val prev = existing[matchIdx]
            val merged = incoming.copy(
                id = prev.id,
                requestHeaders = if (incoming.requestHeaders.isNotEmpty()) incoming.requestHeaders else prev.requestHeaders,
                resourceType = if (incoming.resourceType != NetworkResourceType.OTHER) incoming.resourceType else prev.resourceType
            )
            existing.toMutableList().apply { set(matchIdx, merged) }
        } else {
            // Avoid duplicate Resource Timing entries for the same URL if already captured
            val dupIdx = existing.indexOfLast {
                it.url == incoming.url &&
                    it.sourceLayer == incoming.sourceLayer &&
                    kotlin.math.abs(it.timestamp - incoming.timestamp) < 1500L
            }
            if (dupIdx >= 0) existing else (existing + incoming)
        }
        return if (updated.size > MAX_REQUESTS_PER_TAB) {
            updated.takeLast(MAX_REQUESTS_PER_TAB)
        } else {
            updated
        }
    }

    companion object {
        const val MAX_REQUESTS_PER_TAB = 400

        private val STATIC_ASSET_EXTENSIONS = listOf(
            ".js", ".mjs", ".css", ".png", ".jpg", ".jpeg", ".webp",
            ".gif", ".svg", ".ico", ".avif", ".woff2", ".woff", ".ttf",
            ".otf", ".mp4", ".webm", ".mp3", ".m3u8", ".map"
        )

        private val API_PATH_MARKERS = listOf(
            "/api/", "/api.", "/graphql", "/gql", "/v1/", "/v2/", "/v3/", "/v4/",
            "/rest/", "/rpc/", "/oauth/", "/auth/"
        )

        fun isApiRequest(entry: NetworkRequestEntry): Boolean {
            if (entry.resourceType == NetworkResourceType.API ||
                entry.resourceType == NetworkResourceType.FETCH_XHR ||
                entry.sourceLayer == "Fetch Hook" ||
                entry.sourceLayer == "XHR Hook"
            ) {
                return true
            }

            val methodUpper = entry.method.uppercase()
            if (methodUpper in setOf("POST", "PUT", "PATCH", "DELETE")) {
                return true
            }

            val respContentType = entry.responseHeaders.entries
                .firstOrNull { it.key.equals("content-type", ignoreCase = true) }
                ?.value?.lowercase().orEmpty()
            val reqAccept = entry.requestHeaders.entries
                .firstOrNull { it.key.equals("accept", ignoreCase = true) }
                ?.value?.lowercase().orEmpty()
            val reqContentType = entry.requestHeaders.entries
                .firstOrNull { it.key.equals("content-type", ignoreCase = true) }
                ?.value?.lowercase().orEmpty()

            if (respContentType.contains("application/json") ||
                respContentType.contains("application/problem+json") ||
                respContentType.contains("application/ld+json") ||
                respContentType.contains("application/graphql") ||
                respContentType.contains("text/event-stream") ||
                reqContentType.contains("application/json") ||
                reqContentType.contains("application/graphql") ||
                (reqAccept.contains("application/json") && !reqAccept.contains("text/html"))
            ) {
                return true
            }

            val lowerUrl = entry.url.lowercase()
            val cleanPath = lowerUrl.substringBefore('?').substringBefore('#')
            if (STATIC_ASSET_EXTENSIONS.any { cleanPath.endsWith(it) }) {
                return false
            }

            if (cleanPath.endsWith(".json") || API_PATH_MARKERS.any { cleanPath.contains(it) }) {
                return true
            }

            val host = lowerUrl.substringAfter("://", lowerUrl).substringBefore('/')
            return host.startsWith("api.") || host.contains(".api.")
        }

        fun classifyResourceType(url: String, initiatorOrAccept: String): NetworkResourceType {
            val hint = initiatorOrAccept.lowercase()
            val cleanPath = url.substringBefore('?').substringBefore('#').lowercase()

            return when {
                hint == "fetch" || hint == "xhr" || hint == "xmlhttprequest" -> NetworkResourceType.FETCH_XHR
                hint == "script" || cleanPath.endsWith(".js") || cleanPath.endsWith(".mjs") -> NetworkResourceType.JS
                hint == "css" || hint == "link" && cleanPath.endsWith(".css") || cleanPath.endsWith(".css") -> NetworkResourceType.CSS
                hint == "img" || hint == "image" || hint.contains("image/") ||
                    cleanPath.endsWith(".png") || cleanPath.endsWith(".jpg") || cleanPath.endsWith(".jpeg") ||
                    cleanPath.endsWith(".webp") || cleanPath.endsWith(".gif") || cleanPath.endsWith(".svg") ||
                    cleanPath.endsWith(".ico") || cleanPath.endsWith(".avif") -> NetworkResourceType.IMAGES
                hint == "font" || cleanPath.endsWith(".woff2") || cleanPath.endsWith(".woff") ||
                    cleanPath.endsWith(".ttf") || cleanPath.endsWith(".otf") -> NetworkResourceType.FONTS
                hint == "video" || hint == "audio" || hint == "media" ||
                    cleanPath.endsWith(".mp4") || cleanPath.endsWith(".webm") || cleanPath.endsWith(".mp3") ||
                    cleanPath.endsWith(".m3u8") -> NetworkResourceType.MEDIA
                hint == "navigation" || hint == "document" || hint == "iframe" ||
                    hint.contains("text/html") || cleanPath.endsWith(".html") || cleanPath.endsWith(".htm") -> NetworkResourceType.DOCUMENTS
                else -> NetworkResourceType.OTHER
            }
        }

        private fun parseHeaderMap(obj: JSONObject?): Map<String, String> {
            if (obj == null) return emptyMap()
            val map = linkedMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optString(k, "")
            }
            return map
        }
    }
}
