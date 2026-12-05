package com.agnoton.app.device

import android.app.Activity
import android.app.Presentation
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.View
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Suppress("MagicNumber")
internal suspend fun verifyPrivateDisplay(activity: Activity): String =
    withContext(Dispatchers.Main.immediate) {
        val deviceDisplay =
            activity.window.decorView.display
                ?.displayId
        val start = SystemClock.elapsedRealtime()
        val manager = activity.getSystemService(DisplayManager::class.java)
        val received = CompletableDeferred<Boolean>()
        ImageReader.newInstance(PROBE_SIZE, PROBE_SIZE, PixelFormat.RGBA_8888, 2).use { reader ->
            val display =
                manager.createVirtualDisplay(
                    "Agnoton owned-content check",
                    PROBE_SIZE,
                    PROBE_SIZE,
                    160,
                    reader.surface,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
                ) ?: return@withContext "Android could not create an isolated display."
            try {
                val displayId = display.display.displayId
                if (displayId == Display.DEFAULT_DISPLAY || displayId == deviceDisplay) {
                    return@withContext "Android did not provide a separate display."
                }
                val presentation =
                    object : Presentation(activity, display.display) {
                        override fun onCreate(savedInstanceState: Bundle?) {
                            super.onCreate(savedInstanceState)
                            setContentView(View(context).apply { setBackgroundColor(Color.rgb(31, 195, 111)) })
                        }
                    }
                try {
                    reader.setOnImageAvailableListener({ frames ->
                        frames.acquireLatestImage()?.use { image ->
                            val plane = image.planes.first()
                            val pixel = (image.height / 2) * plane.rowStride + (image.width / 2) * plane.pixelStride
                            val buffer = plane.buffer
                            if (buffer.limit() >= pixel + 3 && (buffer[pixel + 1].toInt() and 255) > 140) {
                                received.complete(true)
                            }
                        }
                    }, Handler(Looper.getMainLooper()))
                    presentation.show()
                    val passed = withTimeoutOrNull(4_000L) { received.await() } == true
                    val unchanged =
                        activity.window.decorView.display
                            ?.displayId == deviceDisplay
                    if (passed && unchanged) {
                        "Agnoton rendered its own content on display ${display.display.displayId} in " +
                            "${SystemClock.elapsedRealtime() - start} ms. Your foreground display stayed in place."
                    } else {
                        "The isolated display did not return a verified frame."
                    }
                } finally {
                    presentation.dismiss()
                }
            } finally {
                display.release()
            }
        }
    }

private const val PROBE_SIZE = 192
