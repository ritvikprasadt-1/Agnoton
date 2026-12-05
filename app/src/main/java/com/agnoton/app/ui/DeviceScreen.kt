package com.agnoton.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agnoton.app.device.DeviceControl
import com.agnoton.app.device.DeviceMode
import com.agnoton.app.device.DeviceOperation
import com.agnoton.app.device.DeviceRequest
import com.agnoton.app.device.DeviceResult
import com.agnoton.app.device.DeviceSkill
import com.agnoton.app.device.DeviceStep
import com.agnoton.app.device.DeviceTarget
import com.agnoton.app.device.EditionDeviceBridge
import com.agnoton.app.device.MAX_INPUT_LENGTH
import com.agnoton.app.device.MAX_STEPS
import com.agnoton.app.device.settingsShortcuts
import com.agnoton.app.device.verifyPrivateDisplay
import com.agnoton.design.AgnotonSpacing

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun DeviceScreen(
    control: DeviceControl,
    skills: List<DeviceSkill>,
    onSave: (DeviceRequest, String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
) {
    val activity = LocalActivity.current ?: return
    val owner = LocalLifecycleOwner.current
    val status by control.state.collectAsStateWithLifecycle()
    var capabilities by remember { mutableStateOf(EditionDeviceBridge.current()) }
    var mode by remember { mutableStateOf(DeviceMode.Visible) }
    var target by remember { mutableStateOf<DeviceTarget?>(null) }
    var steps by remember { mutableStateOf(emptyList<DeviceStep>()) }
    var input by remember { mutableStateOf("") }
    var approval by remember { mutableStateOf<DeviceRequest?>(null) }
    var skillName by remember { mutableStateOf("") }
    var deleteSkill by remember { mutableStateOf<DeviceSkill?>(null) }
    DisposableEffect(owner) {
        val watcher =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) capabilities = EditionDeviceBridge.current()
            }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher) }
    }

    ReadingColumn {
        TextButton(onClick = onBack) { Text("Back") }
        Text("Device control", style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.gap)) {
            DeviceMode.entries.forEach { item ->
                FilterChip(selected = mode == item, onClick = { mode = item }, label = { Text(item.name) })
            }
        }
        DeviceReadiness(mode, capabilities.visibleAccess) {
            activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        if (mode == DeviceMode.Background && EditionDeviceBridge.SUPPORTS_ACCESSIBILITY) {
            IsolatedDisplayCheck { verifyPrivateDisplay(activity) }
        }
        if (mode == DeviceMode.Visible) {
            AppPicker(control, target) { selected ->
                if (selected != target) {
                    target = selected
                    steps = emptyList()
                    input = ""
                }
            }
            target?.let { selected ->
                val available = !status.running
                Button(onClick = { control.start(activity, DeviceRequest(selected)) }, enabled = available) {
                    Text("Open app")
                }
                if (capabilities.visibleAccess) {
                    OutlinedButton(
                        onClick = { approval = DeviceRequest(selected, inspect = true) },
                        enabled = available,
                    ) { Text("Inspect controls") }
                    DeviceSteps(steps, input, capabilities.vision, { steps = it }, { input = it }) {
                        approval = DeviceRequest(selected, steps = steps, input = input)
                    }
                }
            }
            if (status.running) OutlinedButton(onClick = control::stop) { Text("Stop device action") }
            status.result?.let { DeviceRunSummary(it) }
            status.recorded?.let { verified ->
                DeviceRecorder(skillName, { skillName = it }) {
                    onSave(verified, skillName.trim())
                    skillName = ""
                    control.dismissRecording()
                }
            }
            SavedDeviceSkills(skills, { deleteSkill = it }) { skill ->
                target = skill.target
                steps = skill.steps
                input = ""
            }
            Text("System shortcuts", style = MaterialTheme.typography.titleMedium)
            settingsShortcuts.forEach { (label, action) ->
                OutlinedButton(onClick = { control.settings(activity, action) }, enabled = !status.running) {
                    Text(label)
                }
            }
        }
    }
    approval?.let { request ->
        DeviceApproval(request, onClose = { approval = null }) {
            control.start(activity, request)
            approval = null
            input = ""
        }
    }
    deleteSkill?.let { skill ->
        AlertDialog(
            onDismissRequest = { deleteSkill = null },
            title = { Text("Remove this skill?") },
            text = { Text(skill.name) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(skill.id)
                    deleteSkill = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { deleteSkill = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DeviceReadiness(
    mode: DeviceMode,
    visible: Boolean,
    openAccessibility: () -> Unit,
) {
    when {
        mode == DeviceMode.Background ->
            Text(
                "Scheduled tasks and public web research can run in the background. " +
                    "Hidden app control requires device qualification.",
            )
        visible -> Text("Visible controls ready. Agnoton shows a Stop button while it acts.")
        EditionDeviceBridge.SUPPORTS_ACCESSIBILITY -> {
            Text("You can open apps now. Enable Agnoton in Accessibility settings to use their controls.")
            OutlinedButton(onClick = openAccessibility) { Text("Open Accessibility settings") }
        }
        else -> Text("Android intents are ready. Choose an app or a system settings screen.")
    }
}

@Composable
private fun AppPicker(
    control: DeviceControl,
    target: DeviceTarget?,
    onPick: (DeviceTarget) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf(emptyList<DeviceTarget>()) }
    Column {
        OutlinedButton(onClick = {
            apps = control.apps()
            open = true
        }) { Text(target?.title ?: "Choose an app") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (apps.isEmpty()) Text("No launchable apps found")
            apps.forEach { app ->
                DropdownMenuItem(text = { Text(app.title) }, onClick = {
                    onPick(app)
                    open = false
                })
            }
        }
    }
}

@Composable
private fun DeviceSteps(
    steps: List<DeviceStep>,
    input: String,
    vision: Boolean,
    change: (List<DeviceStep>) -> Unit,
    onInput: (String) -> Unit,
    onRun: () -> Unit,
) {
    steps.forEachIndexed { index, step ->
        DeviceStepEditor(index, step, { edited -> change(steps.toMutableList().apply { set(index, edited) }) }) {
            change(steps.filterIndexed { position, _ -> position != index })
        }
    }
    if (steps.size < MAX_STEPS) {
        Column {
            OutlinedButton(onClick = { change(steps + DeviceStep(DeviceOperation.Click, "")) }) { Text("Add tap") }
            OutlinedButton(onClick = { change(steps + DeviceStep(DeviceOperation.EnterText, "")) }) {
                Text("Add text entry")
            }
            if (vision) {
                OutlinedButton(onClick = { change(steps + DeviceStep(DeviceOperation.VisionTap, "")) }) {
                    Text("Add visual tap")
                }
            }
        }
    }
    if (steps.any { it.operation == DeviceOperation.EnterText }) {
        OutlinedTextField(
            value = input,
            onValueChange = { onInput(it.take(MAX_INPUT_LENGTH)) },
            label = { Text("Text for this run") },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (steps.isNotEmpty()) Button(onClick = onRun) { Text("Review device actions") }
}

@Composable
private fun DeviceStepEditor(
    index: Int,
    step: DeviceStep,
    change: (DeviceStep) -> Unit,
    remove: () -> Unit,
) {
    Text("${index + 1}. ${step.operation.label()}", style = MaterialTheme.typography.titleMedium)
    if (step.operation == DeviceOperation.VisionTap) {
        Text("Choose a position inside the app window. A visual change near the tap is the verification.")
        DeviceField(step.horizontalPercent.toString(), "From left (%)") {
            it.toIntOrNull()?.let { value -> change(step.copy(horizontalPercent = value)) }
        }
        DeviceField(step.verticalPercent.toString(), "From top (%)") {
            it.toIntOrNull()?.let { value -> change(step.copy(verticalPercent = value)) }
        }
    } else {
        DeviceField(step.resource, "Control ID") { change(step.copy(resource = it)) }
        if (step.operation == DeviceOperation.Click) {
            DeviceField(step.evidence, "ID that appears after the tap") { change(step.copy(evidence = it)) }
        }
    }
    TextButton(onClick = remove) { Text("Remove action ${index + 1}") }
}

@Composable
private fun DeviceField(
    value: String,
    label: String,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        { change(it.take(MAX_FIELD_CHARS)) },
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
    )
}

@Composable
private fun DeviceApproval(
    request: DeviceRequest,
    onClose: () -> Unit,
    confirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (request.inspect) "Inspect app controls?" else "Run actions on this phone?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(request.target.title)
                if (request.inspect) Text("Agnoton will open the app and read its control IDs.")
                request.steps.forEach { step ->
                    val detail =
                        if (step.operation == DeviceOperation.VisionTap) {
                            "${step.horizontalPercent}% from left, ${step.verticalPercent}% from top"
                        } else {
                            step.resource
                        }
                    Text("${step.operation.label()} · $detail")
                }
                if (request.input.isNotBlank()) Text("Text to enter: ${request.input}")
            }
        },
        confirmButton = { TextButton(onClick = confirm) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun DeviceRunSummary(result: DeviceResult) {
    when (result) {
        DeviceResult.HandedOff -> Text("Android accepted the open request.")
        is DeviceResult.Failed -> Text(result.reason, color = MaterialTheme.colorScheme.error)
        is DeviceResult.Verified ->
            Text(
                if (result.recordable) {
                    "Verified ${result.steps} device actions."
                } else {
                    "Observed a local visual change for the tap. Visual taps are not saved in skills."
                },
            )
        is DeviceResult.Inspected -> {
            Text(if (result.truncated) "Control IDs from the partial snapshot" else "Control IDs")
            if (result.controls.isEmpty()) Text("This screen exposes no control IDs.")
            result.controls.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun DeviceRecorder(
    name: String,
    change: (String) -> Unit,
    save: () -> Unit,
) {
    Text("Save these verified actions as a skill")
    DeviceField(name, "Skill name", change)
    OutlinedButton(onClick = save, enabled = name.isNotBlank()) { Text("Save skill") }
}

@Composable
private fun SavedDeviceSkills(
    skills: List<DeviceSkill>,
    onDelete: (DeviceSkill) -> Unit,
    onLoad: (DeviceSkill) -> Unit,
) {
    if (skills.isEmpty()) return
    Text("Saved skills", style = MaterialTheme.typography.titleMedium)
    skills.forEach { skill ->
        Column {
            OutlinedButton(onClick = { onLoad(skill) }) { Text(skill.name) }
            Text("${skill.target.title} · ${skill.steps.size} actions")
            TextButton(onClick = { onDelete(skill) }) { Text("Remove ${skill.name}") }
        }
    }
}

private fun DeviceOperation.label() =
    when (this) {
        DeviceOperation.Click -> "Tap"
        DeviceOperation.EnterText -> "Enter text"
        DeviceOperation.VisionTap -> "Visual tap"
    }

private const val MAX_FIELD_CHARS = 128
