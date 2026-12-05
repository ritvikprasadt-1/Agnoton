package com.agnoton.app.brain.local

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.security.MessageDigest

class ModelTransferTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun resumesARealInterruptedResponse() =
        runBlocking {
            MockWebServer().use { server ->
                val bytes = ByteArray(128_000) { (it % 255).toByte() }
                val file = file(server, bytes)
                val stage = folder.newFile()
                val transfer = ModelTransfer(OkHttpClient()) { 8_000_000L }
                val interruptedResponse = MockResponse().setBody(Buffer().write(bytes))
                server.enqueue(interruptedResponse.setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
                val interrupted = runCatching { transfer.download(file, stage) {} }
                assertTrue(interrupted.exceptionOrNull() is IOException)
                val offset = stage.length().toInt()
                assertTrue(offset in 1 until bytes.size)
                server.enqueue(
                    MockResponse()
                        .setResponseCode(206)
                        .setHeader("Content-Range", "bytes $offset-${bytes.lastIndex}/${bytes.size}")
                        .setBody(Buffer().write(bytes.copyOfRange(offset, bytes.size))),
                )
                transfer.download(file, stage) {}
                server.takeRequest()
                assertEquals("bytes=$offset-", server.takeRequest().getHeader("Range"))
                assertArrayEquals(bytes, stage.readBytes())
            }
        }

    @Test
    fun rejectsWrongHashAndRemovesPartial() =
        runBlocking {
            MockWebServer().use { server ->
                val data = "right".encodeToByteArray()
                server.enqueue(MockResponse().setBody("wrong"))
                val stage = folder.newFile()
                val transfer = ModelTransfer(OkHttpClient()) { 8_000_000L }
                val failure = runCatching { transfer.download(file(server, data), stage) {} }
                assertTrue(failure.exceptionOrNull() is ModelTransferFailure)
                assertFalse(stage.exists())
            }
        }

    @Test
    fun stopsBeforeNetworkWhenDiskMarginDoesNotFit() =
        runBlocking {
            MockWebServer().use { server ->
                val stage = folder.newFile()
                val fewBytes = ByteArray(10)
                val transfer = ModelTransfer(OkHttpClient()) { 11L }
                val failure = runCatching { transfer.download(file(server, fewBytes), stage) {} }
                assertTrue(failure.exceptionOrNull() is ModelTransferFailure)
                assertEquals(0, server.requestCount)
            }
        }

    @Test
    fun catalogRequiresRealPinsAndApprovedLicense() {
        val model = manifest()
        validateManifest(model)
        assertThrows(IllegalArgumentException::class.java) { validateManifest(model.copy(licenseSpdx = "")) }
        assertThrows(IllegalArgumentException::class.java) { validateManifest(model.copy(commercialUseOk = false)) }
        val unresolved = model.files.single().copy(url = "RESOLVE_AT_BUILD", sha256 = "RESOLVE_AT_BUILD", sizeBytes = 0)
        assertThrows(IllegalArgumentException::class.java) { validateManifest(model.copy(files = listOf(unresolved))) }
        validateManifest(model.copy(experimental = true, files = listOf(unresolved)))
    }

    private fun file(
        server: MockWebServer,
        bytes: ByteArray,
    ): ModelFile =
        ModelFile(
            "test.litertlm",
            server.url("/weights").toString(),
            bytes.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
        )
}
