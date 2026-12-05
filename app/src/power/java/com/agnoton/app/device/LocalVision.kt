package com.agnoton.app.device

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.get
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

internal data class WindowPoint(
    val x: Int,
    val y: Int,
)

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal suspend fun observePixels(
    service: VisibleControlService,
    window: Int,
    point: WindowPoint,
): IntArray? =
    suspendCancellableCoroutine { result ->
        val callback =
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    val buffer = screenshot.hardwareBuffer
                    val fingerprint =
                        try {
                            if (result.isActive) {
                                val hardware = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                                try {
                                    hardware?.copy(Bitmap.Config.ARGB_8888, false)?.let { bitmap ->
                                        try {
                                            bitmap.fingerprint(point)
                                        } finally {
                                            bitmap.recycle()
                                        }
                                    }
                                } finally {
                                    hardware?.recycle()
                                }
                            } else {
                                null
                            }
                        } finally {
                            buffer.close()
                        }
                    if (result.isActive) result.resume(fingerprint)
                }

                override fun onFailure(errorCode: Int) {
                    if (result.isActive) result.resume(null)
                }
            }
        service.takeScreenshotOfWindow(window, service.mainExecutor, callback)
    }

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal suspend fun waitForPixelChange(
    service: VisibleControlService,
    window: Int,
    point: WindowPoint,
    before: IntArray,
    stillActive: () -> Boolean,
): Boolean {
    var previous: IntArray? = null
    repeat(VISION_ATTEMPTS) {
        delay(VISION_DELAY)
        if (!stillActive()) return false
        val next = observePixels(service, window, point) ?: return false
        if (next.isChangedFrom(before)) {
            if (previous?.let { !next.isChangedFrom(it) } == true) return true
            previous = next
        } else {
            previous = null
        }
    }
    return false
}

private fun Bitmap.fingerprint(point: WindowPoint): IntArray {
    val centerX = width * point.x / PERCENT
    val centerY = height * point.y / PERCENT
    val stepX = (width / SAMPLE_SCALE).coerceAtLeast(1)
    val stepY = (height / SAMPLE_SCALE).coerceAtLeast(1)
    return IntArray(SAMPLE_SIDE * SAMPLE_SIDE) { index ->
        val x = (centerX + (index % SAMPLE_SIDE - SAMPLE_SIDE / 2) * stepX).coerceIn(0, width - 1)
        val y = (centerY + (index / SAMPLE_SIDE - SAMPLE_SIDE / 2) * stepY).coerceIn(0, height - 1)
        this[x, y]
    }
}

private fun IntArray.isChangedFrom(previous: IntArray): Boolean =
    indices.count { index ->
        val old = previous[index]
        val new = this[index]
        val difference =
            abs(Color.red(old) - Color.red(new)) + abs(Color.green(old) - Color.green(new)) +
                abs(Color.blue(old) - Color.blue(new))
        difference >= COLOR_CHANGE
    } >= CHANGED_PIXELS

private const val VISION_ATTEMPTS = 4
private const val VISION_DELAY = 440L
private const val SAMPLE_SCALE = 90
private const val SAMPLE_SIDE = 9
private const val COLOR_CHANGE = 65
private const val CHANGED_PIXELS = 9
