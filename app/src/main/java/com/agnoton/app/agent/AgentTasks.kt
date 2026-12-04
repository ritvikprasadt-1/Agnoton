package com.agnoton.app.agent

import androidx.datastore.core.DataStore
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.FoundationState
import com.agnoton.app.data.MemoryNote
import com.agnoton.app.data.Role
import com.agnoton.app.data.WebSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import java.util.UUID

internal class AgentTasks(
    private val store: DataStore<FoundationState>,
    private val web: ResearchLoop,
    val approvals: Approvals,
) {
    suspend fun run(
        intent: AgentIntent,
        state: FoundationState,
        progress: (String) -> Unit,
    ): TaskAnswer =
        when (intent) {
            is AgentIntent.Search, is AgentIntent.Browse -> research(intent, state, progress)
            is AgentIntent.Recall -> recall(intent, state)
            is AgentIntent.Remember -> remember(intent.text)
            is AgentIntent.Forget -> forget(intent.query)
            AgentIntent.Share -> share(state)
            AgentIntent.ReadMore ->
                lastSource(state)?.let {
                    research(AgentIntent.Browse(it.url, state.preferences.researchMode), state, progress)
                } ?: TaskAnswer("Find a source in this chat first.")
        }

    private suspend fun research(
        intent: AgentIntent,
        state: FoundationState,
        progress: (String) -> Unit,
    ): TaskAnswer {
        if (state.preferences.mode == BrainMode.Private || !state.preferences.allowWeb) {
            return TaskAnswer("Web lookup is off. Review Settings → Web research to use public sources.")
        }
        val concise =
            state.memories.any { note ->
                val text = matchKey(note.text)
                "prefer concise" in text || "prefer short" in text
            }
        val answer = web.run(intent, concise, progress)
        return TaskAnswer(answer.text, answer.sources, answer.steps, reader = answer.reader)
    }

    private fun recall(
        intent: AgentIntent.Recall,
        state: FoundationState,
    ): TaskAnswer {
        if (!AgentTool.Recall.accepts(intent.query.trim())) return TaskAnswer("Enter a shorter search query.")
        val candidates =
            if (intent.history) {
                state.conversations
                    .sortedByDescending { it.updatedAt }
                    .flatMap { chat ->
                        chat.messages
                            .asReversed()
                            .filter { it.role == Role.User }
                            .map { it.text }
                    }.filterNot { agentIntent(it, state.preferences.researchMode) is AgentIntent.Recall }
            } else {
                state.memories.asReversed().map { it.text }
            }
        val matches = candidates.distinct().filter { note -> matchesQuery(note, intent.query) }.take(RESULT_LIMIT)
        val text =
            if (matches.isEmpty()) {
                "No matching ${if (intent.history) "chat history" else "saved memory"}."
            } else {
                matches.joinToString("\n\n") { it.take(MAX_MEMORY_TEXT) }
            }
        val step = if (intent.history) "Searched local chat history" else "Read saved memory"
        return TaskAnswer(text, steps = listOf(step))
    }

    @Suppress("ReturnCount")
    private suspend fun remember(input: String): TaskAnswer {
        val note = input.trim()
        if (!AgentTool.Remember.accepts(note)) return TaskAnswer("Enter a note with up to $MAX_MEMORY_TEXT characters.")
        val added = MemoryNote(UUID.randomUUID().toString(), note)
        val updated =
            withTimeout(AgentTool.Remember.timeoutMs) {
                store.updateData { state ->
                    if (state.memories.size >= MEMORY_LIMIT || state.memories.any { it.text.equals(note, true) }) {
                        state
                    } else {
                        state.copy(memories = state.memories + added)
                    }
                }
            }
        if (updated.memories.none { it.id == added.id }) {
            val duplicate = updated.memories.any { it.text.equals(note, true) }
            return TaskAnswer(if (duplicate) "That note is already saved." else "Memory is full.")
        }
        return TaskAnswer(
            "Saved to memory on this phone.",
            steps = listOf("Saved memory note"),
            undoMemoryId = added.id,
        )
    }

    @Suppress("ReturnCount")
    private suspend fun forget(input: String): TaskAnswer {
        val notes = store.data.first().memories
        val matching =
            notes
                .firstOrNull { it.id == input || it.text.equals(input, true) }
                ?.let(::listOf) ?: notes.filter { matchesQuery(it.text, input) }
        val note =
            matching.singleOrNull()
                ?: return TaskAnswer(
                    if (matching.isEmpty()) "No matching memory." else "Several memories match. Choose one in Memory.",
                )
        val call = ToolCall(AgentTool.Forget, note.id)
        val decision = approvals.ask(Confirmation("Forget this memory?", note.text, call.tool))
        if (!decision.allowed) return TaskAnswer("Memory kept.")
        val result =
            withTimeout(call.tool.timeoutMs) {
                store.updateData { state -> state.copy(memories = state.memories.filterNot { it == note }) }
            }
        if (result.memories.any { it.id == note.id }) return TaskAnswer("The note changed. Review it again.")
        return TaskAnswer("Memory removed.", steps = listOf("Deleted the confirmed memory"))
    }

    @Suppress("ReturnCount")
    private suspend fun share(state: FoundationState): TaskAnswer {
        val url =
            lastSource(state)
                ?.url
                ?.let(::publicUrl)
                ?.newBuilder()
                ?.query(null)
                ?.build()
                ?: return TaskAnswer("Find a source in this chat first.")
        val call = ToolCall(AgentTool.Share, url.toString())
        val scope = call.tool.id + ':' + url.host
        val trust = state.preferences.trust
        if (needsApproval(call.tool, trust, scope, state.trustedShares)) {
            val confirmation =
                Confirmation(
                    "Share this source link?",
                    url.toString(),
                    call.tool,
                    trust.canRememberApproval(),
                )
            val decision = approvals.ask(confirmation)
            if (!decision.allowed) return TaskAnswer("Source link kept in this chat.")
            if (decision.remember) {
                withTimeout(call.tool.timeoutMs) {
                    store.updateData { current ->
                        current.copy(trustedShares = (current.trustedShares + scope).distinct().takeLast(TRUST_LIMIT))
                    }
                }
            }
        }
        return TaskAnswer("Choose where to share the source link.", shareUrl = url.toString())
    }
}

internal data class TaskAnswer(
    val text: String,
    val sources: List<WebSource> = emptyList(),
    val steps: List<String> = emptyList(),
    val reader: WebSource? = null,
    val shareUrl: String? = null,
    val undoMemoryId: String? = null,
)

private fun lastSource(state: FoundationState): WebSource? =
    state.active
        ?.messages
        ?.asReversed()
        ?.firstNotNullOfOrNull { it.sources.singleOrNull() }

internal fun matchesQuery(
    text: String,
    query: String,
): Boolean {
    val normalized = matchKey(query)
    if (normalized.isBlank()) return query.isBlank()
    val haystack = " " + matchKey(text) + " "
    return normalized.split(' ').all { " $it " in haystack }
}

internal const val MAX_MEMORY_TEXT = 240
private const val RESULT_LIMIT = 4
private const val MEMORY_LIMIT = 120
private const val TRUST_LIMIT = 40
