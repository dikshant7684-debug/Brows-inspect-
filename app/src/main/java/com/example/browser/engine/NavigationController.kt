package com.example.browser.engine

import android.net.Uri
import android.webkit.URLUtil
import com.example.data.SearchEngine
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class PageSecurityState {
    INTERNAL,
    SECURE_HTTPS,
    INSECURE_HTTP,
    SSL_ERROR
}

object NavigationController {
    const val HOME_URL = "prism://home"
    const val BLANK_URL = "about:blank"

    private val ALLOWED_WEB_SCHEMES = setOf("http", "https", "about")
    private val EXTERNAL_PROMPT_SCHEMES = setOf("mailto", "tel")
    private val DOMAIN_REGEX = Regex(
        "^(localhost(:\\d{1,5})?(/.*)?|(\\d{1,3}\\.){3}\\d{1,3}(:\\d{1,5})?(/.*)?|([a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,}(:\\d{1,5})?(/.*)?)$"
    )

    fun resolveInputToUrl(rawInput: String, searchEngine: SearchEngine): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return HOME_URL
        if (trimmed.equals(HOME_URL, ignoreCase = true) || trimmed.equals(BLANK_URL, ignoreCase = true)) {
            return trimmed.lowercase()
        }

        val lower = trimmed.lowercase()
        // Block unsafe schemes from omnibox navigation
        if (lower.startsWith("javascript:") || lower.startsWith("file:") || lower.startsWith("content:") || lower.startsWith("data:")) {
            return buildSearchUrl(trimmed, searchEngine)
        }

        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return trimmed
        }

        if (!trimmed.contains(" ") && DOMAIN_REGEX.matches(trimmed)) {
            val isLocal = lower.startsWith("localhost") ||
                lower.startsWith("127.") ||
                lower.startsWith("10.") ||
                lower.startsWith("192.168.")
            val scheme = if (isLocal) "http://" else "https://"
            return "$scheme$trimmed"
        }

        return buildSearchUrl(trimmed, searchEngine)
    }

    fun buildSearchUrl(query: String, searchEngine: SearchEngine): String {
        val encoded = try {
            URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            Uri.encode(query)
        }
        return "${searchEngine.queryUrlPrefix}$encoded"
    }

    fun isAllowedWebNavigation(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (url == HOME_URL || url == BLANK_URL) return true
        val scheme = extractScheme(url) ?: return false
        return scheme in ALLOWED_WEB_SCHEMES
    }

    fun isExternalPromptScheme(url: String?): Boolean {
        val scheme = extractScheme(url) ?: return false
        return scheme in EXTERNAL_PROMPT_SCHEMES
    }

    fun isSafeDownloadUrl(url: String?): Boolean {
        val scheme = extractScheme(url) ?: return false
        return scheme == "http" || scheme == "https"
    }

    fun extractScheme(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return try {
            URI(url).scheme?.lowercase()
        } catch (_: Exception) {
            url.substringBefore(':', missingDelimiterValue = "").lowercase().ifBlank { null }
        }
    }

    fun extractDisplayHost(url: String): String {
        if (url == HOME_URL) return ""
        if (url == BLANK_URL) return BLANK_URL
        return try {
            val uri = URI(url)
            val host = uri.host ?: return url
            host.removePrefix("www.")
        } catch (_: Exception) {
            url
        }
    }

    fun extractOrigin(url: String): String {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase() ?: return url
            val host = uri.host ?: return url
            val portPart = if (uri.port != -1) ":${uri.port}" else ""
            "$scheme://$host$portPart"
        } catch (_: Exception) {
            url
        }
    }

    fun classifySecurityState(url: String, hasSslError: Boolean): PageSecurityState {
        if (hasSslError) return PageSecurityState.SSL_ERROR
        if (url == HOME_URL || url == BLANK_URL) return PageSecurityState.INTERNAL
        return when (extractScheme(url)) {
            "https" -> PageSecurityState.SECURE_HTTPS
            "http" -> PageSecurityState.INSECURE_HTTP
            else -> PageSecurityState.INTERNAL
        }
    }

    fun sanitizeFileName(rawName: String?, fallbackUrl: String, mimeType: String? = null): String {
        val candidate = rawName?.takeIf { it.isNotBlank() }
            ?: runCatching { URLUtil.guessFileName(fallbackUrl, null, mimeType) }.getOrNull()
            ?: fallbackUrl.substringAfterLast('/').substringBefore('?').ifBlank { "download.bin" }

        val stripped = candidate
            .replace("../", "")
            .replace("..\\", "")
            .replace('\\', '_')
            .replace('/', '_')
            .replace("..", "_")
            .replace("\u0000", "")
            .trim()
            .take(120)

        return stripped.ifBlank { "download_${System.currentTimeMillis()}.bin" }
    }
}
