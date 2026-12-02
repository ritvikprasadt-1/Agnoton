package com.agnoton.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PhaseZeroColors =
    darkColorScheme(
        primary = Color(0xFF9CFAB3),
        background = Color.Black,
        surface = Color.Black,
        onBackground = Color(0xFFF0F4F1),
        onSurface = Color(0xFFF0F4F1),
    )

object AgnotonSpacing {
    val small = 8.dp
    val medium = 24.dp
}

@Composable
fun AgnotonTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PhaseZeroColors, content = content)
}
