package com.agnoton.app.companion

import android.app.KeyguardManager
import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent

internal fun companionMayShow(context: Context): Boolean {
    val lock = context.getSystemService(KeyguardManager::class.java)
    val audio = context.getSystemService(AudioManager::class.java)
    return !lock.isDeviceLocked && audio.mode !in callModes
}

internal class VolumeStopChord {
    private val down = mutableSetOf<Int>()
    private var triggered = false

    fun update(
        code: Int,
        pressed: Boolean,
    ): Boolean {
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (pressed) {
            down.add(code)
        } else {
            down.remove(code)
            triggered = false
        }
        val shouldStop = down.size == BOTH_VOLUME_KEYS && !triggered
        if (shouldStop) triggered = true
        return shouldStop
    }

    fun reset() {
        down.clear()
        triggered = false
    }
}

private val callModes = setOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION)
private const val BOTH_VOLUME_KEYS = 2
