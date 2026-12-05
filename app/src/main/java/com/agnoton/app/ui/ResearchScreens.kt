package com.agnoton.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.agnoton.app.agent.ApprovalRequest
import com.agnoton.app.agent.matchesQuery
import com.agnoton.app.agent.publicUrl
import com.agnoton.app.data.MemoryNote
import com.agnoton.app.data.Message
import com.agnoton.app.data.WebSource
import com.agnoton.design.AgnotonSpacing

@Composable
internal fun ToolApproval(
    request: ApprovalRequest,
    onDecision: (Boolean, Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onDecision(false, false) },
        title = { Text(request.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.small)) {
                Text(request.detail)
                if (request.allowScope) {
                    TextButton(onClick = { onDecision(true, true) }) { Text("Always allow links from this site") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDecision(true, false) }) {
                Text(if (request.risk == com.agnoton.app.agent.Risk.L3) "Forget" else "Allow once")
            }
        },
        dismissButton = { TextButton(onClick = { onDecision(false, false) }) { Text("Cancel") } },
    )
}

@Composable
internal fun ResearchEvidence(
    message: Message,
    onSource: (WebSource) -> Unit,
) {
    if (message.sources.isNotEmpty()) {
        Text("Sources", style = MaterialTheme.typography.labelLarge)
        for (source in message.sources) {
            TextButton(onClick = { onSource(source) }, modifier = Modifier.fillMaxWidth()) { Text(source.title) }
        }
    }
    if (message.steps.isNotEmpty()) {
        var expanded by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide checked steps" else "Checked steps") }
        if (expanded) {
            for (step in message.steps) Text(step, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun WebSourceScreen(
    source: WebSource?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var message by rememberSaveable { mutableStateOf("") }
    ReadingColumn {
        ResearchHeader("Source reader", onBack)
        if (source != null) {
            Text(source.title, style = MaterialTheme.typography.headlineMedium)
            Text(publicUrl(source.url)?.host.orEmpty(), style = MaterialTheme.typography.labelLarge)
            if (source.text.isNotBlank()) Text(source.text, style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = {
                publicUrl(source.url)?.let { url ->
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, url.toString().toUri()))
                    } catch (_: ActivityNotFoundException) {
                        message = "No browser is installed on this phone."
                    }
                }
            }) { Text("Open original in browser") }
            if (message.isNotEmpty()) Text(message)
        } else {
            Text("Open a source from Chat to use the reader.")
        }
    }
}

@Composable
internal fun MemoryScreen(
    notes: List<MemoryNote>,
    onBack: () -> Unit,
    onForget: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = notes.asReversed().filter { matchesQuery(it.text, query) }
    ReadingColumn {
        ResearchHeader("Memory", onBack)
        Text("Say ‘Remember’ followed by a note in Chat. Saved notes stay on this phone.")
        OutlinedTextField(
            query,
            { query = it.take(com.agnoton.app.agent.MAX_MEMORY_TEXT) },
            label = { Text("Search memory") },
            singleLine = true,
        )
        if (visible.isEmpty()) Text(if (query.isBlank()) "No saved notes yet." else "No matching notes.")
        for (note in visible) {
            Text(note.text, style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = { onForget(note.id) }) { Text("Forget note") }
            HorizontalDivider()
        }
    }
}

@Composable
private fun ResearchHeader(
    title: String,
    onBack: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}
