package com.agnoton.app.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.agnoton.app.companion.StopAll
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.Preferences
import com.agnoton.design.MicGlyph
import kotlinx.coroutines.delay

@Composable
internal fun DictationButton(
    prefs: Preferences,
    enabled: Boolean,
    onStatus: (String) -> Unit,
    onStart: () -> Unit = {},
    onText: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val result by rememberUpdatedState(onText)
    val system = prefs.systemDictation && prefs.mode != BrainMode.Private
    val voice = remember(context) { VoiceDictation(context) { result(it) } }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && enabled) {
                onStart()
                voice.start(prefs.dictationLanguage, system)
            } else if (!granted) {
                voice.cancel("Microphone permission is off. Allow it in Android settings to dictate.")
            }
        }
    DisposableEffect(lifecycle, voice) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) voice.cancel() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            voice.cancel()
        }
    }
    LaunchedEffect(voice.phase, enabled) {
        if (voice.phase == VoicePhase.Idle) return@LaunchedEffect
        if (!enabled) {
            voice.cancel()
        } else {
            delay(if (voice.phase == VoicePhase.Finishing) FINISH_TIMEOUT_MS else LISTEN_TIMEOUT_MS)
            voice.cancel("Dictation timed out. Tap to retry.")
        }
    }
    LaunchedEffect(voice) { StopAll.events.collect { voice.cancel() } }
    LaunchedEffect(voice.status) { onStatus(voice.status) }
    val listening = voice.phase != VoicePhase.Idle
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick = {
            if (voice.phase == VoicePhase.Listening) {
                voice.stop()
            } else if (canRecord(context)) {
                onStart()
                voice.start(prefs.dictationLanguage, system)
            } else {
                request.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        enabled = enabled && voice.phase != VoicePhase.Finishing,
    ) {
        Icon(
            MicGlyph,
            if (listening) "Stop dictation" else "Dictate",
            tint = if (listening) colors.primary else colors.onSurfaceVariant,
        )
    }
}

private fun canRecord(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private const val FINISH_TIMEOUT_MS = 6_000L
private const val LISTEN_TIMEOUT_MS = 20_000L
