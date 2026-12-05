package com.agnoton.app.brain.local

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

abstract class EngineContractTest {
    internal abstract fun engine(
        latency: Long = 0,
        error: EngineError? = null,
    ): LocalModelEngine

    @Test
    fun streamsTokensThenCompletes() =
        runBlocking {
            val target = engine()
            target.load(manifest(), LoadOptions())
            assertEquals(
                listOf(GenerationEvent.Token("a"), GenerationEvent.Token("b"), GenerationEvent.Done),
                target.generate(request()).toList(),
            )
            assertTrue(Capability.TEXT in target.capabilities)
            assertEquals(Capability.STRUCTURED_OUTPUT in target.capabilities, target.structuredOutput != Structure.NONE)
        }

    @Test
    fun serializesRequests() =
        runBlocking {
            val target = engine(40)
            target.load(manifest(), LoadOptions())
            val sawFirst = CompletableDeferred<Unit>()
            val sequence = mutableListOf<String>()
            val first =
                async {
                    target
                        .generate(request())
                        .onEach {
                            sequence += "first $it"
                            sawFirst.complete(Unit)
                        }.toList()
                }
            sawFirst.await()
            val second =
                async {
                    target.generate(request()).onEach { sequence += "second $it" }.toList()
                }
            first.await()
            second.await()
            assertEquals(
                listOf("first", "first", "first", "second", "second", "second"),
                sequence.map { it.substringBefore(" ") },
            )
        }

    @Test
    fun cancelAcknowledgesAndStopsQueuedWork() =
        runBlocking {
            val target = engine(160)
            target.load(manifest(), LoadOptions())
            val first = async { target.generate(request()).toList() }
            val queued = request()
            val next = async { target.generate(queued).toList() }
            delay(40)
            withTimeout(300L) { target.cancel(queued.requestId) }
            assertEquals(EngineError.Cancelled, (next.await().single() as GenerationEvent.Error).code)
            assertEquals(GenerationEvent.Done, first.await().last())
        }

    @Test
    fun deadlinesAndFailuresAreTyped() =
        runBlocking {
            val slow = engine(1000)
            slow.load(manifest(), LoadOptions())
            val deadline = request().copy(deadlineMs = System.currentTimeMillis() + 45)
            val expired = slow.generate(deadline).toList().single() as GenerationEvent.Error
            assertEquals(EngineError.Deadline, expired.code)
            val failed = engine(error = EngineError.GenerationFailed)
            failed.load(manifest(), LoadOptions())
            val failure = failed.generate(request()).toList().single() as GenerationEvent.Error
            assertEquals(EngineError.GenerationFailed, failure.code)
        }

    private fun request(): GenerationRequest =
        GenerationRequest(
            UUID.randomUUID().toString(),
            listOf(ModelMessage(MessageRole.User, listOf(Part.Text("hi")))),
        )
}

class FakeEngineContractTest : EngineContractTest() {
    override fun engine(
        latency: Long,
        error: EngineError?,
    ): LocalModelEngine = FakeEngine(tokens, latency, error)
}

class LiteRtMappingContractTest : EngineContractTest() {
    override fun engine(
        latency: Long,
        error: EngineError?,
    ): LocalModelEngine =
        LiteRtMappingEngine(
            object : ModelRuntime {
                override suspend fun load(
                    model: ModelManifest,
                    options: LoadOptions,
                ) = EngineInfo(model.id, options.backend, 1)

                override suspend fun close() = Unit

                override suspend fun stream(
                    request: GenerationRequest,
                    emit: suspend (GenerationEvent) -> Unit,
                ) {
                    if (error != null) throw EngineFailure(error, "Simulated native error.")
                    assertEquals(Sampling(1.0, 0.95, 64), request.sampling)
                    for (token in tokens) {
                        delay(latency)
                        emit(token)
                    }
                }
            },
        )

    @Test
    fun mapsImageBeforeTextAndAudioAfterText() {
        val image = Part.Image(bytes = byteArrayOf(1), visualTokenBudget = 140)
        val audio = Part.Audio(byteArrayOf(1))
        val text = Part.Text("Describe the inputs")
        val message = ModelMessage(MessageRole.User, listOf(text, audio, image))
        val mapped = mapLiteRtRequest(GenerationRequest("test", listOf(message)))
        assertEquals(listOf(image, text, audio), mapped.messages.single().parts)
    }
}

private val tokens = listOf(GenerationEvent.Token("a"), GenerationEvent.Token("b"))

internal fun manifest(): ModelManifest =
    ModelManifest(
        "test-model",
        "test",
        "test",
        "1B",
        "Q4",
        Runtime.LITERT_LM,
        listOf(ModelFile("file.litertlm", "https://example.org/file", 1, "a".repeat(64))),
        "Apache-2.0",
        true,
        setOf("TEXT"),
        2048,
        "B",
        6,
        "official/test",
        false,
        "",
    )
