package com.agnoton.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Suppress("MagicNumber")
object AgnotonSpacing {
    val tiny = 4.dp
    val small = 8.dp
    val gap = 12.dp
    val inset = 16.dp
    val medium = 24.dp
    val large = 32.dp
    val extraLarge = 48.dp
}

@Suppress("MagicNumber")
object AgnotonSize {
    val tap = 48.dp
    val orb = 184.dp
    val narrowOrb = 144.dp
    val narrowScreen = 320.dp
    val introOrb = 216.dp
    val orbCompact = 54.dp
    val readingWidth = 600.dp
    val bubbleWidth = 480.dp
}

@Suppress("MagicNumber")
private val shapes =
    Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(28.dp),
        extraLarge = RoundedCornerShape(34.dp),
    )

@Suppress("MagicNumber")
private val night =
    darkColorScheme(
        primary = Color(0xFFA1F7BE),
        onPrimary = Color(0xFF062213),
        primaryContainer = Color(0xFF143927),
        onPrimaryContainer = Color(0xFFCDFBD9),
        secondary = Color(0xFFB5D2BF),
        onSecondary = Color(0xFF183126),
        secondaryContainer = Color(0xFF203D2D),
        onSecondaryContainer = Color(0xFFCEF0DA),
        background = Color(0xFF111423),
        surface = Color(0xFF141829),
        surfaceVariant = Color(0xFF222641),
        surfaceContainer = Color(0xFF1C2036),
        surfaceContainerHigh = Color(0xFF272B49),
        onSurface = Color(0xFFF3F2FA),
        onBackground = Color(0xFFF3F2FA),
        onSurfaceVariant = Color(0xFFC4C7DD),
        outline = Color(0xFF817FA2),
        outlineVariant = Color(0xFF3B4162),
        error = Color(0xFFFFB4A9),
    )

@Suppress("MagicNumber")
private val day =
    lightColorScheme(
        primary = Color(0xFF14663D),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFCEF1D8),
        onPrimaryContainer = Color(0xFF11291B),
        secondary = Color(0xFF3D6250),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD9ECDF),
        onSecondaryContainer = Color(0xFF163529),
        background = Color(0xFFFBF8F2),
        surface = Color(0xFFFFFDF7),
        surfaceVariant = Color(0xFFF0EDF7),
        surfaceContainer = Color(0xFFF2EDF8),
        surfaceContainerHigh = Color(0xFFECE7F5),
        onBackground = Color(0xFF26213B),
        onSurface = Color(0xFF26213B),
        onSurfaceVariant = Color(0xFF53556C),
        outline = Color(0xFF607568),
        outlineVariant = Color(0xFFDDD7EA),
    )

@Suppress("MagicNumber")
private val typography =
    Typography(
        displayMedium =
            TextStyle(
                fontSize = 41.sp,
                lineHeight = 45.sp,
                letterSpacing = (-1.6).sp,
                fontWeight = FontWeight.Medium,
            ),
        headlineMedium =
            TextStyle(
                fontSize = 30.sp,
                lineHeight = 36.sp,
                letterSpacing = (-0.75).sp,
                fontWeight = FontWeight.SemiBold,
            ),
        titleLarge = TextStyle(fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    )

@Composable
fun AgnotonTheme(
    dark: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (dark) night else day,
        typography = typography,
        shapes = shapes,
        content = content,
    )
}
