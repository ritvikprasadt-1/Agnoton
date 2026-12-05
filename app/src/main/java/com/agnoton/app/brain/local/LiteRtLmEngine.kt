package com.agnoton.app.brain.local

import android.content.Context
import android.os.Debug
import android.os.SystemClock
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.ai.edge.litertlm.tool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.json.JSONObject
import java.io.File

internal class LiteRtLmEngine(
    context: Context,
) : LiteRtMappingEngine(NativeRuntime(context))

internal interface ModelRuntime {
    suspend fun load(
        model: ModelManifest,
        options: LoadOptions,
    ): EngineInfo

    suspend fun close()

    suspend fun stream(
        request: GenerationRequest,
        emit: suspend (GenerationEvent) -> Unit,
    )
}

internal open class LiteRtMappingEngine(
    private val runtime: ModelRuntime,
) : QueuedEngine() {
    @Volatile
    private var loaded: EngineInfo? = null
    private var loadOptions: LoadOptions? = null

    override val capabilities: Set<Capability>
        get() = LITERT_CAPABILITIES

    override val structuredOutput: Structure
        get() = Structure.SCHEMA

    override suspend fun load(
        model: ModelManifest,
        options: LoadOptions,
    ): EngineInfo =
        engineLock.withLock {
            val current = loaded
            if (current?.modelId == model.id && options == loadOptions) return@withLock current
            runtime.close()
            loaded = null
            runtime.load(model, options).also {
                loadOptions = options
                loaded = it
            }
        }

    override suspend fun unload() {
        engineLock.withLock {
            runtime.close()
            loaded = null
        }
    }

    override fun info(): EngineInfo? = loaded

    override suspend fun stream(
        request: GenerationRequest,
        emit: suspend (GenerationEvent) -> Unit,
    ) {
        if (loaded == null) throw EngineFailure(EngineError.LoadFailed, "Load a model first.")
        runtime.stream(mapLiteRtRequest(request), emit)
    }
}

internal val LITERT_CAPABILITIES =
    setOf(
        Capability.TEXT,
        Capability.VISION_IN,
        Capability.AUDIO_IN,
        Capability.TOOL_CALLS,
        Capability.STRUCTURED_OUTPUT,
        Capability.THINKING,
        Capability.SPECULATIVE_DECODING,
    )

@Suppress("MagicNumber")
internal fun mapLiteRtRequest(request: GenerationRequest): GenerationRequest {
    val parts = request.messages.flatMap { it.parts }
    val budgets = parts.filterIsInstance<Part.Image>().map { it.visualTokenBudget }.toSet()
    val unavailable =
        request.output is Output.Grammar ||
            budgets.size > 1 ||
            budgets.any { it !in setOf(70, 140, 280, 560, 1120) } ||
            parts.filterIsInstance<Part.Audio>().any { it.format.lowercase() != "wav" }
    if (unavailable) throw EngineFailure(EngineError.Unsupported, "LiteRT does not support this request mode.")
    require(request.messages.size in 1..64 && request.messages.last().role == MessageRole.User)
    require(parts.isNotEmpty() && parts.size <= 96 && request.maxTokens in 1..2048)
    require(request.stopSequences.size <= 8 && request.stopSequences.all { it.length in 1..80 })
    require(
        request.tools.size <= 16 &&
            request.tools
                .map { it.name }
                .distinct()
                .size == request.tools.size,
    )
    require(parts.filterIsInstance<Part.Image>().all { (it.path == null) != (it.bytes == null) })
    return request.copy(
        messages =
            request.messages.map { message ->
                message.copy(
                    parts =
                        message.parts.sortedBy { part ->
                            when (part) {
                                is Part.Image -> 0
                                is Part.Text -> 1
                                is Part.Audio -> 2
                            }
                        },
                )
            },
    )
}

@OptIn(ExperimentalApi::class)
private class NativeRuntime(
    private val context: Context,
) : ModelRuntime {
    private val manager = ModelManager(context)
    private var engine: Engine? = null
    private var options: LoadOptions = LoadOptions()
    private var checkpoint: ModelManifest? = null

    override suspend fun load(
        model: ModelManifest,
        options: LoadOptions,
    ): EngineInfo =
        withContext(Dispatchers.IO) {
            val profile = DeviceProfiler(context).profile()
            if (!profile.fits(model.files.sumOf { it.sizeBytes } + GIB)) {
                throw EngineFailure(EngineError.LoadFailed, "Free memory before loading this model.")
            }
            if (options.backend == ModelBackend.NPU && !options.allowNpu) {
                throw EngineFailure(EngineError.Unsupported, "Enable experimental NPU in Model Lab first.")
            }
            val file = manager.checkedFile(model)
            val start = SystemClock.elapsedRealtime()
            ExperimentalFlags.enableSpeculativeDecoding = options.mtp
            ExperimentalFlags.enableBenchmark = options.benchmark
            val realized =
                when {
                    options.backend != ModelBackend.GPU -> {
                        engine = open(model, file, options.backend)
                        options.backend
                    }
                    else -> loadGpuOrCpu(model, file)
                }
            this@NativeRuntime.options = options
            checkpoint = model
            EngineInfo(model.id, realized, SystemClock.elapsedRealtime() - start, Debug.getPss().toInt())
        }

    @Suppress("TooGenericExceptionCaught")
    private fun loadGpuOrCpu(
        model: ModelManifest,
        file: File,
    ): ModelBackend =
        try {
            engine = open(model, file, ModelBackend.GPU)
            ModelBackend.GPU
        } catch (_: Exception) {
            engine = open(model, file, ModelBackend.CPU)
            ModelBackend.CPU
        } catch (_: LinkageError) {
            engine = open(model, file, ModelBackend.CPU)
            ModelBackend.CPU
        }

    @Suppress("TooGenericExceptionCaught")
    private fun open(
        model: ModelManifest,
        file: File,
        backend: ModelBackend,
    ): Engine {
        val device =
            when (backend) {
                ModelBackend.GPU -> Backend.GPU()
                ModelBackend.CPU -> Backend.CPU()
                ModelBackend.NPU -> Backend.NPU(context.applicationInfo.nativeLibraryDir)
            }
        val config =
            EngineConfig(
                modelPath = file.path,
                backend = device,
                visionBackend = Backend.CPU().takeIf { "VISION_IN" in model.modalities },
                audioBackend = Backend.CPU().takeIf { "AUDIO_IN" in model.modalities },
                maxNumTokens = model.contextTokens,
                cacheDir = File(context.cacheDir, "litert-${model.id}").apply { mkdirs() }.path,
            )
        val instance = Engine(config)
        try {
            instance.initialize()
            return instance
        } catch (error: Exception) {
            instance.close()
            throw error
        } catch (error: LinkageError) {
            instance.close()
            throw error
        }
    }

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            engine?.close()
            engine = null
            checkpoint = null
        }
    }

    @Suppress("LongMethod", "ThrowsCount")
    override suspend fun stream(
        request: GenerationRequest,
        emit: suspend (GenerationEvent) -> Unit,
    ) {
        val model = checkNotNull(checkpoint)
        if (options.mtp && request.output is Output.JsonSchema) {
            throw EngineFailure(EngineError.Unsupported, "Turn off MTP before using constrained JSON output.")
        }
        ExperimentalFlags.visualTokenBudget =
            request.messages
                .flatMap { it.parts }
                .filterIsInstance<Part.Image>()
                .firstOrNull()
                ?.visualTokenBudget
        val output = (request.output as? Output.JsonSchema)?.let { ResponseFormat.json(it.schema) }
        val system = request.messages.filter { it.role == MessageRole.System }.flatMap { it.parts }
        val history =
            request.messages
                .dropLast(1)
                .filterNot { it.role == MessageRole.System }
                .map(::message)
        val config =
            ConversationConfig(
                systemInstruction = system.takeIf { it.isNotEmpty() }?.let(::contents),
                initialMessages = history,
                tools = request.tools.map(::descriptor),
                samplerConfig =
                    SamplerConfig(request.sampling.topK, request.sampling.topP, request.sampling.temperature),
                automaticToolCalling = false,
                maxOutputToken = request.maxTokens.coerceAtMost(model.contextTokens / 2),
                thinkingConfig = ThinkingConfig(request.thinking, THINKING_BUDGET),
                enableResponseFormat = output != null,
            )
        checkNotNull(engine).createConversation(config).use { conversation ->
            val stop = StopMatcher(request.stopSequences)
            try {
                conversation
                    .sendMessageAsync(message(request.messages.last()), responseFormat = output)
                    .collect { chunk ->
                        chunk.toolCalls.forEach {
                            emit(GenerationEvent.ToolCall(it.name, JSONObject(it.arguments).toString()))
                        }
                        stop
                            .add(
                                chunk.contents.contents
                                    .filterIsInstance<Content.Text>()
                                    .joinToString("") { it.text },
                            ).takeIf { it.isNotEmpty() }
                            ?.let { emit(GenerationEvent.Token(it)) }
                        if (stop.stopped) throw StopSequence()
                    }
                stop.remaining().takeIf(String::isNotEmpty)?.let { emit(GenerationEvent.Token(it)) }
                if (options.benchmark) {
                    val sample = conversation.getBenchmarkInfo()
                    emit(
                        GenerationEvent.Usage(
                            sample.lastPrefillTokenCount.toLong(),
                            sample.lastDecodeTokenCount.toLong(),
                            sample.lastPrefillTokensPerSecond,
                            sample.lastDecodeTokensPerSecond,
                        ),
                    )
                }
            } catch (_: StopSequence) {
                conversation.cancelProcess()
            } catch (error: CancellationException) {
                conversation.cancelProcess()
                throw error
            }
        }
    }

    private fun message(message: ModelMessage): Message =
        when (message.role) {
            MessageRole.Model -> Message.model(contents(message.parts))
            else -> Message.user(contents(message.parts))
        }

    private fun contents(parts: List<Part>): Contents =
        Contents.of(
            parts.map {
                when (it) {
                    is Part.Text -> Content.Text(it.text)
                    is Part.Audio -> Content.AudioBytes(it.bytes)
                    is Part.Image -> Content.ImageBytes(it.bytes ?: readImage(checkNotNull(it.path)))
                }
            },
        )

    private fun readImage(path: String): ByteArray {
        val image = File(path).canonicalFile
        val allowed = File(context.cacheDir, "brain-inputs").canonicalFile
        require(image.parentFile == allowed && image.length() in 1..MAX_IMAGE_BYTES)
        return image.readBytes()
    }

    private fun descriptor(spec: ToolSpec) =
        tool(
            object : OpenApiTool {
                override fun getToolDescriptionJsonString(): String =
                    buildJsonObject {
                        put("name", spec.name)
                        put("description", spec.description)
                        put("parameters", Json.parseToJsonElement(spec.parametersJson).jsonObject)
                    }.toString()

                override fun execute(paramsJsonString: String): String = error("Tools require approval.")
            },
        )
}

private class StopSequence : IllegalStateException()

private class StopMatcher(
    private val sequences: List<String>,
) {
    private var pending = ""
    var stopped = false
        private set

    fun add(text: String): String {
        val combined = pending + text
        val hit = sequences.map(combined::indexOf).filter { it >= 0 }.minOrNull()
        if (hit != null) {
            stopped = true
            return combined.substring(0, hit)
        }
        val keep = sequences.maxOfOrNull { it.length - 1 } ?: 0
        val end = (combined.length - keep).coerceAtLeast(0)
        pending = combined.substring(end)
        return combined.substring(0, end)
    }

    fun remaining(): String = if (stopped) "" else pending
}

private const val THINKING_BUDGET = 256
private const val MAX_IMAGE_BYTES = 8_388_608L
