package com.agnoton.app.agent

import com.agnoton.app.data.TrustLevel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

internal data class ApprovalRequest(
    val id: Long,
    val title: String,
    val detail: String,
    val risk: Risk,
    val allowScope: Boolean,
)

internal data class ApprovalDecision(
    val allowed: Boolean,
    val remember: Boolean = false,
)

internal class Approvals {
    private val current = MutableStateFlow<ApprovalRequest?>(null)
    val pending = current.asStateFlow()
    private var sequence = 0L
    private var answer: CompletableDeferred<ApprovalDecision>? = null

    suspend fun ask(confirmation: Confirmation): ApprovalDecision {
        if (answer != null) return ApprovalDecision(false)
        val response = CompletableDeferred<ApprovalDecision>()
        val dialog =
            ApprovalRequest(
                ++sequence,
                confirmation.title,
                confirmation.detail,
                confirmation.tool.risk,
                confirmation.scoped,
            )
        answer = response
        current.value = dialog
        return try {
            withTimeoutOrNull(APPROVAL_TIMEOUT_MS) { response.await() } ?: ApprovalDecision(false)
        } finally {
            answer = null
            current.value = null
        }
    }

    fun decide(
        id: Long,
        allowed: Boolean,
        remember: Boolean,
    ) {
        val dialog = current.value?.takeIf { it.id == id } ?: return
        answer?.complete(ApprovalDecision(allowed, allowed && remember && dialog.allowScope))
    }
}

internal data class Confirmation(
    val title: String,
    val detail: String,
    val tool: AgentTool,
    val scoped: Boolean = false,
)

internal fun TrustLevel.canRememberApproval(): Boolean = this != TrustLevel.Cautious

private const val APPROVAL_TIMEOUT_MS = 90_000L
