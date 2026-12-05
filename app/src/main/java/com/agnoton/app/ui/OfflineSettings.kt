package com.agnoton.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.agnoton.app.data.DictationLanguage
import com.agnoton.app.offline.OfflineModel
import com.agnoton.app.voice.requestOfflineSpeechPack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun OfflineSettings(language: DictationLanguage) {
    val context = LocalContext.current
    val app = context.applicationContext
    val model = remember(app) { OfflineModel(app) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Checking this phone…") }
    var notice by remember { mutableStateOf("") }
    LaunchedEffect(model) {
        while (true) {
            status =
                try {
                    model.installIfReady()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    "Model download could not be verified."
                }
            if (status.startsWith("Model verification failed")) notice = status
            delay(MODEL_REFRESH_MS)
        }
    }
    Text("SmolLM2 · 356 MiB", style = MaterialTheme.typography.titleMedium)
    Text(status)
    if (model.supported()) {
        OutlinedButton(enabled = status == "Not installed" || status.startsWith("Download failed"), onClick = {
            scope.launch {
                notice =
                    withContext(Dispatchers.IO) {
                        runCatching(model::request).getOrDefault("Download unavailable.")
                    }
            }
        }) { Text("Download over Wi-Fi") }
        OutlinedButton(onClick = {
            scope.launch { notice = if (model.remove()) "Local model removed." else "No installed model to remove." }
        }) { Text("Remove model or cancel download") }
    }
    OutlinedButton(onClick = {
        scope.launch { notice = requestOfflineSpeechPack(context, language) }
    }) { Text("Download ${language.label} speech pack") }
    OutlinedButton(onClick = {
        try {
            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
        } catch (_: ActivityNotFoundException) {
            notice = "Find downloadable voices in your Android text-to-speech settings."
        }
    }) { Text("Install an offline voice") }
    if (notice.isNotBlank()) Text(notice)
}

private const val MODEL_REFRESH_MS = 1_800L
