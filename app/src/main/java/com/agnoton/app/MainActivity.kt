package com.agnoton.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.agnoton.app.companion.OPEN_COMPANION
import com.agnoton.app.companion.VolumeStopChord
import com.agnoton.app.ui.AgnotonApp

class MainActivity : ComponentActivity() {
    private val model by viewModels<FoundationViewModel>()
    private var styledDark: Boolean? = null
    private var companionEntry by mutableIntStateOf(0)
    private val volumeStop = VolumeStopChord()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        styleSystemBars(dark = true)
        if (savedInstanceState == null) readEntry(intent)
        setContent { AgnotonApp(model, companionEntry, onTheme = ::styleSystemBars) }
        model.bindReaderHost(findViewById(android.R.id.content))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readEntry(intent)
    }

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (volumeStop.update(keyCode, pressed = true)) {
            model.stopAll()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        volumeStop.update(keyCode, pressed = false)
        return super.onKeyUp(keyCode, event)
    }

    override fun onPause() {
        volumeStop.reset()
        super.onPause()
    }

    private fun readEntry(intent: Intent) {
        if (intent.action == Intent.ACTION_ASSIST || intent.getBooleanExtra(OPEN_COMPANION, false)) companionEntry++
    }

    private fun styleSystemBars(dark: Boolean) {
        if (styledDark == dark) return
        styledDark = dark
        val style =
            if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}
