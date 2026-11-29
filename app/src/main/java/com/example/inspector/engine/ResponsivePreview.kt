package com.example.inspector.engine

import android.webkit.WebView

class ResponsivePreview {

    fun applyViewportToWebView(webView: WebView, state: ResponsiveViewportState) {
        val settings = webView.settings
        if (!state.isEmulating) {
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            webView.setInitialScale(0)
            webView.evaluateJavascript(
                "window.__prismApi && window.__prismApi.applyViewportMeta(0, 1.0);",
                null
            )
        } else {
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            val scaleFactor = (state.zoomPercent / 100f).coerceIn(0.25f, 2.0f)
            webView.setInitialScale(state.zoomPercent.coerceIn(25, 200))
            webView.evaluateJavascript(
                "window.__prismApi && window.__prismApi.applyViewportMeta(${state.effectiveWidthDp}, $scaleFactor);",
                null
            )
        }
    }

    fun applyPreset(current: ResponsiveViewportState, preset: ResponsivePreset): ResponsiveViewportState {
        return when (preset) {
            ResponsivePreset.NATIVE -> ResponsiveViewportState(preset = ResponsivePreset.NATIVE)
            ResponsivePreset.CUSTOM -> current.copy(
                preset = ResponsivePreset.CUSTOM,
                widthDp = if (current.widthDp in 240..2560) current.widthDp else preset.widthDp,
                heightDp = if (current.heightDp in 320..2560) current.heightDp else preset.heightDp
            )
            else -> ResponsiveViewportState(
                preset = preset,
                widthDp = preset.widthDp,
                heightDp = preset.heightDp,
                isLandscape = false,
                zoomPercent = current.zoomPercent,
                dpr = preset.dpr
            )
        }
    }

    fun updateCustomDimensions(
        current: ResponsiveViewportState,
        widthDp: Int,
        heightDp: Int
    ): ResponsiveViewportState {
        return current.copy(
            preset = ResponsivePreset.CUSTOM,
            widthDp = widthDp.coerceIn(240, 2560),
            heightDp = heightDp.coerceIn(320, 2560)
        )
    }

    fun toggleOrientation(current: ResponsiveViewportState): ResponsiveViewportState {
        if (!current.isEmulating) return current
        return current.copy(isLandscape = !current.isLandscape)
    }

    fun updateZoom(current: ResponsiveViewportState, zoomPercent: Int): ResponsiveViewportState {
        return current.copy(zoomPercent = zoomPercent.coerceIn(25, 200))
    }
}
