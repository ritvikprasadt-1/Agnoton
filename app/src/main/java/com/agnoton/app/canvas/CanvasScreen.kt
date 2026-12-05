package com.agnoton.app.canvas

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.agnoton.app.BuildConfig
import com.agnoton.app.companion.StopAll
import com.agnoton.app.data.SavedBoard
import com.agnoton.design.AgnotonSpacing
import org.json.JSONObject

@Composable
internal fun SceneSurface(
    reduceMotion: Boolean,
    dark: Boolean,
    board: SavedBoard?,
    model: ExplainerState,
    request: BoardRequest?,
    onRequestUsed: () -> Unit,
    onEvent: (JSONObject) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val event by rememberUpdatedState(onEvent)
    var ready by remember { mutableStateOf(false) }
    val dispatch = remember { SceneDispatch(context) }
    val voice = remember { CanvasVoice(context, dispatch::range, dispatch::status) }
    val exports = remember { CanvasExports(context, scope, dispatch::status) }
    val web =
        remember {
            openSceneWeb(context, reduceMotion, dark) { message ->
                when (message.optString("type")) {
                    "ready" -> {
                        ready = true
                        if (BuildConfig.DEBUG) {
                            Log.i("AgnotonCanvas", "Bundled scene ready in " + dispatch.elapsed() + " ms")
                        }
                    }
                    else -> routeCanvasEvent(message, voice, exports, dispatch, event)
                }
            }.also { dispatch.view = it }
        }

    DisposableEffect(web) {
        onDispose {
            voice.close()
            exports.close()
            dispatch.view = null
            web.stopLoading()
            web.destroy()
        }
    }
    LaunchedEffect(web) {
        StopAll.events.collect {
            voice.pause()
            exports.close()
            web.deliver("pause")
        }
    }
    SceneBridge(web, ready, board, model, request, onRequestUsed, dispatch)
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
        if (!ready) Text("Opening offline canvas…", Modifier.align(Alignment.TopStart).padding(AgnotonSpacing.inset))
    }
}

@Composable
private fun SceneBridge(
    web: WebView,
    ready: Boolean,
    board: SavedBoard?,
    model: ExplainerState,
    request: BoardRequest?,
    onRequestUsed: () -> Unit,
    dispatch: SceneDispatch,
) {
    LaunchedEffect(ready) {
        if (ready && board != null && board.snapshot.isNotBlank()) {
            web.deliver("restoreBoard", "snapshot" to board.snapshot, "page" to board.page, "elapsed" to board.elapsed)
        }
    }
    LaunchedEffect(ready, request) {
        if (ready && request != null && request.boardId == board?.id) {
            web.deliver(request.action, "topic" to request.topic)
            onRequestUsed()
        }
    }
    LaunchedEffect(ready, model) { if (ready) dispatch.sync(model) }
    LaunchedEffect(ready, model.illustration) {
        if (ready) {
            model.illustration?.let {
                web.deliver("illustrationResult", "id" to it.id, "base64" to it.base64, "mime" to it.mime)
            }
        }
    }
}

private fun routeCanvasEvent(
    message: JSONObject,
    voice: CanvasVoice,
    exports: CanvasExports,
    dispatch: SceneDispatch,
    onEvent: (JSONObject) -> Unit,
) {
    when (message.optString("type")) {
        "speak" -> voice.speak(message.optString("text"), message.optDouble("rate", 1.0).toFloat())
        "pause" -> voice.pause()
        "export", "videoStart", "videoFrame", "videoEnd", "videoCancel" -> exports.receive(message)
        "profile" -> if (BuildConfig.DEBUG) Log.i("AgnotonCanvas", "Frame profile " + message.toString())
        "source" -> dispatch.openSource(message.optString("url"))
        else -> onEvent(message)
    }
}

private class SceneDispatch(
    private val context: Context,
) {
    private val start = SystemClock.elapsedRealtime()
    var view: WebView? = null
    private var id = 0
    private var delivered = 0

    fun elapsed(): Long = SystemClock.elapsedRealtime() - start

    fun sync(state: ExplainerState) {
        if (id != state.id) {
            id = state.id
            delivered = 0
            if (id != 0) view?.deliver("begin", "topic" to state.topic, "id" to state.id)
        }
        for (line in state.lines.drop(delivered)) view?.deliver("line", "line" to line)
        delivered = state.lines.size
        if (state.message.isNotBlank()) {
            view?.deliver("status", "text" to state.message, "failed" to (!state.loading && state.id != 0))
        }
    }

    fun range(
        start: Int,
        end: Int,
    ) {
        view?.deliver("range", "start" to start, "end" to end)
    }

    fun status(text: String) {
        view?.deliver("status", "text" to text)
    }

    fun openSource(input: String) {
        val uri = input.take(SOURCE_URL_LIMIT).toUri()
        if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null) return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            status("No browser is available for this source.")
        }
    }
}

private const val SOURCE_URL_LIMIT = 256
