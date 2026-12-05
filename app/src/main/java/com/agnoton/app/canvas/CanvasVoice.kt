package com.agnoton.app.canvas

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

internal class CanvasVoice(
    private val context: Context,
    private val range: (Int, Int) -> Unit,
    private val status: (String) -> Unit,
    private val language: String = Locale.ENGLISH.language,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var pending: Utterance? = null
    private var ready = false
    private var released = false
    private var activeId = ""
    private var sequence = 0

    fun speak(
        text: String,
        speed: Float,
    ) {
        if (text.isBlank() || released) return
        pending = Utterance(text.take(NARRATION_CHARS), speed.coerceIn(SLOW_RATE, 1f))
        if (engine == null) {
            engine = TextToSpeech(context.applicationContext) { result -> handler.post { initialized(result) } }
        } else if (ready) {
            sayPending()
        }
    }

    fun pause() {
        pending = null
        activeId = ""
        engine?.stop()
    }

    fun close() {
        released = true
        pause()
        engine?.shutdown()
        engine = null
    }

    private fun initialized(result: Int) {
        if (released) return
        val voice =
            engine?.voices?.firstOrNull {
                !it.isNetworkConnectionRequired && it.locale.language == language
            }
        if (result != TextToSpeech.SUCCESS || voice == null || engine?.setVoice(voice) != TextToSpeech.SUCCESS) {
            engine?.shutdown()
            engine = null
            pending = null
            status("Install an offline system voice for this language.")
            return
        }
        engine?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) = Unit

                @Deprecated("Android also supplies an error-code callback")
                override fun onError(utteranceId: String?) {
                    handler.post { if (utteranceId == activeId) status("The system voice could not speak this scene.") }
                }

                override fun onRangeStart(
                    utteranceId: String?,
                    start: Int,
                    end: Int,
                    frame: Int,
                ) {
                    handler.post { if (!released && utteranceId == activeId) range(start, end) }
                }
            },
        )
        ready = true
        sayPending()
    }

    private fun sayPending() {
        val speech = pending ?: return
        pending = null
        activeId = "scene-" + ++sequence
        engine?.setSpeechRate(speech.rate)
        engine?.speak(speech.text, TextToSpeech.QUEUE_FLUSH, Bundle(), activeId)
    }
}

private data class Utterance(
    val text: String,
    val rate: Float,
)

private const val NARRATION_CHARS = 350
private const val SLOW_RATE = .75f
