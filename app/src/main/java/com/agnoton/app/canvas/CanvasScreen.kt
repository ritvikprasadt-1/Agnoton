package com.agnoton.app.canvas

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agnoton.app.BuildConfig
import com.agnoton.app.data.FoundationState
import com.agnoton.design.AgnotonSpacing
import org.json.JSONObject

@Composable
internal fun CanvasScreen(
    data: FoundationState,
    explainers: Explainers,
    initialTopic: String?,
    onTopicUsed: () -> Unit,
    onBack: () -> Unit,
    onAsk: (String) -> Unit,
) {
    var dialogOpen by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<TopicRequest?>(null) }
    var failure by remember { mutableStateOf(false) }
    val model by explainers.state.collectAsStateWithLifecycle()
    val dark = MaterialTheme.colorScheme.background.luminance() < DARK_SURFACE_LUMINANCE
    var checkpoint by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(initialTopic) {
        if (initialTopic != null) {
            request = TopicRequest(initialTopic, false)
            onTopicUsed()
        }
    }
    Column(Modifier.fillMaxSize()) {
        CanvasHeader(onBack) { dialogOpen = true }
        if (failure) {
            Text(
                "The canvas renderer stopped. Open another tab and return to retry.",
                Modifier.padding(AgnotonSpacing.inset),
            )
        } else {
            key(data.preferences.reduceMotion, dark) {
                SceneSurface(
                    reduceMotion = data.preferences.reduceMotion,
                    dark = dark,
                    checkpoint = checkpoint,
                    model = model,
                    request = request,
                    onRequestUsed = { request = null },
                ) { event ->
                    when (event.optString("type")) {
                        "checkpoint" -> checkpoint = validCheckpoint(event)
                        "rendererGone" -> failure = true
                        else -> handleBookEvent(event, explainers, onAsk)
                    }
                }
            }
        }
    }
    if (dialogOpen) {
        TopicDialog(
            saved = data.explainers.map { it.topic },
            allowCloud = data.preferences.allowCloud,
            onClose = { dialogOpen = false },
        ) { topic, share ->
            request = TopicRequest(topic, share)
            dialogOpen = false
        }
    }
}

private fun handleBookEvent(
    event: JSONObject,
    explainers: Explainers,
    onAsk: (String) -> Unit,
) {
    when (event.optString("type")) {
        "generate" -> explainers.open(event.optString("topic"), event.optBoolean("sharePublic"))
        "localSelected" -> explainers.selectLocal()
        "illustrate" -> explainers.illustrate(event.optString("brief"), event.optString("id"))
        "invalidScene" -> explainers.invalid(event.optInt("id"))
        "validScene" -> explainers.validated(event.optInt("id"))
        "ask" ->
            event
                .optString("question")
                .trim()
                .take(TOPIC_LIMIT)
                .takeIf { it.isNotEmpty() }
                ?.let(onAsk)
    }
}

@Composable
private fun CanvasHeader(
    onBack: () -> Unit,
    onNewTopic: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = AgnotonSpacing.inset, end = AgnotonSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small),
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to chat") }
        Text("Canvas", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = onNewTopic) { Text("New topic") }
    }
}

private data class TopicRequest(
    val topic: String,
    val share: Boolean,
)

@Composable
private fun SceneSurface(
    reduceMotion: Boolean,
    dark: Boolean,
    checkpoint: String?,
    model: ExplainerState,
    request: TopicRequest?,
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
    SceneBridge(web, ready, checkpoint, model, request, onRequestUsed, dispatch)
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
        if (!ready) Text("Opening offline canvas…", Modifier.align(Alignment.TopStart).padding(AgnotonSpacing.inset))
    }
}

@Composable
private fun SceneBridge(
    web: WebView,
    ready: Boolean,
    checkpoint: String?,
    model: ExplainerState,
    request: TopicRequest?,
    onRequestUsed: () -> Unit,
    dispatch: SceneDispatch,
) {
    LaunchedEffect(ready, request) {
        if (ready && request != null) {
            web.deliver("topic", "topic" to request.topic, "sharePublic" to request.share)
            onRequestUsed()
        }
    }
    LaunchedEffect(ready) {
        if (ready && request == null && model.id == 0) {
            checkpoint?.let { web.deliver(JSONObject(it).put("type", "restore")) }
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
        if (state.message.isNotBlank()) status(state.message)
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

@Composable
private fun TopicDialog(
    saved: List<String>,
    allowCloud: Boolean,
    onClose: () -> Unit,
    onExplain: (String, Boolean) -> Unit,
) {
    var topic by remember { mutableStateOf("") }
    var share by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("New explainer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.small)) {
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it.take(TOPIC_LIMIT) },
                    label = { Text("Topic") },
                    singleLine = true,
                )
                if (saved.isNotEmpty()) {
                    Text("Cached on this phone", style = MaterialTheme.typography.labelLarge)
                    for (value in saved) TextButton(onClick = { onExplain(value, false) }) { Text(value) }
                }
                if (allowCloud) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = share, onCheckedChange = { share = it })
                        Text("Share the result in the public cache if the topic matches a public article.")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onExplain(topic, share) }, enabled = topic.isNotBlank()) { Text("Explain") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

private fun validCheckpoint(event: JSONObject): String? {
    val lesson = event.optString("lesson")
    val chapter = event.optInt("chapter", -1)
    val elapsed = event.optInt("elapsed", -1)
    val validLesson = lesson.matches(Regex("[a-z0-9-]{1,40}"))
    if (!validLesson || chapter !in 0 until CHAPTER_LIMIT || elapsed !in 0..SCENE_TIME_LIMIT) {
        return null
    }
    return JSONObject()
        .put("lesson", lesson)
        .put("chapter", chapter)
        .put("elapsed", elapsed)
        .toString()
}

private const val CHAPTER_LIMIT = 7
private const val SCENE_TIME_LIMIT = 30_000
private const val SOURCE_URL_LIMIT = 256

private const val DARK_SURFACE_LUMINANCE = 0.5f
