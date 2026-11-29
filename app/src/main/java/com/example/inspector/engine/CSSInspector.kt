package com.example.inspector.engine

import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject

class CSSInspector {

    fun requestCssInspection(
        webView: WebView,
        nodeId: String,
        onResult: (CssInspectionData?) -> Unit
    ) {
        val idJson = JSONObject.quote(nodeId)
        val script = "window.__prismApi ? window.__prismApi.getCssInspection($idJson) : null;"
        webView.evaluateJavascript(script) { raw ->
            val obj = DOMInspector.parseJsonObjectFromEval(raw)
            onResult(obj?.let { parseCssInspection(it) })
        }
    }

    fun setCssProperty(
        webView: WebView,
        nodeId: String,
        propertyName: String,
        propertyValue: String,
        onComplete: (Boolean) -> Unit
    ) {
        val script = "window.__prismApi ? window.__prismApi.setCssProperty(" +
            "${JSONObject.quote(nodeId)}, ${JSONObject.quote(propertyName)}, ${JSONObject.quote(propertyValue)}) : null;"
        webView.evaluateJavascript(script) { raw ->
            val obj = DOMInspector.parseJsonObjectFromEval(raw)
            onComplete(obj?.optBoolean("ok", false) ?: false)
        }
    }

    fun revertCssProperty(
        webView: WebView,
        nodeId: String,
        propertyName: String? = null,
        onComplete: (Boolean) -> Unit
    ) {
        val propArg = if (propertyName != null) JSONObject.quote(propertyName) else "null"
        val script = "window.__prismApi ? window.__prismApi.revertCssProperty(${JSONObject.quote(nodeId)}, $propArg) : null;"
        webView.evaluateJavascript(script) { raw ->
            val obj = DOMInspector.parseJsonObjectFromEval(raw)
            onComplete(obj?.optBoolean("ok", false) ?: false)
        }
    }

    companion object {
        fun parseCssInspection(obj: JSONObject): CssInspectionData {
            val boxObj = obj.optJSONObject("boxModel") ?: JSONObject()
            val boxModel = BoxModelData(
                contentWidth = boxObj.optDouble("contentWidth", 0.0),
                contentHeight = boxObj.optDouble("contentHeight", 0.0),
                paddingTop = boxObj.optString("paddingTop", "0px"),
                paddingRight = boxObj.optString("paddingRight", "0px"),
                paddingBottom = boxObj.optString("paddingBottom", "0px"),
                paddingLeft = boxObj.optString("paddingLeft", "0px"),
                borderTop = boxObj.optString("borderTop", "0px"),
                borderRight = boxObj.optString("borderRight", "0px"),
                borderBottom = boxObj.optString("borderBottom", "0px"),
                borderLeft = boxObj.optString("borderLeft", "0px"),
                marginTop = boxObj.optString("marginTop", "0px"),
                marginRight = boxObj.optString("marginRight", "0px"),
                marginBottom = boxObj.optString("marginBottom", "0px"),
                marginLeft = boxObj.optString("marginLeft", "0px"),
                boxSizing = boxObj.optString("boxSizing", "content-box")
            )

            val inlineArr = obj.optJSONArray("inlineStyles") ?: JSONArray()
            val inlineStyles = parsePropertyArray(inlineArr)

            val rulesArr = obj.optJSONArray("matchedRules") ?: JSONArray()
            val matchedRules = buildList {
                for (i in 0 until rulesArr.length()) {
                    val r = rulesArr.optJSONObject(i) ?: continue
                    add(
                        CssRuleMatch(
                            selector = r.optString("selector", ""),
                            source = r.optString("source", "<style>"),
                            properties = parsePropertyArray(r.optJSONArray("properties") ?: JSONArray())
                        )
                    )
                }
            }

            val computed = parseStringMap(obj.optJSONObject("computedStyles"))
            val inherited = parseStringMap(obj.optJSONObject("inheritedStyles"))

            val overridesObj = obj.optJSONObject("localOverrides") ?: JSONObject()
            val localOverrides = linkedMapOf<String, String?>()
            val overrideKeys = overridesObj.keys()
            while (overrideKeys.hasNext()) {
                val k = overrideKeys.next()
                localOverrides[k] = if (overridesObj.isNull(k)) null else overridesObj.optString(k)
            }

            return CssInspectionData(
                nodeId = obj.optString("nodeId", ""),
                selector = obj.optString("selector", ""),
                boxModel = boxModel,
                inlineStyles = inlineStyles,
                matchedRules = matchedRules,
                computedStyles = computed,
                inheritedStyles = inherited,
                corsRestrictedSheetsCount = obj.optInt("corsRestrictedSheetsCount", 0),
                localOverrides = localOverrides
            )
        }

        private fun parsePropertyArray(arr: JSONArray): List<CssPropertyEntry> = buildList {
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                add(
                    CssPropertyEntry(
                        name = p.optString("name", ""),
                        value = p.optString("value", ""),
                        isImportant = p.optBoolean("isImportant", false),
                        isLocalOverride = p.optBoolean("isLocalOverride", false)
                    )
                )
            }
        }

        private fun parseStringMap(obj: JSONObject?): Map<String, String> {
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
