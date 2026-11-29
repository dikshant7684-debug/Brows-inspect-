package com.example.inspector.engine

import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject

class DOMInspector {

    fun requestDomTree(
        webView: WebView,
        expandedIds: Set<String>,
        searchFilter: String,
        onResult: (List<DomNodeItem>, Set<String>) -> Unit
    ) {
        val idsJson = JSONArray(expandedIds.toList()).toString()
        val filterJson = JSONObject.quote(searchFilter)
        val script = "window.__prismApi ? window.__prismApi.getDomTree($idsJson, $filterJson) : null;"

        webView.evaluateJavascript(script) { raw ->
            val parsed = parseJsonObjectFromEval(raw) ?: return@evaluateJavascript
            val nodesArr = parsed.optJSONArray("nodes") ?: JSONArray()
            val nodes = buildList {
                for (i in 0 until nodesArr.length()) {
                    val obj = nodesArr.optJSONObject(i) ?: continue
                    add(parseDomNodeItem(obj))
                }
            }
            val expandedArr = parsed.optJSONArray("expandedIds")
            val updatedExpanded = if (expandedArr != null) {
                buildSet {
                    for (i in 0 until expandedArr.length()) {
                        expandedArr.optString(i)?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            } else {
                expandedIds
            }
            onResult(nodes, updatedExpanded)
        }
    }

    fun requestElementDetail(
        webView: WebView,
        nodeId: String,
        onResult: (SelectedElementDetail?) -> Unit
    ) {
        val idJson = JSONObject.quote(nodeId)
        val script = "window.__prismApi ? window.__prismApi.getElementDetail($idJson) : null;"
        webView.evaluateJavascript(script) { raw ->
            val obj = parseJsonObjectFromEval(raw)
            onResult(obj?.let { parseSelectedElementDetail(it) })
        }
    }

    fun highlightElement(webView: WebView, nodeId: String) {
        val idJson = JSONObject.quote(nodeId)
        webView.evaluateJavascript("window.__prismApi && window.__prismApi.highlightNode($idJson);", null)
    }

    fun clearHighlight(webView: WebView) {
        webView.evaluateJavascript("window.__prismApi && window.__prismApi.clearHighlight();", null)
    }

    fun setPickerActive(webView: WebView, active: Boolean) {
        webView.evaluateJavascript("window.__prismApi && window.__prismApi.setPickerActive($active);", null)
    }

    fun updateAttribute(
        webView: WebView,
        nodeId: String,
        attrName: String,
        attrValue: String,
        remove: Boolean = false,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val script = "window.__prismApi ? window.__prismApi.updateAttribute(" +
            "${JSONObject.quote(nodeId)}, ${JSONObject.quote(attrName)}, ${JSONObject.quote(attrValue)}, $remove) : null;"
        webView.evaluateJavascript(script) { raw ->
            val obj = parseJsonObjectFromEval(raw)
            val ok = obj?.optBoolean("ok", false) ?: false
            val err = obj?.optString("error")?.takeIf { it.isNotBlank() }
            onComplete(ok, err)
        }
    }

    fun updateTextContent(
        webView: WebView,
        nodeId: String,
        text: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val script = "window.__prismApi ? window.__prismApi.updateTextContent(" +
            "${JSONObject.quote(nodeId)}, ${JSONObject.quote(text)}) : null;"
        webView.evaluateJavascript(script) { raw ->
            val obj = parseJsonObjectFromEval(raw)
            val ok = obj?.optBoolean("ok", false) ?: false
            val err = obj?.optString("error")?.takeIf { it.isNotBlank() }
            onComplete(ok, err)
        }
    }

    companion object {
        fun parseJsonObjectFromEval(raw: String?): JSONObject? {
            if (raw.isNullOrBlank() || raw == "null" || raw == "undefined") return null
            return try {
                if (raw.startsWith("{")) {
                    JSONObject(raw)
                } else if (raw.startsWith("\"") && raw.endsWith("\"")) {
                    val unquoted = JSONObject("{\"v\":$raw}").optString("v")
                    if (unquoted.startsWith("{")) JSONObject(unquoted) else null
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }

        fun parseDomNodeItem(obj: JSONObject): DomNodeItem {
            val classesArr = obj.optJSONArray("classes") ?: JSONArray()
            val classes = buildList {
                for (i in 0 until classesArr.length()) {
                    classesArr.optString(i)?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
            val attrsObj = obj.optJSONObject("attributes") ?: JSONObject()
            val attrs = linkedMapOf<String, String>()
            val keys = attrsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                attrs[k] = attrsObj.optString(k, "")
            }
            return DomNodeItem(
                nodeId = obj.optString("nodeId", ""),
                tagName = obj.optString("tagName", "div"),
                idAttr = obj.optString("idAttr", ""),
                classes = classes,
                attributes = attrs,
                textPreview = obj.optString("textPreview", ""),
                childCount = obj.optInt("childCount", 0),
                depth = obj.optInt("depth", 0),
                isExpanded = obj.optBoolean("isExpanded", false),
                hasChildren = obj.optBoolean("hasChildren", false),
                cssSelector = obj.optString("cssSelector", "")
            )
        }

        fun parseSelectedElementDetail(obj: JSONObject): SelectedElementDetail {
            val classesArr = obj.optJSONArray("classes") ?: JSONArray()
            val classes = buildList {
                for (i in 0 until classesArr.length()) {
                    classesArr.optString(i)?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
            val attrsObj = obj.optJSONObject("attributes") ?: JSONObject()
            val attrs = linkedMapOf<String, String>()
            val keys = attrsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                attrs[k] = attrsObj.optString(k, "")
            }
            val crumbArr = obj.optJSONArray("breadcrumb") ?: JSONArray()
            val crumb = buildList {
                for (i in 0 until crumbArr.length()) {
                    val item = crumbArr.optJSONObject(i) ?: continue
                    add(
                        BreadcrumbNode(
                            nodeId = item.optString("nodeId", ""),
                            label = item.optString("label", "")
                        )
                    )
                }
            }
            return SelectedElementDetail(
                nodeId = obj.optString("nodeId", ""),
                tagName = obj.optString("tagName", ""),
                idAttr = obj.optString("idAttr", ""),
                classes = classes,
                attributes = attrs,
                textContent = obj.optString("textContent", ""),
                outerHtml = obj.optString("outerHtml", ""),
                cssSelector = obj.optString("cssSelector", ""),
                breadcrumb = crumb,
                widthPx = obj.optDouble("widthPx", 0.0),
                heightPx = obj.optDouble("heightPx", 0.0),
                xPx = obj.optDouble("xPx", 0.0),
                yPx = obj.optDouble("yPx", 0.0)
            )
        }
    }
}
