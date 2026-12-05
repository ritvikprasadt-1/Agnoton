package com.agnoton.app.brain

import com.agnoton.app.BuildConfig
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.DeviceSession
import com.agnoton.app.data.Message
import com.agnoton.app.data.Role
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSource
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Serializable
internal data class GatewayConfig(
    val available: Boolean,
    val dailyEnergy: Int,
    val smart: Boolean = false,
    val preferredLocalModels: List<String> = emptyList(),
)

@Serializable
private data class SessionResponse(
    val token: String,
    @SerialName("expiresAt") val expiresAt: Long,
)

@Serializable
private data class ChatTurn(
    val role: String,
    val content: String,
)

@Serializable
private data class ChatRequest(
    val messages: List<ChatTurn>,
    val model: String,
    val stream: Boolean = true,
)

@Serializable
internal data class GeneratedImage(
    val mime: String,
    val base64: String,
)

internal data class StreamChunk(
    val text: String,
    val brain: String,
)

internal class GatewayException(
    val status: Int,
    message: String,
) : IOException(message)

@Suppress("TooManyFunctions")
internal class BrainGateway {
    private val json = Json { ignoreUnknownKeys = true }
    private val contentType = "application/json".toMediaType()
    private val client =
        OkHttpClient
            .Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    fun normalize(value: String): String? = baseUrl(value)?.toString()?.removeSuffix("/")

    suspend fun check(url: String): GatewayConfig =
        json.decodeFromString(fetchText(Request.Builder().url(endpoint(url, "/v1/config")).build()))

    suspend fun openSession(url: String): DeviceSession {
        val request =
            Request
                .Builder()
                .url(endpoint(url, "/v1/session"))
                .post("{}".toRequestBody(contentType))
                .build()
        val result = json.decodeFromString<SessionResponse>(fetchText(request))
        require(result.token.length in 1..MAX_TOKEN_CHARS)
        return DeviceSession(url, result.token, result.expiresAt)
    }

    fun stream(
        session: DeviceSession,
        mode: BrainMode,
        messages: List<Message>,
    ): Flow<StreamChunk> {
        val turns =
            messages.filterNot(Message::localOnly).takeLast(HISTORY_TURNS).map {
                ChatTurn(if (it.role == Role.User) "user" else "assistant", it.text)
            }
        val payload = ChatRequest(turns, if (mode == BrainMode.Smart) "agnoton-smart" else "agnoton-fast")
        val fullBody = json.encodeToString(payload)
        val body =
            if (fullBody.encodeToByteArray().size <= MAX_REQUEST_BYTES) {
                fullBody
            } else {
                json.encodeToString(payload.copy(messages = turns.takeLast(1)))
            }
        val media = "text/event-stream"
        return readStream(request(session, "/v1/chat", media, body), media) { response, source, emit ->
            val brain = if (response.header("X-Agnoton-Tier") == "smart") "Smart" else "Fast"
            readEvents(source) { emit(StreamChunk(it, brain)) }
        }
    }

    fun scene(
        session: DeviceSession,
        topic: String,
        sharePublic: Boolean,
        context: String,
    ): Flow<String> {
        val body =
            buildJsonObject {
                put("topic", topic)
                put("sharePublic", sharePublic)
                if (context.isNotBlank()) put("context", context)
            }.toString()
        val media = "application/x-ndjson"
        return readStream(request(session, "/v1/scene", media, body), media) { _, source, emit ->
            while (!source.exhausted()) {
                if (!emit(source.readUtf8LineStrict(SCENE_LINE_LIMIT))) break
            }
        }
    }

    suspend fun illustration(
        session: DeviceSession,
        brief: String,
    ): GeneratedImage {
        val body =
            buildJsonObject {
                put("topic", brief)
                put("sharePublic", false)
            }.toString()
        val post = request(session, "/v1/illustration", "application/json", body)
        val image = json.decodeFromString<GeneratedImage>(fetchText(post, MAX_IMAGE_RESPONSE_BYTES))
        require(image.mime in setOf("image/png", "image/jpeg") && image.base64.length in 1..MAX_IMAGE_BASE64)
        return image
    }

    private fun request(
        session: DeviceSession,
        path: String,
        media: String,
        body: String,
    ): Request =
        Request
            .Builder()
            .url(endpoint(session.gateway, path))
            .header("Authorization", "Bearer " + session.token)
            .header("Accept", media)
            .post(body.toRequestBody(contentType))
            .build()

    private fun <T> readStream(
        request: Request,
        media: String,
        read: (Response, BufferedSource, (T) -> Boolean) -> Unit,
    ): Flow<T> =
        callbackFlow {
            val call = client.newCall(request)
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        close(e)
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        try {
                            response.use {
                                val source = checkedSource(response)
                                val type = response.header("Content-Type")?.substringBefore(';')
                                if (!type.equals(media, ignoreCase = true)) {
                                    throw IOException("Gateway did not send the expected stream.")
                                }
                                read(response, source) { trySendBlocking(it).isSuccess }
                            }
                            close()
                        } catch (error: IOException) {
                            close(error)
                        } catch (error: SerializationException) {
                            close(IOException("Gateway sent an unreadable reply.", error))
                        } catch (error: IllegalArgumentException) {
                            close(IOException("Gateway sent an unreadable reply.", error))
                        }
                    }
                },
            )
            awaitClose { call.cancel() }
        }

    private fun endpoint(
        base: String,
        path: String,
    ): HttpUrl {
        val url = baseUrl(base) ?: throw IOException("Enter a valid HTTPS gateway address.")
        return url.newBuilder().encodedPath(path).build()
    }

    private suspend fun fetchText(
        request: Request,
        limit: Long = MAX_CONFIG_BYTES,
    ): String =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        cont.resumeWithException(e)
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        try {
                            val result =
                                response.use {
                                    val body = checkedSource(it)
                                    if (body.request(limit + 1)) {
                                        throw IOException("Gateway response is too large.")
                                    }
                                    body.readUtf8()
                                }
                            cont.resume(result)
                        } catch (error: IOException) {
                            cont.resumeWithException(error)
                        }
                    }
                },
            )
        }

    private fun checkedSource(response: Response): BufferedSource {
        if (!response.isSuccessful) throw failed(response.code)
        return response.body?.source() ?: throw IOException("Empty gateway response.")
    }

    private fun baseUrl(value: String): HttpUrl? {
        val url = value.trim().toHttpUrlOrNull() ?: return null
        val local = BuildConfig.DEBUG && url.host in setOf("127.0.0.1", "10.0.2.2", "localhost")
        return url.takeIf {
            (it.isHttps || local) &&
                it.username.isEmpty() &&
                it.password.isEmpty() &&
                it.query == null &&
                it.fragment == null &&
                it.encodedPath == "/"
        }
    }
}

private fun failed(status: Int): GatewayException {
    val message =
        when (status) {
            STATUS_UNAUTHORIZED -> "Your gateway session expired."
            STATUS_RATE_LIMIT -> "The gateway's daily energy is used up. Try again tomorrow."
            else -> "The gateway could not answer. Check Doctor or try again."
        }
    return GatewayException(status, message)
}

internal fun parseDelta(payload: String): String? {
    val response = Json.parseToJsonElement(payload).jsonObject
    if (response.containsKey("error")) throw IOException("The provider stopped the reply.")
    val delta =
        response["choices"]
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("delta")
            ?.jsonObject
            ?.get("content")
    return delta
        ?.takeUnless { it is JsonNull }
        ?.jsonPrimitive
        ?.takeIf { it.isString }
        ?.content
}

private fun readEvents(
    source: BufferedSource,
    emit: (String) -> Boolean,
) {
    val event = StringBuilder()
    while (!source.exhausted()) {
        val line = source.readUtf8LineStrict(MAX_EVENT_CHARS)
        if (line.startsWith("data:")) {
            if (event.length + line.length > MAX_EVENT_CHARS) throw IOException("Chat event is too large.")
            if (event.isNotEmpty()) event.append('\n')
            event.append(line.substringAfter("data:").trimStart())
        }
        if (line.isEmpty() && event.isNotEmpty()) {
            val payload = event.toString()
            event.clear()
            if (payload == "[DONE]") return
            val token = parseDelta(payload)
            if (!token.isNullOrEmpty() && !emit(token)) return
        }
    }
    throw IOException("The gateway closed before finishing the reply.")
}

internal const val STATUS_UNAUTHORIZED = 401
private const val STATUS_RATE_LIMIT = 429
private const val MAX_TOKEN_CHARS = 2048
private const val SCENE_LINE_LIMIT = 16_384L
private const val MAX_REQUEST_BYTES = 30_000
private const val MAX_CONFIG_BYTES = 16_384L
private const val MAX_EVENT_CHARS = 32_768L
private const val HISTORY_TURNS = 6
private const val CONNECT_TIMEOUT_SECONDS = 5L
private const val READ_TIMEOUT_SECONDS = 15L
private const val CALL_TIMEOUT_SECONDS = 40L

private const val MAX_IMAGE_RESPONSE_BYTES = 648_192L
private const val MAX_IMAGE_BASE64 = 640_000
