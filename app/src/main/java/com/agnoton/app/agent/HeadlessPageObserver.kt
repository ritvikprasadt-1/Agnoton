package com.agnoton.app.agent

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.coroutines.resume

internal class HeadlessPageObserver(
    private val context: Context,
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
    private suspend fun load(page: ReadablePage): List<String>? {
        val web =
            try {
                WebView(context)
            } catch (_: RuntimeException) {
                return null
            }
        try {
            web.settings.apply {
                javaScriptEnabled = true
                blockNetworkLoads = true
                allowFileAccess = false
                allowContentAccess = false
                domStorageEnabled = false
            }
            return suspendCancellableCoroutine { continuation ->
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
                            if (continuation.isActive) continuation.resume(null)
                            return true
                        }

                        override fun onPageFinished(
                            view: WebView,
                            url: String,
                        ) {
                            if (url != SNAPSHOT_ORIGIN || !continuation.isActive) return
                            view.evaluateJavascript(SNAPSHOT_SCRIPT) { value ->
                                if (continuation.isActive) {
                                    val snapshot =
                                        runCatching {
                                            Json.decodeFromString<List<String>>(value)
                                        }.getOrNull()
                                    continuation.resume(snapshot?.takeIf { it == page.paragraphs })
                                }
                            }
                        }
                    }
                val html =
                    page.paragraphs.joinToString("", prefix = HTML_START) {
                        "<p>${TextUtils.htmlEncode(it)}</p>"
                    }
                web.loadDataWithBaseURL(SNAPSHOT_ORIGIN, html, "text/html", "UTF-8", null)
            }
        } finally {
            web.stopLoading()
            web.destroy()
        }
    }
}

private const val SNAPSHOT_TIMEOUT_MS = 2_400L
private const val SNAPSHOT_ORIGIN = "https://appassets.androidplatform.net/research/"
private const val HTML_START =
    "<!doctype html><meta charset=utf-8>" +
        "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; " +
        "base-uri 'none'; form-action 'none'\">"
private const val SNAPSHOT_SCRIPT = "Array.from(document.querySelectorAll('p'), el => el.textContent)"
