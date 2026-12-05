package com.agnoton.app.brain.local

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

class BrainService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engine by lazy { LiteRtLmEngine(applicationContext) }
    private val manager by lazy { ModelManager(applicationContext) }
    private val generations = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private val recent =
        java.util.concurrent.atomic
            .AtomicInteger()
    private val inbox = Messenger(Handler(Looper.getMainLooper(), ::handle))

    override fun onBind(intent: Intent?): IBinder = inbox.binder

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    private fun handle(message: Message): Boolean {
        val tag = message.data.getString(TAG) ?: return false
        val caller = message.replyTo
        val code = message.what
        val payload = message.data.getString(PAYLOAD)
        if (code == CANCEL) {
            generations[tag]?.cancel()
            scope.launch { engine.cancel(tag) }
            return true
        }
        if (caller == null || !validTag(tag)) return false
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                recent.incrementAndGet()
                try {
                    when (code) {
                        LOAD -> load(tag, caller, checkNotNull(payload))
                        UNLOAD -> {
                            engine.unload()
                            answer(tag, caller, End)
                        }
                        GENERATE -> generate(tag, caller)
                        else -> error("Unknown engine operation.")
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: EngineFailure) {
                    answer(tag, caller, failure(error.code, error.message))
                } catch (_: RemoteException) {
                    // The initiating UI process no longer has a callback.
                } catch (_: Exception) {
                    val error = if (code == LOAD) EngineError.LoadFailed else EngineError.GenerationFailed
                    answer(tag, caller, failure(error))
                } catch (_: LinkageError) {
                    answer(tag, caller, failure(EngineError.LoadFailed, "The phone could not load this backend."))
                } finally {
                    generations.remove(tag)
                    val sequence = recent.incrementAndGet()
                    scope.launch {
                        delay(ENGINE_IDLE_MS)
                        if (recent.compareAndSet(sequence, sequence + 1)) engine.unload()
                    }
                }
            }
        if (code == GENERATE) generations[tag] = job
        job.start()
        return true
    }

    private suspend fun load(
        tag: String,
        caller: Messenger,
        payload: String,
    ) {
        val request = Json.decodeFromString<LoadCommand>(payload)
        val model =
            manager.catalog.models.firstOrNull { it.id == request.modelId && it.supported }
                ?: throw EngineFailure(EngineError.Unsupported, "Select a supported model.")
        answer(tag, caller, Wire(info = engine.load(model, request.options), end = true))
    }

    private suspend fun generate(
        tag: String,
        caller: Messenger,
    ) {
        val file = requestFile(this, tag)
        val request =
            try {
                require(file.length() in 1..MAX_REQUEST_BYTES)
                Json.decodeFromString<GenerationRequest>(file.readText())
            } finally {
                file.delete()
            }
        engine.generate(request).collect { event ->
            answer(tag, caller, Wire(event = event))
        }
        answer(tag, caller, End)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == TRIM_MEMORY_RUNNING_CRITICAL) scope.launch { engine.unload() }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

@Serializable
internal data class LoadCommand(
    val modelId: String,
    val options: LoadOptions,
)

@Serializable
internal data class Wire(
    val event: GenerationEvent? = null,
    val info: EngineInfo? = null,
    val end: Boolean = false,
)

internal val End = Wire(end = true)

internal fun failure(
    code: EngineError,
    message: String = "The on-device engine stopped. Retry to reconnect.",
): Wire = Wire(event = GenerationEvent.Error(code, message), end = true)

internal fun answer(
    tag: String,
    caller: Messenger,
    reply: Wire,
) {
    caller.send(
        Message.obtain().apply {
            data =
                Bundle().apply {
                    putString(TAG, tag)
                    putString(PAYLOAD, Json.encodeToString(Wire.serializer(), reply))
                }
        },
    )
}

internal fun validTag(tag: String): Boolean = tag.matches(Regex("[a-zA-Z0-9-]{1,80}"))

internal fun requestFile(
    context: android.content.Context,
    tag: String,
): File {
    require(validTag(tag))
    return File(File(context.cacheDir, "brain-requests").apply { mkdirs() }, "$tag.json")
}

internal const val MAX_REQUEST_BYTES = 48_000_000L
internal const val TAG = "requestId"
internal const val PAYLOAD = "payload"
internal const val LOAD = 1
internal const val UNLOAD = 2
internal const val GENERATE = 3
internal const val CANCEL = 4

private const val ENGINE_IDLE_MS = 180_000L
