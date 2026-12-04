package com.agnoton.app.agent

import android.annotation.SuppressLint
import android.content.Context
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.text.htmlEncode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.coroutines.resume

internal class HeadlessPageObserver(
    private val context: Context,
    private val host: () -> ViewGroup?,
) : PageObserver {
    override suspend fun observe(page: ReadablePage): PageObservation {
        val snapshot =
            withContext(Dispatchers.Main.immediate) {
                withTimeoutOrNull(SNAPSHOT_TIMEOUT_MS) { load(page) }
            }
        return if (snapshot.isNullOrEmpty()) {
            PageObservation(page, headless = false)
        } else {
            PageObservation(page.copy(paragraphs = snapshot), headless = true)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("ReturnCount")
    private suspend fun load(page: ReadablePage): List<String>? {
        val web =
            try {
                WebView(context)
            } catch (_: RuntimeException) {
                return null
            }
        var rendererGone = false
        val surface = host()?.takeIf { it.isAttachedToWindow }
        try {
            web.alpha = 0f
            web.isFocusable = false
            web.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            surface?.addView(web, 0, ViewGroup.LayoutParams(1, 1))
            web.settings.apply {
                javaScriptEnabled = true
                blockNetworkLoads = true
                allowFileAccess = false
                allowContentAccess = false
                domStorageEnabled = false
            }
            web.webViewClient =
                object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean = true

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ) = WebResourceResponse("text/plain", "UTF-8", null)

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: RenderProcessGoneDetail,
                    ): Boolean {
                        rendererGone = true
                        return true
                    }
                }
            val html = page.paragraphs.joinToString("", prefix = HTML_START) { "<p>${it.htmlEncode()}</p>" }
            web.loadData(Base64.encodeToString(html.encodeToByteArray(), Base64.NO_WRAP), "text/html", "base64")
            while (!rendererGone) {
                val snapshot = decode(web)
                if (snapshot == page.paragraphs) return snapshot
                delay(POLL_INTERVAL_MS)
            }
            return null
        } finally {
            if (!rendererGone) web.stopLoading()
            surface?.removeView(web)
            web.destroy()
        }
    }

    private suspend fun decode(web: WebView): List<String>? =
        suspendCancellableCoroutine { continuation ->
            web.evaluateJavascript(SNAPSHOT_SCRIPT) { value ->
                if (continuation.isActive) {
                    val result =
                        runCatching {
                            val encoded = Json.decodeFromString<String>(value)
                            Json.decodeFromString<List<String>>(encoded)
                        }.getOrNull()
                    continuation.resume(result)
                }
            }
        }
}

private const val SNAPSHOT_TIMEOUT_MS = 4_000L
private const val POLL_INTERVAL_MS = 80L
private const val HTML_START =
    "<!doctype html><meta charset=utf-8>" +
        "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; " +
        "base-uri 'none'; form-action 'none'\">"
private const val SNAPSHOT_SCRIPT = "JSON.stringify(Array.from(document.querySelectorAll('p'), el => el.textContent))"
