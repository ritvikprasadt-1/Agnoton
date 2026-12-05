package com.agnoton.app.agent

import com.agnoton.app.data.TrustLevel
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal enum class Risk { L0, L1, L2, L3 }

@Suppress("MagicNumber")
internal enum class AgentTool(
    val id: String,
    val risk: Risk,
    val field: String,
    val timeoutMs: Long,
) {
    WebSearch("web_search", Risk.L0, "query", 7_000),
    Browse("browse", Risk.L0, "url", 9_000),
    Recall("memory_read", Risk.L0, "query", 2_000),
    Remember("memory_write", Risk.L1, "note", 2_000),
    Share("share_source", Risk.L2, "url", 2_000),
    Forget("memory_delete", Risk.L3, "id", 2_000),
    ;

    val schema get() =
        buildJsonObject {
            put("type", "object")
            put("additionalProperties", false)
            putJsonArray("required") { add(kotlinx.serialization.json.JsonPrimitive(field)) }
            putJsonObject("properties") {
                putJsonObject(field) {
                    put("type", "string")
                    put("maxLength", limit)
                }
            }
        }

    private val limit get() =
        when (this) {
            Browse, Share -> 1_500
            Remember, Recall -> 240
            WebSearch -> 160
            Forget -> 36
        }

    fun accepts(value: String): Boolean =
        value.length <= limit &&
            (this == Recall || value.isNotBlank()) &&
            value.none(Char::isISOControl)
}

internal data class ToolCall(
    val tool: AgentTool,
    val argument: String,
) {
    val key: String get() = tool.id + ':' + argument

    init {
        require(tool.accepts(argument)) { "Invalid ${tool.id} arguments" }
    }
}

internal fun needsApproval(
    tool: AgentTool,
    trust: TrustLevel,
    scope: String?,
    allowed: Collection<String>,
): Boolean =
    when (tool.risk) {
        Risk.L0, Risk.L1 -> false
        Risk.L2 -> trust == TrustLevel.Cautious || scope == null || scope !in allowed
        Risk.L3 -> true
    }
