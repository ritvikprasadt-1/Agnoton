package com.agnoton.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.agnoton.app.FoundationViewModel
import com.agnoton.app.TITLE_CHARS
import com.agnoton.app.data.Conversation
import com.agnoton.design.AgnotonSpacing

@Composable
internal fun HistoryScreen(
    chats: List<Conversation>,
    model: FoundationViewModel,
    onOpen: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Conversation?>(null) }
    var deleting by remember { mutableStateOf<Conversation?>(null) }
    val results =
        remember(chats, query) {
            chats
                .filter {
                    it.title.contains(query, ignoreCase = true) ||
                        it.messages.any { turn ->
                            turn.text.contains(query, ignoreCase = true)
                        }
                }.sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAt })
        }
    ReadingColumn {
        Text("History", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(TITLE_CHARS) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Search chats") },
            singleLine = true,
        )
        if (results.isEmpty()) {
            val hint = if (chats.isEmpty()) "Start a chat and it will appear here." else "No chats match your search."
            Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        for (chat in results) {
            HistoryCard(chat, { onOpen(chat.id) }, { model.pinChat(chat.id) }, { editing = chat }, { deleting = chat })
        }
    }
    editing?.let { chat ->
        RenameDialog(chat.title, { editing = null }) { title ->
            model.renameChat(chat.id, title)
            editing = null
        }
    }
    deleting?.let { chat ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete chat?") },
            text = { Text(chat.title) },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    model.deleteChat(chat.id)
                    deleting = null
                }) { Text("Delete") }
            },
        )
    }
}

@Composable
private fun HistoryCard(
    chat: Conversation,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().padding(AgnotonSpacing.inset),
            verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.tiny),
        ) {
            Surface(
                onClick = onOpen,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(vertical = AgnotonSpacing.small)) {
                    Text(
                        chat.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    chat.messages.lastOrNull()?.let {
                        Text(
                            it.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            HistoryActions(chat.pinned, onPin, onRename, onDelete)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HistoryActions(
    pinned: Boolean,
    onPin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    androidx.compose.foundation.layout.FlowRow {
        TextButton(onClick = onPin) { Text(if (pinned) "Unpin" else "Pin") }
        TextButton(onClick = onRename) { Text("Rename") }
        TextButton(onClick = onDelete) { Text("Delete") }
    }
}

@Composable
private fun RenameDialog(
    title: String,
    onClose: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by rememberSaveable(title) { mutableStateOf(title) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Rename chat") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.take(TITLE_CHARS) },
                label = { Text("Chat name") },
                singleLine = true,
            )
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = { onConfirm(value) }, enabled = value.isNotBlank()) { Text("Save") } },
    )
}
