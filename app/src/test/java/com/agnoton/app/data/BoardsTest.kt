package com.agnoton.app.data

import androidx.datastore.core.DataStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardsTest {
    @Test
    fun overlappingBoardUpdatesKeepBothSnapshotsAndRestoreTheSelectedBoard() =
        runBlocking {
            val boards = Boards(LibraryStore())
            val pendulum = boards.create()
            val graph = boards.create()
            assertNotEquals(pendulum.id, graph.id)

            listOf(
                async { boards.save(pendulum.id, "Pendulum", "pendulum-section") },
                async { boards.save(graph.id, "Graph", "graph-section") },
                async { boards.rename(pendulum.id, "Motion notes") },
                async { boards.position(pendulum.id, page = 1, elapsed = 1_250) },
            ).awaitAll()
            boards.pin(pendulum.id)
            boards.open(pendulum.id)

            val persisted = Json.encodeToString(BoardLibrary.serializer(), boards.data.first())
            val decoded = Json.decodeFromString(BoardLibrary.serializer(), persisted)
            val restored = Boards(LibraryStore(decoded)).data.first()
            assertEquals(pendulum.id, restored.activeId)
            val resumed = restored.boards.single { it.id == pendulum.id }
            assertEquals("Motion notes", resumed.title)
            assertTrue(resumed.pinned)
            assertEquals(1, resumed.page)
            assertEquals(1_250, resumed.elapsed)
            assertEquals("pendulum-section", resumed.snapshot)
            assertEquals("graph-section", restored.boards.single { it.id == graph.id }.snapshot)
        }
}

private class LibraryStore(
    initial: BoardLibrary = BoardLibrary(),
) : DataStore<BoardLibrary> {
    private val mutex = Mutex()
    override val data = MutableStateFlow(initial)

    override suspend fun updateData(transform: suspend (BoardLibrary) -> BoardLibrary): BoardLibrary =
        mutex.withLock {
            transform(data.value).also { data.value = it }
        }
}
