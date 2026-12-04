package com.agnoton.app.canvas

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.agnoton.app.BuildConfig
import org.json.JSONException
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
internal fun openSceneWeb(
    context: Context,
    reduceMotion: Boolean,
    dark: Boolean,
    onEvent: (JSONObject) -> Unit,
): WebView {
    val local = WebViewAssetLoader.AssetsPathHandler(context)
    val assets =
        WebViewAssetLoader
            .Builder()
            .addPathHandler("/assets/explainer/") { path ->
                local.handle("explainer/$path")?.also {
                    if (path.endsWith(".mjs")) it.mimeType = "application/javascript"
                }
            }.build()
    if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)
    return WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.blockNetworkLoads = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.domStorageEnabled = false
        settings.setSupportMultipleWindows(false)
        webViewClient =
            object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest,
                ): WebResourceResponse =
                    assets.shouldInterceptRequest(request.url)
                        ?: WebResourceResponse("text/plain", "UTF-8", HTTP_FORBIDDEN, "Forbidden", emptyMap(), null)

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean = true

                override fun onRenderProcessGone(
                    view: WebView,
                    detail: RenderProcessGoneDetail,
                ): Boolean {
                    onEvent(JSONObject().put("type", "rendererGone"))
                    return true
                }
            }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(this, "Agnoton", setOf(CANVAS_ORIGIN)) { _, message, origin, main, _ ->
                if (main && origin.toString() == CANVAS_ORIGIN) {
                    val text = message.data
                    if (text != null && text.length <= MAX_EVENT_TEXT) {
                        val event =
                            try {
                                JSONObject(text)
                            } catch (_: JSONException) {
                                null
                            }
                        if (event != null) onEvent(event)
                    }
                }
            }
        }
        loadUrl(canvasAddress(reduceMotion, dark))
    }
}

private fun canvasAddress(
    reduceMotion: Boolean,
    dark: Boolean,
): String {
    val motion = if (reduceMotion) "reduce" else "default"
    val profile = if (BuildConfig.DEBUG) "1" else "0"
    val theme = if (dark) "dark" else "light"
    val examples = if (BuildConfig.CANVAS_EXAMPLES) "1" else "0"
    return "$CANVAS_ORIGIN/assets/explainer/index.html" +
        "?book=1&examples=$examples&motion=$motion&profile=$profile&theme=$theme"
}

internal fun WebView.deliver(
    type: String,
    vararg data: Pair<String, Any>,
) {
    val payload = JSONObject().put("type", type)
    for ((key, value) in data) payload.put(key, value)
    deliver(payload)
}

internal fun WebView.deliver(payload: JSONObject) {
    evaluateJavascript("window.CanvasHost?.request(" + JSONObject.quote(payload.toString()) + ")", null)
}

private const val HTTP_FORBIDDEN = 403
private const val CANVAS_ORIGIN = "https://appassets.androidplatform.net"
private const val MAX_EVENT_TEXT = 2_620_000
