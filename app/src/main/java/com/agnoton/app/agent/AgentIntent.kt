package com.agnoton.app.agent

import com.agnoton.app.data.ResearchMode
import java.util.Locale

internal sealed interface AgentIntent {
    data class Search(
        val query: String,
        val mode: ResearchMode,
        val identify: Boolean,
    ) : AgentIntent

    data class Browse(
        val url: String,
        val mode: ResearchMode,
    ) : AgentIntent

    data class Remember(
        val text: String,
    ) : AgentIntent

    data class Recall(
        val query: String,
        val history: Boolean = false,
    ) : AgentIntent

    data class Forget(
        val query: String,
    ) : AgentIntent

    data object Share : AgentIntent

    data object ReadMore : AgentIntent
}

private val identity = Regex("(?i)^who (?:is|was) (.+)$")
private val search = Regex("(?i)^(?:search(?: the web)?(?: for)?|look up) (.+)$")
private val browse = Regex("(?i)^(?:browse|read) (https?://\\S+)$")
private val modeSuffix = Regex("(?i) in (background|visible)(?: mode)?[?.!]*$")

@Suppress("CyclomaticComplexMethod")
internal fun agentIntent(
    input: String,
    mode: ResearchMode,
): AgentIntent? {
    val clean = input.trim()
    val suffix = modeSuffix.find(clean)
    val selected =
        when (suffix?.groupValues?.get(1)?.lowercase(Locale.ROOT)) {
            "visible" -> ResearchMode.Visible
            "background" -> ResearchMode.Background
            else -> mode
        }
    val text = suffix?.let { clean.substring(0, it.range.first) } ?: clean
    val query = text.trimEnd('?', '!').trim()
    val lowered = query.lowercase(Locale.ROOT)
    return when {
        lowered in setOf("read more", "read more about them", "more about this source") -> AgentIntent.ReadMore
        lowered in setOf("share source", "share the source", "share that source") -> AgentIntent.Share
        lowered.startsWith("remember that ") -> AgentIntent.Remember(query.drop("remember that ".length))
        lowered.startsWith("remember ") -> AgentIntent.Remember(query.drop("remember ".length))
        lowered.startsWith("forget ") -> AgentIntent.Forget(query.drop("forget ".length))
        lowered == "what do you remember" -> AgentIntent.Recall("")
        lowered.startsWith("what do you remember about ") ->
            AgentIntent.Recall(query.drop("what do you remember about ".length))
        lowered.startsWith("what did i say about ") ->
            AgentIntent.Recall(query.drop("what did i say about ".length), history = true)
        else -> webIntent(query, selected)
    }
}

@Suppress("ReturnCount")
private fun webIntent(
    query: String,
    mode: ResearchMode,
): AgentIntent? {
    browse.matchEntire(query)?.let { return AgentIntent.Browse(it.groupValues[1], mode) }
    search.matchEntire(query)?.let { return AgentIntent.Search(it.groupValues[1], mode, identify = false) }
    identity.matchEntire(query)?.let {
        val name = it.groupValues[1].trimEnd('.').trim()
        if (!name.startsWith("my ", ignoreCase = true)) return AgentIntent.Search(name, mode, identify = true)
    }
    return null
}
