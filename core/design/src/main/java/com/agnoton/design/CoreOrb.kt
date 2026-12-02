package com.agnoton.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

@Suppress("MagicNumber")
@Composable
fun CoreOrb(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    reduceMotion: Boolean = false,
) {
    val ink = MaterialTheme.colorScheme.primary
    val angle = orbitAngle(active, reduceMotion)
    Canvas(modifier) {
        val degrees = angle.value
        val unit = size.minDimension / 2
        val radius = unit * 0.52f
        val ring = unit * 0.72f
        val rim = unit * 0.89f
        val pulse = 0.88f + 0.12f * cos(degrees * Math.PI / 180).toFloat()
        drawCircle(
            Brush.radialGradient(
                listOf(ink.copy(alpha = 0.25f * pulse), ink.copy(alpha = 0.08f), Color.Transparent),
                center,
                unit,
            ),
            radius = unit,
        )
        drawCircle(ink.copy(alpha = 0.14f), rim, style = Stroke(unit * 0.007f))
        drawCircle(ink.copy(alpha = 0.28f), ring, style = Stroke(unit * 0.007f))
        drawArc(
            color = ink.copy(alpha = 0.74f),
            startAngle = degrees + 105f,
            sweepAngle = 53f,
            useCenter = false,
            topLeft = center - Offset(ring, ring),
            size = Size(ring * 2, ring * 2),
            style = Stroke(unit * 0.014f),
        )
        drawArc(
            color = ink.copy(alpha = 0.34f),
            startAngle = degrees + 253f,
            sweepAngle = 28f,
            useCenter = false,
            topLeft = center - Offset(rim, rim),
            size = Size(rim * 2, rim * 2),
            style = Stroke(unit * 0.011f),
        )
        drawCircle(
            Brush.radialGradient(
                colors = listOf(Color.White, ink.copy(alpha = 0.97f), ink.copy(alpha = 0.59f), ink.copy(alpha = 0.16f)),
                center = center - Offset(radius * 0.27f, radius * 0.42f),
                radius = radius * 1.42f,
            ),
            radius = radius,
        )
        drawCircle(ink.copy(alpha = 0.8f), radius, style = Stroke(unit * 0.009f))
        val radians = (degrees + 157f) * Math.PI / 180
        val point = center + Offset(cos(radians).toFloat() * ring, sin(radians).toFloat() * ring)
        drawCircle(Brush.radialGradient(listOf(ink, Color.Transparent), point, unit * 0.12f), unit * 0.12f, point)
        drawCircle(ink, unit * 0.027f, point)
    }
}

@Suppress("MagicNumber")
@Composable
private fun orbitAngle(
    active: Boolean,
    reduceMotion: Boolean,
): State<Float> =
    if (reduceMotion) {
        rememberUpdatedState(38f)
    } else {
        rememberInfiniteTransition(label = "Orb").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(if (active) 2900 else 10500, easing = LinearEasing)),
            label = "Orb orbit",
        )
    }
