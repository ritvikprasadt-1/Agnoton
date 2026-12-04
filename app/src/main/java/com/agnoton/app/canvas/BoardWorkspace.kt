package com.agnoton.app.canvas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agnoton.app.BuildConfig
import com.agnoton.app.FoundationViewModel
import com.agnoton.app.data.BOARD_SNAPSHOT_LIMIT
import com.agnoton.app.data.BOARD_TITLE_LIMIT
import com.agnoton.app.data.BoardLibrary
import com.agnoton.app.data.FoundationState
import com.agnoton.app.data.Preferences
import com.agnoton.app.data.SavedBoard
import com.agnoton.app.voice.DictationButton
import com.agnoton.design.AgnotonSpacing
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
@Suppress("LongMethod")
internal fun CanvasScreen(
    foundation: FoundationState,
    model: FoundationViewModel,
    initialTopic: String?,
    onTopicUsed: () -> Unit,
    onChat: () -> Unit,
) {
    val library by model.boards.data.collectAsStateWithLifecycle(BoardLibrary())
    val active = library.boards.firstOrNull { it.id == library.activeId }
    val explanation by model.explainers.state.collectAsStateWithLifecycle()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var draft by rememberSaveable { mutableStateOf("") }
    var request by remember { mutableStateOf<BoardRequest?>(null) }
    var creating by remember { mutableStateOf(false) }

    fun start(
        topic: String,
        newBoard: Boolean,
    ) {
        if (creating) return
        draft = ""
        keyboard?.hide()
        if (!newBoard && active != null) {
            request = BoardRequest(active.id, "topic", topic)
            return
        }
        creating = true
        model.writeBoard {
            try {
                model.explainers.selectLocal()
                val board = create()
                if (topic.isNotBlank()) request = BoardRequest(board.id, "topic", topic)
            } finally {
                creating = false
            }
        }
    }

    LaunchedEffect(initialTopic) {
        if (initialTopic != null) {
            start(initialTopic, true)
            onTopicUsed()
        }
    }
    BackHandler {
        keyboard?.hide()
        scope.launch { if (drawer.isOpen) drawer.close() else drawer.open() }
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = false,
        drawerContent = {
            BoardSidebar(
                library = library,
                previous = foundation.explainers.map { it.topic },
                onNew = {
                    scope.launch { drawer.close() }
                    start("", true)
                },
                onOpen = { id ->
                    model.writeBoard {
                        if (id != library.activeId) {
                            model.explainers.selectLocal()
                            open(id)
                            draft = ""
                        }
                    }
                    scope.launch { drawer.close() }
                },
                onPin = { id -> model.writeBoard { pin(id) } },
                onRename = { id, title -> model.writeBoard { rename(id, title) } },
                onExample = {
                    request = BoardRequest(active?.id, "library")
                    scope.launch { drawer.close() }
                },
                onPrevious = {
                    start(it, true)
                    scope.launch { drawer.close() }
                },
                onChat = onChat,
            )
        },
    ) {
        Column(Modifier.fillMaxSize().imePadding()) {
            BoardHeader(active?.title ?: "Canvas") { scope.launch { drawer.open() } }
            Column(Modifier.weight(1f)) {
                BoardSurface(
                    foundation.preferences.reduceMotion,
                    active,
                    explanation,
                    request,
                    { request = null },
                ) { event ->
                    when (event.optString("type")) {
                        "ask" -> draft = event.optString("question").take(TOPIC_LIMIT)
                        "example" -> start(event.optString("topic").take(TOPIC_LIMIT), true)
                        else -> handleBoardEvent(event, active, model)
                    }
                }
            }
            key(active?.id) {
                BoardComposer(
                    draft,
                    { draft = it.take(TOPIC_LIMIT) },
                    creating || explanation.loading,
                    foundation.preferences,
                    onSpeak = { request = BoardRequest(active?.id, "pause") },
                ) { start(draft.trim(), false) }
            }
        }
    }
}

@Composable
private fun BoardSurface(
    reduceMotion: Boolean,
    board: SavedBoard?,
    state: ExplainerState,
    request: BoardRequest?,
    onRequestUsed: () -> Unit,
    onEvent: (JSONObject) -> Unit,
) {
    var failure by remember(board?.id) { mutableStateOf(false) }
    val dark = MaterialTheme.colorScheme.background.luminance() < DARK_SURFACE_LUMINANCE
    if (failure) {
        TextButton(onClick = { failure = false }) { Text("Reopen board") }
    } else {
        key(board?.id, reduceMotion, dark) {
            SceneSurface(reduceMotion, dark, board, state, request, onRequestUsed) { event ->
                if (event.optString("type") == "rendererGone") failure = true else onEvent(event)
            }
        }
    }
}

private fun handleBoardEvent(
    event: JSONObject,
    board: SavedBoard?,
    model: FoundationViewModel,
) {
    when (event.optString("type")) {
        "generate" ->
            model.explainers.open(
                event.optString("topic"),
                false,
                event.optString("context").take(TOPIC_LIMIT),
            )
        "localSelected" -> model.explainers.selectLocal()
        "illustrate" -> model.explainers.illustrate(event.optString("brief"), event.optString("id"))
        "invalidScene" -> model.explainers.invalid(event.optInt("id"))
        "validScene" -> model.explainers.validated(event.optInt("id"))
        "boardChanged" -> {
            val snapshot = event.optString("snapshot")
            if (board != null && snapshot.length in 1..BOARD_SNAPSHOT_LIMIT) {
                model.writeBoard { save(board.id, event.optString("title"), snapshot) }
            }
        }
        "checkpoint" ->
            if (board != null) {
                model.writeBoard { position(board.id, event.optInt("chapter"), event.optInt("elapsed")) }
            }
    }
}

@Composable
private fun BoardHeader(
    title: String,
    onBoards: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = AgnotonSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBoards) { Icon(Icons.Filled.Menu, "Open boards") }
        Text(
            title,
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BoardComposer(
    draft: String,
    onDraft: (String) -> Unit,
    busy: Boolean,
    prefs: Preferences,
    onSpeak: () -> Unit,
    onSend: () -> Unit,
) {
    val canSend = draft.isNotBlank() && !busy
    var voiceStatus by remember { mutableStateOf("") }
    OutlinedTextField(
        draft,
        onDraft,
        Modifier.fillMaxWidth().padding(horizontal = AgnotonSpacing.inset, vertical = AgnotonSpacing.small),
        shape = MaterialTheme.shapes.extraLarge,
        label = { Text("Ask on this board") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
        leadingIcon = {
            DictationButton(prefs, !busy, { voiceStatus = it }, onSpeak) { text -> onDraft("$draft $text".trim()) }
        },
        supportingText =
            if (voiceStatus.isBlank()) {
                null
            } else {
                { Text(voiceStatus) }
            },
        trailingIcon = {
            IconButton(onClick = onSend, enabled = canSend) { Icon(Icons.AutoMirrored.Filled.Send, "Send to board") }
        },
    )
}

@Composable
private fun BoardSidebar(
    library: BoardLibrary,
    previous: List<String>,
    onNew: () -> Unit,
    onOpen: (String) -> Unit,
    onPin: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onExample: () -> Unit,
    onPrevious: (String) -> Unit,
    onChat: () -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<SavedBoard?>(null) }
    val visible =
        library.boards
            .filter { it.title.contains(search, true) }
            .sortedWith(compareByDescending<SavedBoard> { it.pinned }.thenByDescending { it.updatedAt })
    ModalDrawerSheet(Modifier.fillMaxHeight()) {
        LazyColumn(
            Modifier.padding(AgnotonSpacing.inset),
            verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.small),
        ) {
            item {
                Text("Your boards", style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onNew) { Text("New board") }
                OutlinedTextField(
                    search,
                    { search = it.take(BOARD_TITLE_LIMIT) },
                    label = { Text("Search boards") },
                    singleLine = true,
                )
            }
            items(visible, key = { it.id }) { board ->
                BoardRow(
                    board,
                    board.id == library.activeId,
                    { onOpen(board.id) },
                    { onPin(board.id) },
                    { editing = board },
                )
            }
            if (visible.isEmpty()) {
                item { Text(if (search.isBlank()) "New boards are saved here." else "No matching boards.") }
            }
            if (previous.isNotEmpty() && search.isBlank()) {
                item { Text("Earlier explainers", style = MaterialTheme.typography.titleSmall) }
                items(previous) { topic -> TextButton(onClick = { onPrevious(topic) }) { Text(topic) } }
            }
            if (BuildConfig.CANVAS_EXAMPLES) item { TextButton(onClick = onExample) { Text("Try an example") } }
            item { TextButton(onClick = onChat) { Text("Back to chat") } }
        }
    }
    editing?.let { board ->
        RenameBoard(board.title, { editing = null }) { title ->
            onRename(board.id, title)
            editing = null
        }
    }
}

@Composable
private fun BoardRow(
    board: SavedBoard,
    active: Boolean,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onRename: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.fillMaxWidth()) {
            TextButton(onClick = onOpen) { Text(board.title, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            Row {
                TextButton(onClick = onPin) { Text(if (board.pinned) "Unpin" else "Pin") }
                TextButton(onClick = onRename) { Text("Rename") }
            }
        }
    }
}

@Composable
private fun RenameBoard(
    title: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by rememberSaveable(title) { mutableStateOf(title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename board") },
        text = {
            OutlinedTextField(
                name,
                { name = it.take(BOARD_TITLE_LIMIT) },
                singleLine = true,
                label = { Text("Board name") },
            )
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private const val DARK_SURFACE_LUMINANCE = 0.5f
