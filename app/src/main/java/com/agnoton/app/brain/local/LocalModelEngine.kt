package com.agnoton.app.brain.local

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class LocalBrainFlags(
    val enabled: Boolean = false,
    val labModels: Boolean = false,
    val showLab: Boolean = false,
    val npu: Boolean = false,
)

internal enum class Capability {
    TEXT,
    VISION_IN,
    AUDIO_IN,
    TOOL_CALLS,
    STRUCTURED_OUTPUT,
    THINKING,
    EMBEDDINGS,
    SPECULATIVE_DECODING,
}

@Serializable
internal enum class Structure { NONE, SCHEMA, GRAMMAR }

@Serializable
internal enum class ModelBackend { CPU, GPU, NPU }

@Serializable
internal enum class MessageRole { System, User, Model }

@Serializable
internal sealed interface Part {
    @Serializable
    data class Text(
        val text: String,
    ) : Part

    @Serializable
    data class Image(
        val path: String? = null,
        val bytes: ByteArray? = null,
        val visualTokenBudget: Int = 280,
    ) : Part

    @Serializable
    data class Audio(
        val bytes: ByteArray,
        val format: String = "wav",
    ) : Part
}

@Serializable
internal data class ModelMessage(
    val role: MessageRole,
    val parts: List<Part>,
)

@Serializable
internal data class Sampling(
    val temperature: Double = 1.0,
    val topP: Double = 0.95,
    val topK: Int = 64,
)

@Serializable
internal sealed interface Output {
    @Serializable
    data object None : Output

    @Serializable
    data class JsonSchema(
        val schema: String,
    ) : Output

    @Serializable
    data class Grammar(
        val grammar: String,
    ) : Output
}

@Serializable
internal data class ToolSpec(
    val name: String,
    val description: String,
    val parametersJson: String,
)

@Serializable
internal data class GenerationRequest(
    val requestId: String,
    val messages: List<ModelMessage>,
    val sampling: Sampling = Sampling(),
    val maxTokens: Int = 512,
    val thinking: Boolean = false,
    val output: Output = Output.None,
    val tools: List<ToolSpec> = emptyList(),
    val stopSequences: List<String> = emptyList(),
    val deadlineMs: Long = System.currentTimeMillis() + DEFAULT_DEADLINE_MS,
)

@Serializable
internal enum class EngineError { Busy, Deadline, Cancelled, Unsupported, LoadFailed, EngineCrashed, GenerationFailed }

@Serializable
internal sealed interface GenerationEvent {
    @Serializable
    data class Token(
        val text: String,
    ) : GenerationEvent

    @Serializable
    data class ToolCall(
        val name: String,
        val argumentsJson: String,
    ) : GenerationEvent

    @Serializable
    data class Usage(
        val prefillTokens: Long?,
        val decodeTokens: Long?,
        val prefillPerSecond: Double?,
        val decodePerSecond: Double?,
    ) : GenerationEvent

    @Serializable
    data object Done : GenerationEvent

    @Serializable
    data class Error(
        val code: EngineError,
        val message: String,
    ) : GenerationEvent
}

@Serializable
internal data class LoadOptions(
    val backend: ModelBackend = ModelBackend.GPU,
    val mtp: Boolean = false,
    val benchmark: Boolean = false,
    val allowNpu: Boolean = false,
)

@Serializable
internal data class EngineInfo(
    val modelId: String,
    val backend: ModelBackend,
    val loadMs: Long,
    val pssKiB: Int? = null,
)

internal interface LocalModelEngine {
    suspend fun load(
        model: ModelManifest,
        options: LoadOptions,
    ): EngineInfo

    suspend fun unload()

    fun generate(request: GenerationRequest): Flow<GenerationEvent>

    suspend fun cancel(requestId: String)

    val capabilities: Set<Capability>
    val structuredOutput: Structure

    fun memoryEstimate(model: ModelManifest): Long

    fun info(): EngineInfo?
}

internal interface EngineHost : LocalModelEngine

internal class InProcessEngineHost(
    engine: LocalModelEngine,
) : EngineHost,
    LocalModelEngine by engine

internal class EngineFailure(
    val code: EngineError,
    override val message: String,
) : IllegalStateException(message)

internal abstract class QueuedEngine : LocalModelEngine {
    protected val engineLock = Mutex()
    private val requests = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    override suspend fun cancel(requestId: String) {
        requests[requestId]?.complete(Unit)
    }

    override fun generate(request: GenerationRequest): Flow<GenerationEvent> =
        channelFlow {
            val cancelled = CompletableDeferred<Unit>()
            if (requests.putIfAbsent(request.requestId, cancelled) != null) {
                send(GenerationEvent.Error(EngineError.Busy, "A request already uses this ID."))
                return@channelFlow
            }
            try {
                val outcome = execute(request, cancelled)
                send(outcome)
            } catch (error: CancellationException) {
                throw error
            } catch (error: EngineFailure) {
                send(GenerationEvent.Error(error.code, error.message))
            } catch (_: Exception) {
                send(GenerationEvent.Error(EngineError.GenerationFailed, "The local model could not finish."))
            } finally {
                requests.remove(request.requestId, cancelled)
            }
        }

    private suspend fun ProducerScope<GenerationEvent>.execute(
        request: GenerationRequest,
        cancelled: CompletableDeferred<Unit>,
    ): GenerationEvent =
        withTimeoutOrNull((request.deadlineMs - System.currentTimeMillis()).coerceIn(1L, MAX_DEADLINE_MS)) {
            if (request.deadlineMs <= System.currentTimeMillis()) {
                return@withTimeoutOrNull GenerationEvent.Error(EngineError.Deadline, "The local request expired.")
            }
            val running = async { engineLock.withLock { stream(request) { send(it) } } }
            select<GenerationEvent> {
                cancelled.onAwait {
                    running.cancel()
                    GenerationEvent.Error(EngineError.Cancelled, "Stopped.")
                }
                running.onAwait { GenerationEvent.Done }
            }
        } ?: GenerationEvent.Error(EngineError.Deadline, "The local request expired.")

    protected abstract suspend fun stream(
        request: GenerationRequest,
        emit: suspend (GenerationEvent) -> Unit,
    )

    override fun memoryEstimate(model: ModelManifest): Long = model.files.sumOf { it.sizeBytes } + GIB
}

private const val DEFAULT_DEADLINE_MS = 90_000L
internal const val MAX_DEADLINE_MS = 300_000L
