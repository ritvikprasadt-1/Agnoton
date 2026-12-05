package com.agnoton.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agnoton.app.FoundationViewModel
import com.agnoton.app.companion.TaskState
import com.agnoton.app.data.FoundationState
import com.agnoton.app.extras.DailyRoutine
import com.agnoton.app.extras.NotificationDigestService
import com.agnoton.app.extras.SharedMaterial
import com.agnoton.app.extras.StudyLibrary
import com.agnoton.app.extras.parseRoutine
import com.agnoton.app.extras.saveRoutine
import com.agnoton.app.extras.scheduleRoutine
import com.agnoton.app.extras.stopRoutine
import com.agnoton.app.extras.studyStore
import com.agnoton.design.AgnotonSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class TodaySection { Briefing, Read, Study, Connections, Privacy }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodayScreen(
    model: FoundationViewModel,
    state: FoundationState,
    shared: SharedMaterial?,
    onSkills: () -> Unit,
    back: () -> Unit,
) {
    val context = LocalContext.current
    val library by context.studyStore.data.collectAsStateWithLifecycle(StudyLibrary())
    val entry = if (shared == null) TodaySection.Briefing else TodaySection.Read
    var selected by remember(shared) { mutableStateOf(entry) }
    ReadingColumn {
        TextButton(onClick = back) { Text("Back") }
        Text("Today", style = MaterialTheme.typography.headlineMedium)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap),
        ) {
            TodaySection.entries.forEach { item ->
                FilterChip(item == selected, { selected = item }, label = { Text(item.name) })
            }
        }
        when (selected) {
            TodaySection.Briefing -> Briefing(model, library, onSkills)
            TodaySection.Read -> ReadLocally(shared)
            TodaySection.Study ->
                StudyCards(
                    library,
                    state.active
                        ?.messages
                        ?.lastOrNull()
                        ?.text
                        .orEmpty(),
                )
            TodaySection.Connections -> ConnectionTools(state.preferences.mode)
            TodaySection.Privacy -> PrivacyDashboard(state.preferences)
        }
    }
}

@Composable
private fun Briefing(
    model: FoundationViewModel,
    library: StudyLibrary,
    onSkills: () -> Unit,
) {
    val context = LocalContext.current
    val tasks by model.queue.dao
        .observe()
        .collectAsStateWithLifecycle(emptyList())
    val due = library.cards.count { it.due <= System.currentTimeMillis() }
    val waiting = tasks.count { it.state == TaskState.Waiting.name || it.state == TaskState.Running.name }
    Text("Your briefing", style = MaterialTheme.typography.titleLarge)
    Text("$waiting active or scheduled tasks · $due flashcards due")
    OutlinedButton(onClick = onSkills) { Text("Saved device skills") }
    DigestSection()
    RoutineEditor(library.routines)
    LaunchedEffect(library.routines) {
        library.routines.forEach { scheduleRoutine(context, it) }
    }
}

@Composable
private fun DigestSection() {
    val context = LocalContext.current
    val connected by NotificationDigestService.connected.collectAsStateWithLifecycle()
    var counts by remember { mutableStateOf(emptyList<Pair<String, Int>>()) }
    var notice by remember { mutableStateOf("") }
    Text("Notification digest", style = MaterialTheme.typography.titleMedium)
    Text(if (connected) "Counts by app. Message text is excluded." else "Grant Notification access to count alerts.")
    OutlinedButton(onClick = {
        try {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            notice = "Open Notification access in Android Settings."
        }
    }) { Text("Notification access") }
    if (connected) {
        OutlinedButton(onClick = { counts = NotificationDigestService.counts(context.packageName) }) {
            Text("Count notifications")
        }
        counts.forEach { (name, count) -> Text("$name · $count") }
    }
    if (notice.isNotBlank()) Text(notice)
}

@Composable
@Suppress("LongMethod")
private fun RoutineEditor(routines: List<DailyRoutine>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var charging by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    val save: (String) -> Unit = { text ->
        scope.launch {
            val routine = parseRoutine(text, charging)
            notice =
                try {
                    when {
                        routine == null -> "Use “Every day at 08:00 read my briefing”."
                        saveRoutine(context, routine) -> "Routine scheduled."
                        else -> "The routine list is full."
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    "Agnoton could not schedule the routine."
                }
        }
    }
    Text("Routines", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap)) {
        OutlinedButton(onClick = { save("Every day at 08:00 Morning briefing") }) { Text("Morning briefing") }
        OutlinedButton(onClick = { save("Every day at 20:00 Evening briefing") }) { Text("Evening briefing") }
    }
    OutlinedTextField(
        input,
        { input = it.take(ROUTINE_CHARS) },
        label = { Text("Daily routine") },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Every day at 08:00 water the plants") },
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = charging, onCheckedChange = { charging = it })
        Text("Only while charging")
    }
    Button(onClick = { save(input) }, enabled = input.isNotBlank()) { Text("Schedule routine") }
    routines.forEach { routine ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${routine.time} · ${routine.title}", modifier = Modifier.weight(1f))
            TextButton(onClick = { scope.launch { stopRoutine(context, routine.id) } }) { Text("Stop") }
        }
    }
    if (notice.isNotBlank()) Text(notice)
}

private const val ROUTINE_CHARS = 160
