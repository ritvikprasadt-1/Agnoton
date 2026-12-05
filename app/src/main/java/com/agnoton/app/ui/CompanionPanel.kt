package com.agnoton.app.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.agnoton.app.FoundationViewModel
import com.agnoton.app.MAX_PROMPT_CHARS
import com.agnoton.app.companion.CompanionLive
import com.agnoton.app.companion.CompanionNotifications
import com.agnoton.app.companion.CompanionStatus
import com.agnoton.app.companion.CompanionTask
import com.agnoton.app.companion.MAX_DELAY_MINUTES
import com.agnoton.app.companion.TaskContent
import com.agnoton.app.companion.TaskKind
import com.agnoton.app.companion.TaskState
import com.agnoton.app.companion.companionMayShow
import com.agnoton.app.companion.decodeTask
import com.agnoton.app.data.Preferences
import com.agnoton.app.data.ResearchMode
import com.agnoton.app.data.WebSource
import com.agnoton.app.voice.DictationButton
import com.agnoton.design.AgnotonSize
import com.agnoton.design.AgnotonSpacing
import com.agnoton.design.CoreOrb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
internal fun rememberCompanionSafety(): Boolean {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var safe by remember { mutableStateOf(false) }
    LaunchedEffect(owner, context) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (true) {
                    safe = companionMayShow(context)
                    delay(SAFETY_REFRESH_MS)
                }
            } finally {
                safe = false
            }
        }
    }
    return safe
}

@Composable
internal fun CompanionOrb(
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val status by CompanionLive.state.collectAsStateWithLifecycle()
    IconButton(onClick = onOpen, modifier = modifier.semantics { contentDescription = "Open companion" }) {
        CoreOrb(Modifier.size(AgnotonSize.tap), active = status != CompanionStatus.Idle, reduceMotion = reduceMotion)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
internal fun CompanionPanel(
    model: FoundationViewModel,
    prefs: Preferences,
    close: () -> Unit,
    send: (String) -> Unit,
    canvas: (String) -> Unit,
) {
    val queue by model.queue.dao
        .observe()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val status by CompanionLive.state.collectAsStateWithLifecycle()
    var schedule by remember { mutableStateOf(false) }
    var showSetup by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(model) {
        try {
            model.queue.recover()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            feedback = "Agnoton could not recover pending tasks."
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = close, sheetState = sheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(AgnotonSpacing.large),
            verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap),
        ) {
            Text("Companion", style = MaterialTheme.typography.headlineMedium)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(status.label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = model::stopAll) { Text("Stop all") }
            }
            CompanionModeRow(prefs.researchMode) { mode -> model.updatePreferences { it.copy(researchMode = mode) } }
            CompanionComposer(
                prefs,
                draft,
                { draft = it },
                status == CompanionStatus.Idle,
                { feedback = it },
                send = { if (draft.isNotBlank()) send(draft.trim()) },
                canvas = { canvas(draft.trim()) },
            )
            OutlinedButton(onClick = { schedule = !schedule }) {
                Text(if (schedule) "Close scheduling" else "Schedule a task")
            }
            if (schedule) {
                CompanionSchedule(draft) { kind, request, minutes ->
                    scope.launch { feedback = model.scheduleCompanion(kind, request, minutes) }
                }
            }
            if (feedback.isNotBlank()) Text(feedback, color = MaterialTheme.colorScheme.primary)
            CompanionTaskList(queue, onStop = { id -> scope.launch { model.queue.stop(id) } }) { source ->
                close()
                model.openSource(source)
            }
            TextButton(onClick = { showSetup = !showSetup }) {
                Text(if (showSetup) "Hide setup" else "Companion setup")
            }
            if (showSetup) CompanionSetup(prefs, model)
        }
    }
}

@Composable
private fun CompanionModeRow(
    mode: ResearchMode,
    onMode: (ResearchMode) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap)) {
        ResearchMode.entries.forEach { option ->
            FilterChip(selected = mode == option, onClick = { onMode(option) }, label = { Text(option.name) })
        }
    }
    Text(
        if (mode == ResearchMode.Background) {
            "Public web research can finish without opening a reader."
        } else {
            "Source pages open in Agnoton’s reader."
        },
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
@Suppress("LongParameterList")
private fun CompanionComposer(
    prefs: Preferences,
    draft: String,
    onDraft: (String) -> Unit,
    idle: Boolean,
    status: (String) -> Unit,
    send: () -> Unit,
    canvas: () -> Unit,
) {
    OutlinedTextField(
        value = draft,
        onValueChange = { onDraft(it.take(MAX_PROMPT_CHARS)) },
        label = { Text("Ask Agnoton") },
        modifier = Modifier.fillMaxWidth(),
        trailingIcon = { DictationButton(prefs, idle, status, onText = onDraft) },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap)) {
        Button(onClick = send, enabled = idle && draft.isNotBlank()) { Text("Send to Chat") }
        OutlinedButton(onClick = canvas, enabled = draft.isNotBlank()) { Text("Open Canvas") }
    }
}

@Composable
private fun CompanionSchedule(
    starter: String,
    add: (TaskKind, String, Int) -> Unit,
) {
    var request by remember { mutableStateOf(starter) }
    var type by remember { mutableStateOf(TaskKind.Reminder) }
    var minutes by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap)) {
        TaskKind.entries.forEach { kind ->
            FilterChip(selected = type == kind, onClick = { type = kind }, label = { Text(kind.label) })
        }
    }
    OutlinedTextField(
        request,
        { request = it.take(MAX_PROMPT_CHARS) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(type.label) },
    )
    OutlinedTextField(
        minutes,
        { minutes = it.filter(Char::isDigit).take(DELAY_DIGITS) },
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        label = { Text("Minutes from now (0–1440)") },
        singleLine = true,
    )
    val delay = minutes.toIntOrNull()?.takeIf { it in 0..MAX_DELAY_MINUTES }
    Button(
        onClick = { if (delay != null) add(type, request, delay) },
        enabled = delay != null && request.isNotBlank(),
    ) { Text("Add to queue") }
    Text(
        if (type == TaskKind.Chat) {
            "Sends only this prompt to your configured gateway when connected."
        } else {
            "Android schedules these tasks when it can. Notifications omit their contents."
        },
    )
}

@Composable
private fun CompanionTaskList(
    queue: List<CompanionTask>,
    onStop: (String) -> Unit,
    takeOver: (WebSource) -> Unit,
) {
    var expanded by remember { mutableStateOf<String?>(null) }
    Text("Tasks", style = MaterialTheme.typography.titleMedium)
    if (queue.isEmpty()) Text("No scheduled tasks yet.")
    queue.take(PANEL_TASK_LIMIT).forEach { task ->
        val time =
            remember(task.due) {
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(task.due))
            }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { expanded = if (expanded == task.id) null else task.id },
                modifier = Modifier.weight(1f),
            ) {
                Text("${task.kind} · ${task.state} · $time")
            }
            if (task.state == TaskState.Waiting.name || task.state == TaskState.Running.name) {
                TextButton(onClick = { onStop(task.id) }) { Text("Stop") }
            }
        }
        if (task.id == expanded) TaskDetails(task, takeOver)
    }
    if (queue.size > PANEL_TASK_LIMIT) Text("Showing the $PANEL_TASK_LIMIT latest tasks.")
}

@Composable
private fun TaskDetails(
    task: CompanionTask,
    takeOver: (WebSource) -> Unit,
) {
    val content by produceState<TaskContent?>(null, task) {
        value =
            try {
                decodeTask(task.payload)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                TaskContent(answer = "Could not read the stored task.")
            }
    }
    content?.let { item ->
        if (item.request.isNotBlank()) Text(item.request)
        if (item.answer.isNotBlank()) Text(item.answer)
        item.sources.firstOrNull()?.let { source ->
            OutlinedButton(onClick = { takeOver(source) }) { Text("Take over in source reader") }
        }
    }
}

@Composable
internal fun CompanionSetup(
    prefs: Preferences,
    model: FoundationViewModel,
) {
    val context = LocalContext.current
    var notice by remember { mutableStateOf("") }
    val notifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notice = if (granted) "Companion notifications enabled." else "Notification permission is off."
        }
    val role =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            notice =
                if (holdsAssistant(context)) "Agnoton is your Android assistant." else "Assistant preference unchanged."
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Show the in-app companion orb", modifier = Modifier.weight(1f))
        Switch(checked = prefs.companionEnabled, onCheckedChange = { enabled ->
            model.updatePreferences { it.copy(companionEnabled = enabled) }
        })
    }
    OutlinedButton(onClick = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !CompanionNotifications.allowed(context)) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent =
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            openAndroid(context, intent) { notice = it }
        }
    }) { Text("Set up notifications") }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val manager = context.getSystemService(RoleManager::class.java)
        if (manager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
            OutlinedButton(onClick = { role.launch(manager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)) }) {
                Text("Choose Agnoton as Android assistant")
            }
        }
    }
    Text("On OPPO, look under Battery → App battery management.")
    Text("On Samsung, look under Battery → Background usage limits → Never auto sleeping apps.")
    OutlinedButton(onClick = {
        openAndroid(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) { notice = it }
    }) { Text("Open Android battery settings") }
    Text("Hidden display peek and take-over become available after the Shizuku isolation tests pass.")
    if (notice.isNotBlank()) Text(notice)
}

private fun holdsAssistant(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)

private fun openAndroid(
    context: Context,
    intent: Intent,
    failure: (String) -> Unit,
) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        failure("Open Android Settings and search for this option.")
    }
}

private const val DELAY_DIGITS = 4
private const val PANEL_TASK_LIMIT = 16
private const val SAFETY_REFRESH_MS = 700L
