package com.agnoton.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.agnoton.app.ui.AgnotonApp

class MainActivity : ComponentActivity() {
    private val model by viewModels<FoundationViewModel>()
    private var styledDark: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        styleSystemBars(dark = true)
        setContent { AgnotonApp(model, onTheme = ::styleSystemBars) }
        model.bindReaderHost(findViewById(android.R.id.content))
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
