package com.agnoton.app.canvas

import androidx.datastore.core.DataStore
import com.agnoton.app.brain.BrainGateway
import com.agnoton.app.brain.GatewayException
import com.agnoton.app.brain.STATUS_UNAUTHORIZED
import com.agnoton.app.brain.local.EngineFailure
import com.agnoton.app.brain.local.GenerationEvent
import com.agnoton.app.brain.local.LocalBrainController
import com.agnoton.app.brain.local.ModelManifest
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.DeviceSession
import com.agnoton.app.data.FoundationState
import com.agnoton.app.data.SavedExplainer
import com.agnoton.app.effectiveGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class IllustrationResult(
    val id: String,
    val base64: String,
    val mime: String,
)

internal data class ExplainerState(
    val id: Int = 0,
    val topic: String = "",
    val lines: List<String> = emptyList(),
    val loading: Boolean = false,
    val message: String = "",
    val illustration: IllustrationResult? = null,
)

@Suppress("TooManyFunctions")
internal class Explainers(
    private val store: DataStore<FoundationState>,
    private val scope: CoroutineScope,
    private val brain: LocalBrainController,
) {
    private val gateway by lazy { BrainGateway() }
    private val mutable = MutableStateFlow(ExplainerState())
    val state = mutable.asStateFlow()
    private var task: Job? = null
    private var imageTask: Job? = null
    private var sequence = 0
    private var validation = CompletableDeferred<Unit>()

    fun open(
        topic: String,
        sharePublic: Boolean,
        context: String = "",
    ) {
        val clean = topic.trim().take(TOPIC_LIMIT)
        if (clean.isBlank()) return
        task?.cancel()
        imageTask?.cancel()
        val id = ++sequence
        validation = CompletableDeferred()
        task =
            scope.launch {
                try {
                    render(id, clean, sharePublic, context)
                } catch (_: TimeoutCancellationException) {
                    finish(id, "The explainer could not be verified by the canvas.")
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: EngineFailure) {
                    finish(id, error.message)
                } catch (error: GatewayException) {
                    finish(id, error.message.orEmpty())
                } catch (_: Exception) {
                    finish(id, "The gateway could not finish this explainer.")
                }
            }
    }

    fun illustrate(
        brief: String,
        id: String,
    ) {
        val clean = brief.trim().take(TOPIC_LIMIT)
        if (clean.isEmpty() || !id.matches(Regex("[a-zA-Z0-9-]{1,40}")) || imageTask?.isActive == true) return
        imageTask =
            scope.launch {
                val data = store.data.first()
                val url = effectiveGateway(data.preferences)
                if (!data.preferences.allowCloud || data.preferences.mode == BrainMode.Private || url.isBlank()) {
                    mutable.value = mutable.value.copy(message = "Enable cloud in Settings to use an image provider.")
                    return@launch
                }
                mutable.value = mutable.value.copy(message = "Generating the image…")
                try {
                    val existing = data.session?.takeIf { it.gateway == url && it.expiresAt > nowSeconds() }
                    val session = existing ?: openSession(url)
                    val image = gateway.illustration(session, clean)
                    mutable.value =
                        mutable.value.copy(
                            message = "",
                            illustration = IllustrationResult(id, image.base64, image.mime),
                        )
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    mutable.value =
                        mutable.value.copy(
                            message = "Image generation is unavailable. The local artwork is still ready.",
                        )
                }
            }
    }

    fun stop() {
        val active = task?.isActive == true || imageTask?.isActive == true
        task?.cancel()
        imageTask?.cancel()
        if (active) mutable.value = mutable.value.copy(loading = false, message = "Generation stopped.")
    }

    fun selectLocal() {
        task?.cancel()
        imageTask?.cancel()
        mutable.value = ExplainerState()
    }

    fun validated(id: Int) {
        if (mutable.value.id == id) validation.complete(Unit)
    }

    fun invalid(id: Int) {
        if (mutable.value.id != id) return
        task?.cancel()
        mutable.value = mutable.value.copy(loading = false, message = "This explainer could not be validated.")
    }

    @Suppress("ReturnCount")
    private suspend fun render(
        id: Int,
        topic: String,
        sharePublic: Boolean,
        context: String,
    ) {
        val data = store.data.first()
        val cached = data.explainers.firstOrNull { context.isBlank() && it.topic.equals(topic, ignoreCase = true) }
        if (cached != null) {
            mutable.value = ExplainerState(id, cached.topic, cached.lines)
            return
        }
        val installed = if (data.preferences.localBrain.enabled) brain.ready() else null
        if (installed != null) {
            mutable.value = ExplainerState(id, topic, loading = true)
            consumeLocal(id, installed, topic, context)
            complete(id, topic, context)
            return
        }
        val url = effectiveGateway(data.preferences)
        if (!data.preferences.allowCloud || data.preferences.mode == BrainMode.Private || url.isBlank()) {
            mutable.value =
                ExplainerState(
                    message = "Install a model in Model Lab or enable a Brain Gateway to create this explainer.",
                )
            return
        }
        mutable.value = ExplainerState(id, topic, loading = true)
        val existing = data.session?.takeIf { it.gateway == url && it.expiresAt > nowSeconds() }
        var session = existing ?: openSession(url)
        try {
            consume(id, session, topic, sharePublic, context)
        } catch (error: GatewayException) {
            if (error.status != STATUS_UNAUTHORIZED || existing == null) throw error
            session = openSession(url)
            consume(id, session, topic, sharePublic, context)
        }
        complete(id, topic, context)
    }

    private suspend fun complete(
        id: Int,
        topic: String,
        context: String,
    ) {
        val completed = mutable.value
        if (completed.id != id || operation(completed.lines.lastOrNull()) != "end") {
            throw IOException("Incomplete explainer")
        }
        withTimeout(VALIDATION_MS) { validation.await() }
        if (context.isBlank()) {
            store.updateData { current ->
                val retained = current.explainers.filterNot { it.topic.equals(topic, ignoreCase = true) }
                current.copy(explainers = (listOf(SavedExplainer(topic, completed.lines)) + retained).take(SAVED_LIMIT))
            }
        }
        finish(id, "")
    }

    @Suppress("CyclomaticComplexMethod")
    private suspend fun consumeLocal(
        id: Int,
        model: ModelManifest,
        topic: String,
        context: String,
    ) {
        val pending = StringBuilder()

        fun append(raw: String) {
            val current = mutable.value
            val line = raw.trim()
            if (line.isBlank() || line == "```" || line == "```json") return
            if (current.id != id || operation(line) !in OPS || current.lines.size >= LINE_LIMIT) {
                throw IOException("The model returned an invalid scene.")
            }
            mutable.value = current.copy(lines = current.lines + line)
        }
        brain.scene(model, topic, context).collect { event ->
            when (event) {
                is GenerationEvent.Token -> {
                    pending.append(event.text)
                    if (pending.length > STREAM_LIMIT) throw IOException("The model scene exceeded the size limit.")
                    var end = pending.indexOf("\n")
                    while (end >= 0) {
                        append(pending.substring(0, end))
                        pending.delete(0, end + 1)
                        end = pending.indexOf("\n")
                    }
                }
                is GenerationEvent.Error -> throw EngineFailure(event.code, event.message)
                GenerationEvent.Done -> if (pending.isNotBlank()) append(pending.toString())
                else -> Unit
            }
        }
    }

    private suspend fun consume(
        id: Int,
        session: DeviceSession,
        topic: String,
        sharePublic: Boolean,
        context: String,
    ) {
        var bytes = 0
        gateway.scene(session, topic, sharePublic, context).collect { line ->
            val current = mutable.value
            bytes += line.encodeToByteArray().size
            if (bytes > STREAM_LIMIT || current.lines.size >= LINE_LIMIT) {
                throw IOException("The explainer exceeds the size limit")
            }
            if (current.id != id || operation(line) !in OPS) throw IOException("Invalid scene stream")
            mutable.value = current.copy(lines = current.lines + line)
        }
    }

    private suspend fun openSession(url: String): DeviceSession {
        val session = gateway.openSession(url)
        store.updateData { if (effectiveGateway(it.preferences) == url) it.copy(session = session) else it }
        return session
    }

    private fun finish(
        id: Int,
        message: String,
    ) {
        val current = mutable.value
        if (current.id == id) {
            mutable.value = current.copy(loading = false, message = message)
        } else if (current.id == 0) {
            mutable.value = current.copy(message = message)
        }
    }
}

private fun operation(line: String?): String? =
    line?.let {
        Json
            .parseToJsonElement(it)
            .jsonObject["op"]
            ?.jsonPrimitive
            ?.content
    }

private fun nowSeconds(): Long = TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis())

internal const val TOPIC_LIMIT = 160
private const val VALIDATION_MS = 10_000L
private const val SAVED_LIMIT = 4
private const val LINE_LIMIT = 440
private const val STREAM_LIMIT = 96_000
private val OPS = setOf("scene", "add", "update", "animate", "narrate", "camera", "end")
