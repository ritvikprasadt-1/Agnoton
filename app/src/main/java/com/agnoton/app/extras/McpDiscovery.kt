package com.agnoton.app.extras

import android.content.Context
import com.agnoton.app.agent.PublicDns
import com.agnoton.app.agent.publicUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import java.net.Proxy
import java.util.concurrent.TimeUnit

internal class McpDiscovery(
    private val context: Context,
) {
    private val transport =
        OkHttpClient
            .Builder()
            .proxy(Proxy.NO_PROXY)
            .dns(PublicDns)
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(CALL_SECONDS, TimeUnit.SECONDS)
            .build()

    suspend fun inspect(endpoint: String): List<String> =
        withContext(Dispatchers.IO) {
            val url = publicUrl(endpoint) ?: error("Enter a public MCP HTTPS endpoint without credentials.")
            require(url.query == null) { "Use an endpoint without a query string or secret." }
            PrivacyHistory.add(context, ConnectionKind.Connector)
            val handshake =
                request(
                    url,
                    """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"$VERSION",""" +
                        """"capabilities":{},"clientInfo":{"name":"Agnoton","version":"0.8.0"}}}""",
                )
            val initialized = parsePayload(handshake.body)
            val result = initialized["result"] as? JsonObject ?: error("The endpoint declined MCP initialization.")
            val protocol = (result["protocolVersion"] as? JsonPrimitive)?.content
            require(protocol == VERSION) { "That connector uses an unsupported MCP protocol version." }
            request(url, """{"jsonrpc":"2.0","method":"notifications/initialized"}""", handshake.session)
            val response = request(url, """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""", handshake.session)
            toolNames(parsePayload(response.body))
        }

    private fun request(
        url: HttpUrl,
        payload: String,
        session: String? = null,
    ): Exchange {
        val request =
            Request
                .Builder()
                .url(url)
                .header("Accept", "application/json, text/event-stream")
                .header("MCP-Protocol-Version", VERSION)
                .post(payload.toRequestBody("application/json".toMediaType()))
                .apply { session?.let { header("Mcp-Session-Id", it) } }
                .build()
        return transport.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "MCP returned HTTP ${response.code}." }
            Exchange(readBody(response.body), response.header("Mcp-Session-Id")?.take(MAX_SESSION))
        }
    }
}

@Suppress("ReturnCount")
private fun readBody(body: ResponseBody?): String {
    if (body == null) return ""
    val source = body.source()
    if (body.contentType()?.subtype == "event-stream") {
        repeat(MAX_SSE_LINES) {
            if (source.exhausted()) return ""
            val line = source.readUtf8LineStrict(MAX_BODY)
            if (line.startsWith("data:") && line.contains("\"id\"")) return line
        }
        error("The MCP event stream exceeded the local limit.")
    }
    require(!source.request(MAX_BODY + 1)) { "The MCP response exceeded the local size limit." }
    return source.readUtf8()
}

private data class Exchange(
    val body: String,
    val session: String?,
)

private fun parsePayload(body: String): JsonObject {
    val json =
        if (body.trimStart().startsWith('{')) {
            body
        } else {
            body
                .lineSequence()
                .firstOrNull { it.startsWith("data:") }
                ?.substringAfter("data:")
                ?.trim()
                .orEmpty()
        }
    return Json.parseToJsonElement(json) as? JsonObject ?: error("Invalid MCP response.")
}

internal fun toolNames(message: JsonObject): List<String> {
    val result = message["result"] as? JsonObject ?: error("Tool discovery failed.")
    val tools = result["tools"] as? JsonArray ?: error("The server did not return a tool list.")
    return tools
        .mapNotNull { tool ->
            ((tool as? JsonObject)?.get("name") as? JsonPrimitive)?.content?.take(MAX_NAME)
        }.take(MAX_TOOLS)
}

private const val MAX_SSE_LINES = 16
private const val MAX_TOOLS = 48
private const val MAX_NAME = 80
private const val MAX_SESSION = 160
private const val MAX_BODY = 128_000L
private const val CALL_SECONDS = 8L
private const val VERSION = "2025-06-18"
