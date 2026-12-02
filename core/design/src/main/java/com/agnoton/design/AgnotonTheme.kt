package com.agnoton.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private const val ACCENT_ARGB = 0xFF9CFAB3
private const val ON_DARK_ARGB = 0xFFF0F4F1

private val PhaseZeroColors =
    darkColorScheme(
        primary = Color(ACCENT_ARGB),
        background = Color.Black,
        surface = Color.Black,
        onBackground = Color(ON_DARK_ARGB),
        onSurface = Color(ON_DARK_ARGB),
    )

object AgnotonSpacing {
    val small = 8.dp
    val medium = 24.dp
}

@Composable
fun AgnotonTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PhaseZeroColors, content = content)
}
