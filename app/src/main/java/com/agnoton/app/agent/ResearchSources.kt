package com.agnoton.app.agent

import com.agnoton.app.data.WebSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import java.io.IOException

internal data class SearchResult(
    val title: String,
    val url: HttpUrl,
    val excerpt: String,
)

internal data class ReadablePage(
    val title: String,
    val url: String,
    val paragraphs: List<String>,
) {
    fun source(): WebSource = WebSource(title, url, paragraphs.joinToString("\n\n").take(READER_LIMIT))
}

internal class ResearchSources(
    private val transport: WebReader,
    private val wikiApi: HttpUrl = WIKI_HOME,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun search(query: String): List<SearchResult> {
        val url =
            wikiApi
                .newBuilder()
                .addPathSegments("w/rest.php/v1/search/page")
                .addQueryParameter("q", query)
                .addQueryParameter("limit", SEARCH_LIMIT.toString())
                .build()
        val payload = json.decodeFromString<SearchPayload>(transport.get(url).text)
        return payload.pages.take(SEARCH_LIMIT).mapNotNull { item ->
            val title = plain(item.title).take(TITLE_LIMIT)
            if (title.isBlank() || item.key.isBlank()) {
                null
            } else {
                SearchResult(title, wikiPage(item.key), plain(item.description ?: item.excerpt).take(EXCERPT_LIMIT))
            }
        }
    }

    suspend fun browse(url: HttpUrl): ReadablePage =
        if (url.host == WIKI_HOME.host && url.pathSegments.firstOrNull() == "wiki" && url.pathSegments.size == 2) {
            wikiArticle(url.pathSegments.last())
        } else {
            val fetched = transport.get(url)
            withContext(Dispatchers.Default) { extractPage(fetched) }
        }

    private suspend fun wikiArticle(key: String): ReadablePage {
        val url =
            wikiApi
                .newBuilder()
                .addPathSegments("api/rest_v1/page/summary")
                .addPathSegment(key)
                .build()
        val page = json.decodeFromString<WikiArticle>(transport.get(url).text)
        if (page.type == "disambiguation") throw IOException("The name matches several subjects")
        val text = plain(page.extract).take(READER_LIMIT)
        if (text.isBlank()) throw IOException("The source has no readable summary")
        val title = plain(page.title).take(TITLE_LIMIT).ifBlank { key.replace('_', ' ') }
        return ReadablePage(title, wikiPage(page.titles?.canonical ?: key).toString(), listOf(text))
    }
}

internal fun extractPage(fetched: WebBody): ReadablePage {
    val document = Jsoup.parse(fetched.text, fetched.url.toString())
    val ignored = "script,style,noscript,iframe,object,form,button,nav,footer,aside,[hidden],[aria-hidden=true]"
    document.select(ignored).remove()
    val root = document.selectFirst("article, main, [role=main]") ?: document.body()
    val title = document.title().ifBlank { root.selectFirst("h1")?.text().orEmpty() }.take(TITLE_LIMIT)
    val paragraphs =
        root
            .select("h1,h2,h3,p,li,blockquote")
            .eachText()
            .asSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()
            .take(PARAGRAPH_LIMIT)
            .map { it.take(READER_LIMIT) }
            .toList()
            .ifEmpty { listOf(root.text().take(READER_LIMIT)).filter(String::isNotBlank) }
    if (paragraphs.isEmpty()) throw IOException("The source has no readable text")
    return ReadablePage(title.ifBlank { fetched.url.host }, fetched.url.toString(), paragraphs)
}

private fun plain(value: String): String = Jsoup.parseBodyFragment(value).text()

private fun wikiPage(key: String): HttpUrl =
    WIKI_HOME
        .newBuilder()
        .addPathSegment("wiki")
        .addPathSegment(key)
        .build()

@Serializable
private data class SearchPayload(
    val pages: List<WikiResult> = emptyList(),
)

@Serializable
private data class WikiResult(
    val title: String,
    val key: String,
    val excerpt: String = "",
    val description: String? = null,
)

@Serializable
private data class WikiArticle(
    val title: String,
    val extract: String = "",
    val type: String = "",
    val titles: WikiTitles? = null,
)

@Serializable
private data class WikiTitles(
    val canonical: String,
)

private val WIKI_HOME = "https://en.wikipedia.org/".toHttpUrl()
private const val SEARCH_LIMIT = 4
private const val TITLE_LIMIT = 140
private const val READER_LIMIT = 2_800
private const val EXCERPT_LIMIT = 200
private const val PARAGRAPH_LIMIT = 20
