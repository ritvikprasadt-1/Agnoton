@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.agnoton.app.ui

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import com.agnoton.app.FoundationViewModel
import com.agnoton.app.brain.local.DOWNLOAD_BYTES
import com.agnoton.app.brain.local.DOWNLOAD_MESSAGE
import com.agnoton.app.brain.local.DeviceProfiler
import com.agnoton.app.brain.local.DeviceTier
import com.agnoton.app.brain.local.EngineFailure
import com.agnoton.app.brain.local.EngineInfo
import com.agnoton.app.brain.local.GenerationEvent
import com.agnoton.app.brain.local.GenerationRequest
import com.agnoton.app.brain.local.LoadOptions
import com.agnoton.app.brain.local.MessageRole
import com.agnoton.app.brain.local.ModelBackend
import com.agnoton.app.brain.local.ModelManifest
import com.agnoton.app.brain.local.ModelMessage
import com.agnoton.app.brain.local.Part
import com.agnoton.app.data.Preferences
import com.agnoton.design.AgnotonSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.UUID

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun ModelLab(
    prefs: Preferences,
    vm: FoundationViewModel,
    back: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val brain = vm.brain
    val profiler = remember { DeviceProfiler(context.applicationContext) }
    val catalog =
        remember {
            brain.models.catalog.models
                .filter { !it.experimental || prefs.localBrain.labModels }
        }
    var selected by remember { mutableStateOf(catalog.first()) }
    var profile by remember { mutableStateOf(profiler.profile()) }
    var backend by remember { mutableStateOf(ModelBackend.GPU) }
    var thinking by remember { mutableStateOf(false) }
    var mtp by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var imported by remember { mutableStateOf(0L) }
    var installed by remember(selected) { mutableStateOf(brain.models.installed(selected)) }
    var loaded by remember { mutableStateOf(brain.host.info()) }
    var firstToken by remember { mutableStateOf<Long?>(null) }
    var usage by remember { mutableStateOf<GenerationEvent.Usage?>(null) }
    var run by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf("") }
    val progress = remember(selected) { if (selected.supported) brain.models.progress(selected) else null }
    val work = progress?.collectAsStateWithLifecycle(initialValue = null)?.value
    if (work?.state == WorkInfo.State.SUCCEEDED && !installed) installed = brain.models.installed(selected)
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                scope.launch {
                    status =
                        labAction {
                            writeReport(context, uri, report)
                            "Benchmark saved."
                        }
                }
            }
        }
    val importPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selection ->
            if (selection != null) {
                busy = true
                imported = 0
                run =
                    scope.launch {
                        try {
                            val target = selected
                            status =
                                labAction {
                                    brain.models.importFile(target, selection) { imported = it }
                                    installed = brain.models.installed(target)
                                    "Verified and installed."
                                }
                        } finally {
                            busy = false
                        }
                    }
            }
        }

    fun options(benchmark: Boolean) = LoadOptions(backend, mtp, benchmark, prefs.localBrain.npu)

    fun runModel(
        benchmark: Boolean,
        generate: Boolean,
    ) {
        val input = prompt.trim().ifBlank { "Explain how the Moon stays in orbit in three short sentences." }
        busy = true
        status = "Verifying file and loading ${selected.displayName}…"
        run =
            scope.launch {
                try {
                    status =
                        labAction {
                            val info = brain.host.load(selected, options(benchmark))
                            loaded = info
                            if (!generate) return@labAction "Model ready."
                            reply = ""
                            firstToken = null
                            usage = null
                            status = "Generating locally…"
                            val start = SystemClock.elapsedRealtime()
                            val id = UUID.randomUUID().toString()
                            val request =
                                GenerationRequest(
                                    id,
                                    listOf(ModelMessage(MessageRole.User, listOf(Part.Text(input)))),
                                    thinking = thinking,
                                )
                            brain.host.generate(request).collect { event ->
                                when (event) {
                                    is GenerationEvent.Token -> {
                                        if (firstToken == null) firstToken = SystemClock.elapsedRealtime() - start
                                        reply = (reply + event.text).take(LAB_REPLY_LIMIT)
                                    }
                                    is GenerationEvent.Usage -> usage = event
                                    is GenerationEvent.Error -> throw EngineFailure(event.code, event.message)
                                    else -> Unit
                                }
                            }
                            if (reply.isBlank()) error("The selected model returned no text.")
                            profile = profiler.profile(readHeadroom = true)
                            if (!benchmark) return@labAction "Reply complete."
                            report =
                                benchmarkJson(
                                    info,
                                    profile.tier,
                                    profile.thermalStatus,
                                    thinking,
                                    mtp,
                                    firstToken,
                                    usage,
                                )
                            saveBenchmark(context, report, save::launch)
                        }
                } finally {
                    busy = false
                }
            }
    }
    ReadingColumn {
        TextButton(onClick = back) { Text("Back") }
        Text("Model Lab", style = MaterialTheme.typography.headlineMedium)
        Text("Verify, load, and benchmark a model on this phone.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small)) {
            catalog.forEach { model ->
                FilterChip(
                    selected == model,
                    { selected = model },
                    enabled = !busy,
                    label = { Text(model.displayName) },
                )
            }
        }
        Text(selected.notes)
        Text("Tier ${profile.tier} · ${profile.soc} · Android ${Build.VERSION.RELEASE}")
        if (selected.supported) {
            InstallState(selected, installed, work, imported)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small)) {
                OutlinedButton(onClick = { brain.models.enqueue(selected) }, enabled = !busy && !installed) {
                    Text("Download on Wi-Fi")
                }
                OutlinedButton(onClick = { importPicker.launch(arrayOf("*/*")) }, enabled = !busy && !installed) {
                    Text("Import file")
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        status =
                            labAction {
                                if (brain.host.info()?.modelId == selected.id) brain.host.unload()
                                brain.models.delete(selected)
                                installed = false
                                loaded = brain.host.info()
                                imported = 0L
                                "Model and partial download removed."
                            }
                    }
                }, enabled = !busy && (installed || work != null)) { Text("Remove model or download") }
            }
            Options(
                backend,
                prefs.localBrain.npu,
                thinking,
                mtp,
                !busy,
                { backend = it },
                { thinking = it },
                { mtp = it },
            )
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it.take(LAB_PROMPT_LIMIT) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Test prompt") },
                minLines = 2,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small)) {
                OutlinedButton(onClick = { runModel(false, false) }, enabled = installed && !busy) { Text("Load") }
                OutlinedButton(onClick = {
                    scope.launch {
                        status =
                            labAction {
                                brain.host.unload()
                                loaded = null
                                "Model unloaded."
                            }
                    }
                }, enabled = loaded != null && !busy) { Text("Unload") }
                Button(onClick = { runModel(false, true) }, enabled = installed && !busy && prompt.isNotBlank()) {
                    Text("Generate")
                }
                OutlinedButton(onClick = { runModel(true, true) }, enabled = installed && !busy) {
                    Text("Run benchmark")
                }
                if (busy) {
                    OutlinedButton(onClick = {
                        run?.cancel()
                        status = "Stopped."
                    }) { Text("Stop") }
                }
            }
        }
        if (status.isNotBlank()) Text(status)
        loaded?.let { Text("${it.backend} · load ${it.loadMs} ms · PSS ${it.pssKiB ?: "—"} KiB") }
        firstToken?.let { Text("First token $it ms") }
        usage?.let { Text("Prefill ${it.prefillPerSecond ?: "—"} tok/s · Decode ${it.decodePerSecond ?: "—"} tok/s") }
        profile.thermalStatus?.let { Text("Android thermal status $it") }
        if (reply.isNotBlank()) Text(reply)
        if (report.isNotBlank()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small)) {
                DeviceTier.entries.forEach { measured ->
                    FilterChip(profile.tier == measured, {
                        profiler.saveMeasuredTier(measured)
                        profile = profiler.profile()
                    }, label = { Text("Tier $measured") })
                }
            }
        }
    }
}

@Composable
private fun InstallState(
    model: ModelManifest,
    installed: Boolean,
    work: WorkInfo?,
    imported: Long,
) {
    val bytes = maxOf(imported, work?.progress?.getLong(DOWNLOAD_BYTES, 0L) ?: 0L)
    val size = model.files.sumOf { it.sizeBytes }
    if (!installed && bytes > 0L) {
        LinearProgressIndicator(
            progress = { (bytes.toDouble() / size).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    val label =
        when {
            installed -> "Installed"
            work?.state == WorkInfo.State.FAILED -> work.outputData.getString(DOWNLOAD_MESSAGE) ?: "Download failed."
            work?.state == WorkInfo.State.RUNNING -> "Downloading and verifying"
            work?.state == WorkInfo.State.ENQUEUED -> "Waiting for Wi-Fi"
            else -> "Ready to install"
        }
    Text("$label · ${size / MEBIBYTE} MiB")
}

@Composable
private fun Options(
    backend: ModelBackend,
    npu: Boolean,
    thinking: Boolean,
    mtp: Boolean,
    enabled: Boolean,
    onBackend: (ModelBackend) -> Unit,
    onThinking: (Boolean) -> Unit,
    onMtp: (Boolean) -> Unit,
) {
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small)) {
            ModelBackend.entries.forEach { option ->
                FilterChip(
                    backend == option,
                    { onBackend(option) },
                    enabled = enabled && (option != ModelBackend.NPU || npu),
                    label = { Text(option.name) },
                )
            }
        }
        SwitchRow("Thinking", thinking, enabled, onThinking)
        SwitchRow("Multi-token prediction", mtp, enabled, onMtp)
    }
}

private suspend fun labAction(action: suspend () -> String): String =
    try {
        action()
    } catch (error: CancellationException) {
        throw error
    } catch (error: EngineFailure) {
        error.message
    } catch (error: java.io.IOException) {
        error.message ?: "Agnoton couldn't read or write that file."
    } catch (_: Exception) {
        "Agnoton couldn’t finish this Model Lab action."
    }

private fun benchmarkJson(
    info: EngineInfo,
    tier: DeviceTier,
    thermal: Int?,
    thinking: Boolean,
    mtp: Boolean,
    first: Long?,
    usage: GenerationEvent.Usage?,
): String =
    buildJsonObject {
        put("schemaVersion", 1)
        put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
        put("os", Build.VERSION.RELEASE)
        put("tier", tier.name)
        put("model", info.modelId)
        put("backend", info.backend.name)
        put("timestamp", Instant.now().toString())
        put(
            "flags",
            buildJsonObject {
                put("thinking", thinking)
                put("mtp", mtp)
            },
        )
        put(
            "metrics",
            buildJsonObject {
                put("loadMs", info.loadMs)
                put("firstTokenMs", first?.let { JsonPrimitive(it) } ?: JsonNull)
                put("prefillTokensPerSecond", usage?.prefillPerSecond?.let { JsonPrimitive(it) } ?: JsonNull)
                put("decodeTokensPerSecond", usage?.decodePerSecond?.let { JsonPrimitive(it) } ?: JsonNull)
                put("pssKiB", info.pssKiB?.let { JsonPrimitive(it) } ?: JsonNull)
                put("thermalStatus", thermal?.let { JsonPrimitive(it) } ?: JsonNull)
            },
        )
    }.toString()

@Suppress("TooGenericExceptionCaught")
private suspend fun saveBenchmark(
    context: Context,
    json: String,
    picker: (String) -> Unit,
): String {
    val name = "agnoton-bench-${System.currentTimeMillis()}.json"
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        picker(name)
        return "Choose where to save the benchmark."
    }
    return withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values =
            ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/agnoton-bench")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        val uri =
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw java.io.IOException("Downloads storage is unavailable.")
        try {
            writeReport(context, uri, json)
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
        "Benchmark saved to Downloads/agnoton-bench."
    }
}

private suspend fun writeReport(
    context: Context,
    uri: Uri,
    json: String,
) = withContext(Dispatchers.IO) {
    val output =
        context.contentResolver.openOutputStream(uri)
            ?: throw java.io.IOException("Couldn't open the report file.")
    output.bufferedWriter().use { it.write(json) }
}

private const val LAB_PROMPT_LIMIT = 2_000
private const val LAB_REPLY_LIMIT = 24_000
private const val MEBIBYTE = 1_048_576L
