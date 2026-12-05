package com.agnoton.app.brain.local

import android.content.Context
import com.agnoton.app.data.Message
import com.agnoton.app.data.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.util.UUID

internal class LocalBrainController(
    private val context: Context,
) {
    val models = ModelManager(context)
    val host: EngineHost = RemoteEngineHost(context)
    private val chatPrompt by lazy { prompt("local-chat") }
    private val scenePrompt by lazy { prompt("local-scene") }

    @Volatile
    private var order = emptyList<String>()

    fun catalogOrder(ids: List<String>) {
        order = ids.take(CATALOG_ORDER_LIMIT).distinct()
    }

    suspend fun ready(): ModelManifest? =
        withContext(Dispatchers.IO) {
            if (!android.os.Process.is64Bit()) return@withContext null
            val profile = DeviceProfiler(context).profile()
            val running = host.info()?.modelId
            models
                .list()
                .sortedBy { order.indexOf(it.id).takeIf { index -> index >= 0 } ?: Int.MAX_VALUE }
                .firstOrNull {
                    val bytes = if (running == it.id) WARM_GENERATION_HEADROOM else host.memoryEstimate(it)
                    profile.fits(bytes)
                }
        }

    fun chat(
        model: ModelManifest,
        messages: List<Message>,
    ): Flow<GenerationEvent> =
        generate(model) {
            val history =
                messages.takeLast(CHAT_HISTORY_TURNS).map {
                    val role = if (it.role == Role.User) MessageRole.User else MessageRole.Model
                    ModelMessage(role, listOf(Part.Text(it.text.take(CHAT_HISTORY_CHARS))))
                }
            GenerationRequest(UUID.randomUUID().toString(), listOf(system(chatPrompt)) + history)
        }

    fun scene(
        model: ModelManifest,
        topic: String,
        context: String,
    ): Flow<GenerationEvent> =
        generate(model) {
            val text = "Topic: ${topic.take(SCENE_TOPIC_CHARS)}\nPrevious chapter: ${context.take(SCENE_TOPIC_CHARS)}"
            GenerationRequest(
                UUID.randomUUID().toString(),
                listOf(system(scenePrompt), ModelMessage(MessageRole.User, listOf(Part.Text(text)))),
                sampling = Sampling(temperature = SCENE_TEMPERATURE),
                maxTokens = 1000,
                deadlineMs = System.currentTimeMillis() + SCENE_DEADLINE_MS,
            )
        }

    private fun generate(
        model: ModelManifest,
        request: () -> GenerationRequest,
    ): Flow<GenerationEvent> =
        flow {
            val options = LoadOptions()
            try {
                host.load(model, options)
            } catch (error: EngineFailure) {
                if (error.code != EngineError.EngineCrashed) throw error
                host.load(model, options.copy(backend = ModelBackend.CPU))
            }
            emitAll(host.generate(request()))
        }

    private fun prompt(name: String): String =
        context.assets
            .open("prompts/$name.md")
            .bufferedReader()
            .use { it.readText() }

    private fun system(text: String): ModelMessage = ModelMessage(MessageRole.System, listOf(Part.Text(text)))
}

private const val CATALOG_ORDER_LIMIT = 24
private const val CHAT_HISTORY_TURNS = 7
private const val CHAT_HISTORY_CHARS = 520
private const val SCENE_TOPIC_CHARS = 160
private const val SCENE_TEMPERATURE = 0.35
private const val SCENE_DEADLINE_MS = 100_000L

private const val WARM_GENERATION_HEADROOM = 768L * 1024L * 1024L
