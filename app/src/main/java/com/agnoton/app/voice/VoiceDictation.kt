package com.agnoton.app.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.agnoton.app.data.DictationLanguage
import com.agnoton.app.extras.ConnectionKind
import com.agnoton.app.extras.PrivacyHistory

internal enum class VoicePhase { Idle, Listening, Finishing }

internal class VoiceDictation(
    private val context: Context,
    private val onText: (String) -> Unit,
) {
    var phase by mutableStateOf(VoicePhase.Idle)
        private set
    var status by mutableStateOf("")
        private set
    private var recognizer: SpeechRecognizer? = null

    fun start(
        language: DictationLanguage,
        system: Boolean,
    ) {
        if (phase != VoicePhase.Idle) return
        try {
            val engine = createEngine(system) ?: return
            recognizer = engine
            engine.setRecognitionListener(Listener(engine, language))
            phase = VoicePhase.Listening
            status = "Listening…"
            if (system) PrivacyHistory.add(context, ConnectionKind.SystemSpeech)
            engine.startListening(intent(language, system))
        } catch (_: RuntimeException) {
            cancel("The speech service couldn't start. Try again or check Voice settings.")
        }
    }

    fun stop() {
        if (phase != VoicePhase.Listening) return
        finishing()
        try {
            recognizer?.stopListening()
        } catch (_: RuntimeException) {
            cancel("Dictation stopped. Tap the microphone to try again.")
        }
    }

    fun cancel(message: String = "") {
        val current = recognizer
        recognizer = null
        phase = VoicePhase.Idle
        status = message
        current?.destroy()
    }

    private fun finishing() {
        phase = VoicePhase.Finishing
        status = "Finishing dictation…"
    }

    private fun createEngine(system: Boolean): SpeechRecognizer? =
        when {
            system && SpeechRecognizer.isRecognitionAvailable(context) ->
                SpeechRecognizer.createSpeechRecognizer(context)
            !system && onDeviceDictationAvailable(context) -> createOnDevice()
            system -> unavailable("Android could not find a system speech service.")
            else -> unavailable("On-device dictation is unavailable. See Settings → Voice.")
        }

    private fun createOnDevice(): SpeechRecognizer? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            null
        }

    private fun unavailable(message: String): SpeechRecognizer? {
        status = message
        return null
    }

    private inner class Listener(
        private val session: SpeechRecognizer,
        private val language: DictationLanguage,
    ) : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onPartialResults(partialResults: Bundle?) = Unit

        override fun onEvent(
            eventType: Int,
            params: Bundle?,
        ) = Unit

        override fun onEndOfSpeech() {
            if (recognizer === session) finishing()
        }

        override fun onResults(results: Bundle?) {
            if (recognizer !== session) return
            val text =
                results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
            if (text.isBlank()) {
                cancel("No speech recognized. Tap to try again.")
            } else {
                cancel()
                onText(text)
            }
        }

        override fun onError(error: Int) {
            if (recognizer !== session) return
            cancel(errorText(error, language))
        }
    }
}

internal fun onDeviceDictationAvailable(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

private fun intent(
    language: DictationLanguage,
    system: Boolean,
) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !system)
    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

private fun errorText(
    error: Int,
    language: DictationLanguage,
): String =
    when (error) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Allow microphone access to dictate."
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "No speech recognized. Tap to try again."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            "${language.label} dictation is unavailable. Check the language packs on this phone."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "The speech service lost its connection."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The speech service is busy. Try again in a moment."
        else -> "The speech service stopped. Tap the microphone to retry."
    }
