package com.agnoton.app.agent

import com.agnoton.app.data.ResearchMode
import com.agnoton.app.data.WebSource
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.text.Normalizer
import java.util.Locale

internal data class PageObservation(
    val page: ReadablePage,
    val headless: Boolean,
)

internal fun interface PageObserver {
    suspend fun observe(page: ReadablePage): PageObservation
}

internal data class ResearchAnswer(
    val text: String,
    val sources: List<WebSource> = emptyList(),
    val steps: List<String> = emptyList(),
    val reader: WebSource? = null,
)

internal class ResearchLoop(
    private val sources: ResearchSources,
    private val observer: PageObserver,
) {
    @Suppress("ReturnCount")
    suspend fun run(
        intent: AgentIntent,
        concise: Boolean,
        progress: (String) -> Unit,
    ): ResearchAnswer {
        val initial = firstStep(intent) ?: return ResearchAnswer("Enter a short search query or public HTTPS URL.")
        val trace = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        val mode =
            when (intent) {
                is AgentIntent.Search -> intent.mode
                is AgentIntent.Browse -> intent.mode
                else -> ResearchMode.Background
            }
        try {
            return withTimeout(SESSION_TIMEOUT_MS) {
                var next = initial
                repeat(STEP_LIMIT) {
                    if (!seen.add(next.key)) throw IOException("The source was already checked")
                    val decision = observe(next, intent, mode, concise, trace, progress)
                    when (decision) {
                        is Decision.Follow -> next = decision.call
                        is Decision.Finish -> return@withTimeout decision.answer.copy(steps = trace.toList())
                    }
                }
                ResearchAnswer("The research step limit was reached.", steps = trace.toList())
            }
        } catch (_: TimeoutCancellationException) {
            return ResearchAnswer("The source took too long. Try again or use another source.", steps = trace.toList())
        } catch (_: IOException) {
            return ResearchAnswer("Could not read that source. Try a different search or URL.", steps = trace.toList())
        } catch (_: IllegalArgumentException) {
            return ResearchAnswer("The source did not return usable research data.", steps = trace.toList())
        }
    }

    private fun firstStep(intent: AgentIntent): ToolCall? =
        when (intent) {
            is AgentIntent.Search ->
                intent.query.trim().takeIf(AgentTool.WebSearch::accepts)?.let {
                    ToolCall(AgentTool.WebSearch, it)
                }
            is AgentIntent.Browse -> publicUrl(intent.url)?.let { ToolCall(AgentTool.Browse, it.toString()) }
            else -> null
        }

    private suspend fun observe(
        call: ToolCall,
        intent: AgentIntent,
        mode: ResearchMode,
        concise: Boolean,
        trace: MutableList<String>,
        progress: (String) -> Unit,
    ): Decision =
        withTimeout(call.tool.timeoutMs) {
            when (call.tool) {
                AgentTool.WebSearch -> {
                    progress("Searching English Wikipedia…")
                    val matches = sources.search(call.argument)
                    trace += "Searched English Wikipedia"
                    val identify = intent is AgentIntent.Search && intent.identify
                    val selected = if (identify) exactMatch(call.argument, matches) else null
                    if (selected != null) {
                        Decision.Follow(ToolCall(AgentTool.Browse, selected.url.toString()))
                    } else {
                        Decision.Finish(searchAnswer(matches))
                    }
                }
                AgentTool.Browse -> {
                    val url = publicUrl(call.argument) ?: throw IOException("The source address is invalid")
                    progress("Reading ${url.host}…")
                    val observed = observer.observe(sources.browse(url))
                    val source = observed.page.source()
                    if (source.text.isBlank() || publicUrl(source.url) == null) throw IOException("No readable source")
                    val renderer = if (observed.headless) "headless WebView" else "text reader"
                    trace += "Verified readable source in $renderer"
                    val limit = if (concise) BRIEF_LIMIT else ANSWER_LIMIT
                    val excerpt = source.text.take(limit) + if (source.text.length > limit) "…" else ""
                    val reader = source.takeIf { mode == ResearchMode.Visible }
                    Decision.Finish(ResearchAnswer(excerpt, listOf(source), reader = reader))
                }
                else -> throw IOException("This tool is unavailable to web research")
            }
        }
}

private sealed interface Decision {
    data class Follow(
        val call: ToolCall,
    ) : Decision

    data class Finish(
        val answer: ResearchAnswer,
    ) : Decision
}

private fun exactMatch(
    query: String,
    results: List<SearchResult>,
): SearchResult? {
    val name = matchKey(query)
    return results.singleOrNull { matchKey(it.title) == name }
        ?: results.singleOrNull { matchKey(it.title.substringBefore(" (")) == name }
}

internal fun matchKey(text: String): String =
    Normalizer
        .normalize(text, Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

private fun searchAnswer(results: List<SearchResult>): ResearchAnswer {
    if (results.isEmpty()) return ResearchAnswer("English Wikipedia returned no matching pages.")
    val items = results.map { WebSource(it.title, it.url.toString(), it.excerpt) }
    return ResearchAnswer("Open a matching source below.", items)
}

private const val ANSWER_LIMIT = 850
private const val BRIEF_LIMIT = 320
private const val STEP_LIMIT = 3
private const val SESSION_TIMEOUT_MS = 18_000L
