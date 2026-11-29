package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long?,
    val publishedAt: String?,
    val isPrerelease: Boolean
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val release: AppReleaseInfo,
        val currentVersion: String
    ) : UpdateCheckResult()

    data class UpToDate(
        val currentVersion: String,
        val latestTag: String?
    ) : UpdateCheckResult()

    data class Error(val message: String) : UpdateCheckResult()

    data object RepoNotConfigured : UpdateCheckResult()
}

/**
 * Checks GitHub Releases API (`releases/latest`) for newer versions of Prism Browser.
 * Runs asynchronously on Dispatchers.IO with short timeouts so cold startup stays fast.
 */
object AppUpdateChecker {

    private val repoSlugRegex = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")

    fun normalizeRepoSlug(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val cleaned = trimmed
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removePrefix("/")
            .substringBefore("/releases")
            .substringBefore("/actions")
            .substringBefore("/issues")
            .substringBefore("?")
            .substringBefore("#")
            .removeSuffix(".git")
            .trimEnd('/')

        val parts = cleaned.split("/").filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val slug = "${parts[0]}/${parts[1]}"
        return if (repoSlugRegex.matches(slug)) slug else null
    }

    /**
     * Compares a remote GitHub release tag/version against the installed app version.
     * Supports formats like `v1.0.5`, `1.0.5`, `v2.1`, `1.0.10`, `v1.0.2-beta.1`.
     */
    fun isNewerVersion(remoteTagOrVersion: String, currentVersion: String): Boolean {
        val remote = parseVersion(remoteTagOrVersion) ?: return false
        val local = parseVersion(currentVersion) ?: return false

        val maxLen = maxOf(remote.numbers.size, local.numbers.size)
        for (i in 0 until maxLen) {
            val r = remote.numbers.getOrElse(i) { 0 }
            val l = local.numbers.getOrElse(i) { 0 }
            if (r != l) return r > l
        }

        // Same numeric core: stable release is newer than a pre-release of the same version.
        if (local.isPrerelease && !remote.isPrerelease) return true
        if (!local.isPrerelease && remote.isPrerelease) return false
        return false
    }

    private data class ParsedVersion(
        val numbers: List<Int>,
        val isPrerelease: Boolean
    )

    private fun parseVersion(raw: String): ParsedVersion? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null

        val withoutBuild = cleaned.substringBefore("+")
        val dashIdx = withoutBuild.indexOf('-')
        val corePart = if (dashIdx >= 0) withoutBuild.substring(0, dashIdx) else withoutBuild
        val prePart = if (dashIdx >= 0) withoutBuild.substring(dashIdx + 1) else ""

        val nums = corePart.split(".")
            .mapNotNull { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull()
            }
        if (nums.isEmpty()) return null

        return ParsedVersion(
            numbers = nums,
            isPrerelease = prePart.isNotBlank()
        )
    }

    suspend fun checkLatestRelease(
        repoInput: String,
        currentVersion: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val repoSlug = normalizeRepoSlug(repoInput) ?: return@withContext UpdateCheckResult.RepoNotConfigured
        val apiUrl = "https://api.github.com/repos/$repoSlug/releases/latest"

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "PrismBrowser/$currentVersion")
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.UpToDate(
                    currentVersion = currentVersion,
                    latestTag = null
                )
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub API returned HTTP $code")
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val release = parseLatestReleaseJson(body)
                ?: return@withContext UpdateCheckResult.Error("Could not parse GitHub release metadata")

            if (!release.isPrerelease && isNewerVersion(release.tagName, currentVersion)) {
                UpdateCheckResult.UpdateAvailable(release = release, currentVersion = currentVersion)
            } else {
                UpdateCheckResult.UpToDate(
                    currentVersion = currentVersion,
                    latestTag = release.tagName
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Unable to reach GitHub Releases")
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Pure-Kotlin parser for GitHub `/releases/latest` JSON payload so both Android runtime
     * and JVM unit tests parse identically without external dependencies.
     */
    fun parseLatestReleaseJson(json: String): AppReleaseInfo? {
        val root = MiniJsonParser(json).parseValue() as? Map<*, *> ?: return null
        val isDraft = root["draft"] as? Boolean ?: false
        if (isDraft) return null

        val tagName = (root["tag_name"] as? String)?.trim().orEmpty()
        val htmlUrl = (root["html_url"] as? String)?.trim().orEmpty()
        if (tagName.isEmpty() || htmlUrl.isEmpty()) return null

        val title = (root["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: tagName
        val releaseNotes = (root["body"] as? String)?.trim().orEmpty()
        val publishedAt = (root["published_at"] as? String)?.trim()
        val isPrerelease = root["prerelease"] as? Boolean ?: false

        val assetsList = (root["assets"] as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            .orEmpty()

        val apkAssets = assetsList.mapNotNull { asset ->
            val name = (asset["name"] as? String)?.trim().orEmpty()
            val url = (asset["browser_download_url"] as? String)?.trim().orEmpty()
            val size = (asset["size"] as? Number)?.toLong()
            if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                Triple(name, url, size)
            } else {
                null
            }
        }

        val preferredApk = apkAssets.firstOrNull { (name, _, _) ->
            name.contains("release", ignoreCase = true)
        } ?: apkAssets.firstOrNull()

        return AppReleaseInfo(
            tagName = tagName,
            versionName = tagName.removePrefix("v").removePrefix("V"),
            title = title,
            releaseNotes = releaseNotes,
            htmlUrl = htmlUrl,
            apkDownloadUrl = preferredApk?.second,
            apkFileName = preferredApk?.first,
            apkSizeBytes = preferredApk?.third,
            publishedAt = publishedAt,
            isPrerelease = isPrerelease
        )
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> null
            }
        }

        private fun parseObject(): Map<String, Any?> {
            val map = linkedMapOf<String, Any?>()
            pos++ // '{'
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                if (pos >= src.length || src[pos] != '"') break
                val key = parseString()
                skipWhitespace()
                if (pos < src.length && src[pos] == ':') pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == '}') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            val list = mutableListOf<Any?>()
            pos++ // '['
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == ']') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return list
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) break
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 <= src.length) {
                                    val hex = src.substring(pos, pos + 4)
                                    hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                    pos += 4
                                }
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun parseBoolean(): Boolean? {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                null
            }
        }

        private fun parseNull(): Any? {
            if (src.startsWith("null", pos)) pos += 4
            return null
        }

        private fun parseNumber(): Number? {
            val start = pos
            while (pos < src.length && src[pos] in "-0123456789.eE+") {
                pos++
            }
            val token = src.substring(start, pos)
            return if (token.contains('.') || token.contains('e') || token.contains('E')) {
                token.toDoubleOrNull()
            } else {
                token.toLongOrNull()
            }
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
