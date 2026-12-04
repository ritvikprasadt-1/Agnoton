package com.agnoton.app.agent

import androidx.datastore.core.DataStore
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.FoundationState
import com.agnoton.app.data.ResearchMode
import com.agnoton.app.data.TrustLevel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentTrustTest {
    @Test
    fun scopedSharingDoesNotGrantDeletionOrAnotherDomain() {
        val scope = "share_source:en.wikipedia.org"
        val grants = listOf(scope)
        assertTrue(needsApproval(AgentTool.Share, TrustLevel.Cautious, scope, grants))
        assertFalse(needsApproval(AgentTool.Share, TrustLevel.Balanced, scope, grants))
        assertFalse(needsApproval(AgentTool.Share, TrustLevel.Autonomous, scope, grants))
        assertTrue(needsApproval(AgentTool.Share, TrustLevel.Autonomous, "share_source:example.org", grants))
        TrustLevel.entries.forEach { trust ->
            assertTrue(needsApproval(AgentTool.Forget, trust, scope, grants))
            assertFalse(needsApproval(AgentTool.Browse, trust, null, emptyList()))
        }
    }

    @Test
    fun savedMemoryCanOnlyBeRemovedByItsOwnActiveApproval() =
        runBlocking {
            val store = MemoryFixture()
            val fixture = ResearchFixture()
            val approvals = Approvals()
            val tasks = AgentTasks(store, fixture.agent, approvals)
            val saved = tasks.run(AgentIntent.Remember("I prefer concise answers"), store.data.value) {}
            val id = checkNotNull(saved.undoMemoryId)
            val recalled = tasks.run(AgentIntent.Recall("concise"), store.data.value) {}
            assertEquals("I prefer concise answers", recalled.text)

            suspend fun remove(allow: Boolean): TaskAnswer {
                val pending =
                    async(start = CoroutineStart.UNDISPATCHED) {
                        tasks.run(AgentIntent.Forget(id), store.data.value) {}
                    }
                val request = approvals.pending.filterNotNull().first()
                approvals.decide(request.id + 1, allowed = true, remember = true)
                assertFalse(pending.isCompleted)
                approvals.decide(request.id, allowed = allow, remember = true)
                return pending.await()
            }
            assertEquals("Memory kept.", remove(false).text)
            assertEquals(
                id,
                store.data.value.memories
                    .single()
                    .id,
            )
            assertEquals("Memory removed.", remove(true).text)
            assertTrue(
                store.data.value.memories
                    .isEmpty(),
            )
            assertTrue(
                store.data.value.trustedShares
                    .isEmpty(),
            )

            val current = store.data.value
            val privateState = current.copy(preferences = current.preferences.copy(mode = BrainMode.Private))
            tasks.run(AgentIntent.Search("Elon Musk", ResearchMode.Background, true), privateState) {}
            assertTrue(fixture.requests.isEmpty())
        }
}

private class MemoryFixture : DataStore<FoundationState> {
    override val data = MutableStateFlow(FoundationState())

    override suspend fun updateData(transform: suspend (FoundationState) -> FoundationState): FoundationState =
        transform(data.value).also { data.value = it }
}
