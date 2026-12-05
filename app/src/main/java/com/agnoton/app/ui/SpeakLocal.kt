package com.agnoton.app.ui

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.agnoton.app.canvas.CanvasVoice
import com.agnoton.app.companion.StopAll

@Composable
internal fun SpeakLocal(
    text: String,
    language: String,
) {
    val context = LocalContext.current
    var notice by remember(text) { mutableStateOf("") }
    val speech = remember(context, language) { CanvasVoice(context, { _, _ -> }, { notice = it }, language) }
    DisposableEffect(speech) { onDispose(speech::close) }
    LaunchedEffect(speech) { StopAll.events.collect { speech.pause() } }
    TextButton(onClick = { speech.speak(text.replace("**", ""), 1f) }) { Text("Read aloud") }
    if (notice.isNotBlank()) Text(notice)
}
