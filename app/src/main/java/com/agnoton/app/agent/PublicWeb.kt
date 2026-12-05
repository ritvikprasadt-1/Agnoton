package com.agnoton.app.agent

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

internal data class WebBody(
    val url: HttpUrl,
    val text: String,
)

internal fun interface WebReader {
    suspend fun get(url: HttpUrl): WebBody
}

internal class PublicWeb(
    private val fixture: HttpUrl? = null,
) : WebReader {
    private val client =
        OkHttpClient
            .Builder()
            .proxy(Proxy.NO_PROXY)
            .dns(PublicDns)
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(REQUEST_SECONDS, TimeUnit.SECONDS)
            .build()
    private val fixtureClient by lazy { client.newBuilder().dns(Dns.SYSTEM).build() }

    @Suppress("ThrowsCount")
    override suspend fun get(url: HttpUrl): WebBody {
        var target = url
        repeat(REDIRECT_LIMIT + 1) {
            val loopbackFixture =
                fixture != null &&
                    target.scheme == fixture.scheme &&
                    target.host == fixture.host &&
                    target.port == fixture.port &&
                    target.encodedPath.startsWith("/research/")
            require(loopbackFixture || publicUrl(target.toString()) != null) { "Only public HTTPS pages are supported" }
            val response = fetch(target, if (loopbackFixture) fixtureClient else client)
            if (response.redirect == null) return WebBody(target, response.text)
            if (loopbackFixture) throw IOException("The fixture must have a final response")
            target = target.resolve(response.redirect) ?: throw IOException("Invalid redirect")
        }
        throw IOException("Too many redirects")
    }

    private suspend fun fetch(
        url: HttpUrl,
        transport: OkHttpClient,
    ): Payload =
        suspendCancellableCoroutine { continuation ->
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json, text/html, text/plain")
                    .build()
            val call = transport.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resumeWithException(e)
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        continuation.resumeWith(runCatching { response.use(::readPayload) })
                    }
                },
            )
        }
}

internal object PublicDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val resolved = Dns.SYSTEM.lookup(hostname)
        if (resolved.any { !publicAddress(it) }) throw UnknownHostException("Address is outside the public web")
        return resolved
    }
}

private data class Payload(
    val text: String,
    val redirect: String? = null,
)

@Suppress("ThrowsCount")
private fun readPayload(response: Response): Payload {
    if (response.code in REDIRECT_CODES) {
        val location = response.header("Location") ?: throw IOException("No redirect location")
        return Payload("", location)
    }
    if (!response.isSuccessful) throw IOException("The source returned HTTP ${response.code}")
    val body = response.body ?: throw IOException("Empty source")
    val mime = body.contentType()?.let { it.type + "/" + it.subtype }
    if (mime !in SUPPORTED_TYPES) throw IOException("The source is not an HTML or text document")
    val source = body.source()
    if (body.contentLength() > BODY_LIMIT || source.request(BODY_LIMIT + 1)) throw IOException("Source too large")
    return Payload(source.readString(body.contentType()?.charset() ?: Charsets.UTF_8))
}

@Suppress("ReturnCount", "ComplexCondition")
internal fun publicUrl(raw: String): HttpUrl? {
    if (raw.length > MAX_URL_CHARS || raw.any { it.isWhitespace() || it.isISOControl() }) return null
    val url = raw.toHttpUrlOrNull() ?: return null
    val host = url.host.trimEnd('.')
    val credentials = url.username.isNotEmpty() || url.password.isNotEmpty()
    if (url.scheme != "https" || url.port != HTTPS_PORT || credentials) return null
    if (host != url.host || '.' !in host || ':' in host || host.last().isDigit()) return null
    if (LOCAL_SUFFIXES.any { host.endsWith(it) }) return null
    return url.newBuilder().fragment(null).build()
}

@Suppress("MagicNumber", "CyclomaticComplexMethod", "ComplexCondition", "ReturnCount")
internal fun publicAddress(address: InetAddress): Boolean {
    if (address.isAnyLocalAddress ||
        address.isLoopbackAddress ||
        address.isLinkLocalAddress ||
        address.isSiteLocalAddress ||
        address.isMulticastAddress
    ) {
        return false
    }
    val bytes = address.address.map { it.toInt() and 255 }
    if (bytes.size == IPV4_BYTES) {
        val (a, b, c) = bytes
        return a in 1..223 &&
            !(a == 100 && b in 64..127) &&
            !(a == 192 && b == 0 && c in setOf(0, 2)) &&
            !(a == 192 && b == 88 && c == 99) &&
            !(a == 198 && b in 18..19) &&
            !(a == 198 && b == 51 && c == 100) &&
            !(a == 203 && b == 0 && c == 113)
    }
    // Restrict IPv6 to global unicast, excluding transition and documentation prefixes.
    return bytes[0] in 32..63 &&
        !(bytes[0] == 32 && bytes[1] == 2) &&
        !(bytes[0] == 32 && bytes[1] == 1 && (bytes[2] < 2 || bytes[2] == 13 && bytes[3] == 184)) &&
        !(bytes[0] == 63 && bytes[1] and 240 == 240)
}

private const val IPV4_BYTES = 4
private const val MAX_URL_CHARS = 1_500
private const val HTTPS_PORT = 443
private const val REDIRECT_LIMIT = 2
private const val CONNECT_SECONDS = 4L
private const val REQUEST_SECONDS = 6L
private const val BODY_LIMIT = 1_600_000L

@Suppress("MagicNumber")
private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
private val SUPPORTED_TYPES = setOf("application/json", "text/html", "application/xhtml+xml", "text/plain")
private val LOCAL_SUFFIXES = setOf(".localhost", ".local", ".test", ".internal", ".invalid", ".onion", ".home.arpa")
private const val USER_AGENT = "Agnoton/0.5 (https://github.com/ritvikprasadt-1/Agnoton; public research)"
