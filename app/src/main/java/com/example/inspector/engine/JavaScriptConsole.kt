package com.example.inspector.engine

import android.webkit.ConsoleMessage
import android.webkit.WebView
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

class JavaScriptConsole {
    private val idGenerator = AtomicLong(1L)

    fun evaluateInPage(
        webView: WebView,
        expression: String,
        onResult: (ConsoleLogEntry) -> Unit
    ) {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return

        val quotedExpr = JSONObject.quote(trimmed)
        val script = """
            (function() {
              if (window.__prismApi && window.__prismApi.evalConsole) {
                return window.__prismApi.evalConsole($quotedExpr);
              }
              try {
                var r = (0, eval)($quotedExpr);
                return { ok: true, output: String(r) };
              } catch (e) {
                return { ok: false, output: String(e) };
              }
            })();
        """.trimIndent()

        webView.evaluateJavascript(script) { raw ->
            val obj = DOMInspector.parseJsonObjectFromEval(raw)
            val ok = obj?.optBoolean("ok", true) ?: true
            val output = obj?.optString("output") ?: (raw ?: "undefined")
            onResult(
                ConsoleLogEntry(
                    id = idGenerator.getAndIncrement(),
                    level = if (ok) ConsoleLogLevel.RESULT else ConsoleLogLevel.ERROR,
                    message = output,
                    source = "console.eval",
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    fun createCommandEntry(expression: String): ConsoleLogEntry =
        ConsoleLogEntry(
            id = idGenerator.getAndIncrement(),
            level = ConsoleLogLevel.COMMAND,
            message = expression.trim(),
            source = "input",
            timestamp = System.currentTimeMillis()
        )

    fun parseBridgeConsolePayload(jsonStr: String): ConsoleLogEntry? {
        return try {
            val obj = JSONObject(jsonStr)
            val level = when (obj.optString("level", "log").lowercase()) {
                "info" -> ConsoleLogLevel.INFO
                "warn", "warning" -> ConsoleLogLevel.WARN
                "error" -> ConsoleLogLevel.ERROR
                "debug" -> ConsoleLogLevel.DEBUG
                else -> ConsoleLogLevel.LOG
            }
            val line = obj.optInt("line", 0).takeIf { it > 0 }
            ConsoleLogEntry(
                id = idGenerator.getAndIncrement(),
                level = level,
                message = obj.optString("message", ""),
                source = obj.optString("source", ""),
                lineNumber = line,
                timestamp = obj.optLong("ts", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    fun fromChromeConsoleMessage(message: ConsoleMessage): ConsoleLogEntry {
        val level = when (message.messageLevel()) {
            ConsoleMessage.MessageLevel.ERROR -> ConsoleLogLevel.ERROR
            ConsoleMessage.MessageLevel.WARNING -> ConsoleLogLevel.WARN
            ConsoleMessage.MessageLevel.DEBUG -> ConsoleLogLevel.DEBUG
            ConsoleMessage.MessageLevel.TIP -> ConsoleLogLevel.INFO
            else -> ConsoleLogLevel.LOG
        }
        return ConsoleLogEntry(
            id = idGenerator.getAndIncrement(),
            level = level,
            message = message.message() ?: "",
            source = message.sourceId() ?: "",
            lineNumber = message.lineNumber().takeIf { it > 0 },
            timestamp = System.currentTimeMillis()
        )
    }

    companion object {
        const val MAX_LOGS_PER_TAB = 500
    }
}
