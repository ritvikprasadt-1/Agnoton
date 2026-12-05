package com.agnoton.app.data

import androidx.datastore.core.DataStore
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
internal data class BoardLibrary(
    val activeId: String? = null,
    val boards: List<SavedBoard> = emptyList(),
)

@Serializable
internal data class SavedBoard(
    val id: String,
    val title: String = "Untitled board",
    val updatedAt: Long = 0,
    val pinned: Boolean = false,
    val snapshot: String = "",
    val page: Int = 0,
    val elapsed: Int = 0,
    val renamed: Boolean = false,
)

internal class Boards(
    private val store: DataStore<BoardLibrary>,
) {
    val data = store.data

    suspend fun create(): SavedBoard {
        val board = SavedBoard(UUID.randomUUID().toString(), updatedAt = System.currentTimeMillis())
        store.updateData { it.copy(activeId = board.id, boards = it.boards + board) }
        return board
    }

    suspend fun open(id: String?) {
        store.updateData { library ->
            if (id == null || library.boards.any { it.id == id }) library.copy(activeId = id) else library
        }
    }

    suspend fun save(
        id: String,
        title: String,
        snapshot: String,
    ) = update(id) { current ->
        current.copy(
            title = if (current.renamed || title.isBlank()) current.title else title.take(BOARD_TITLE_LIMIT),
            snapshot = snapshot,
            updatedAt = System.currentTimeMillis(),
        )
    }

    suspend fun position(
        id: String,
        page: Int,
        elapsed: Int,
    ) = update(id) {
        it.copy(page = page.coerceIn(0, MAX_BOARD_PAGE), elapsed = elapsed.coerceIn(0, MAX_BOARD_POSITION))
    }

    suspend fun pin(id: String) = update(id) { it.copy(pinned = !it.pinned) }

    suspend fun rename(
        id: String,
        title: String,
    ) = update(id) {
        it.copy(title = title.trim().take(BOARD_TITLE_LIMIT), renamed = true)
    }

    private suspend fun update(
        id: String,
        change: (SavedBoard) -> SavedBoard,
    ) {
        store.updateData { library ->
            library.copy(boards = library.boards.map { if (it.id == id) change(it) else it })
        }
    }
}

internal const val BOARD_FILE_LIMIT = 24_000_000
internal const val BOARD_SNAPSHOT_LIMIT = 850_000

internal const val BOARD_TITLE_LIMIT = 100
private const val MAX_BOARD_PAGE = 255
private const val MAX_BOARD_POSITION = 30_000
