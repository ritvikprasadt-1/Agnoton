package com.agnoton.app.brain.local

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock

internal class FakeEngine(
    private val events: List<GenerationEvent>,
    private val latencyMs: Long = 0,
    private val failure: EngineError? = null,
) : QueuedEngine() {
    private var loaded: EngineInfo? = null

    override val capabilities = setOf(Capability.TEXT)
    override val structuredOutput = Structure.NONE

    override suspend fun load(
        model: ModelManifest,
        options: LoadOptions,
    ): EngineInfo =
        engineLock.withLock {
            EngineInfo(model.id, ModelBackend.CPU, 0).also { loaded = it }
        }

    override suspend fun unload() {
        engineLock.withLock { loaded = null }
    }

    override fun info(): EngineInfo? = loaded

    override suspend fun stream(
        request: GenerationRequest,
        emit: suspend (GenerationEvent) -> Unit,
    ) {
        if (loaded == null) throw EngineFailure(EngineError.LoadFailed, "Load a model first.")
        val scriptedFailure = failure
        if (scriptedFailure != null) throw EngineFailure(scriptedFailure, "Scripted failure.")
        for (event in events) {
            delay(latencyMs)
            emit(event)
        }
    }
}
