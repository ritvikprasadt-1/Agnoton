package com.agnoton.app.device

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import com.agnoton.app.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeoutOrNull

class VisibleControlService : AccessibilityService() {
    private var active: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        bound = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        active?.cancel()
    }

    override fun onDestroy() {
        if (bound === this) bound = null
        active?.cancel()
        super.onDestroy()
    }

    internal suspend fun run(request: DeviceRequest): DeviceResult {
        if (!allowsVisibleSteps(request.target, packageName) || request.mode != DeviceMode.Visible) {
            return failed("Agnoton cannot interact with this app in the selected mode.")
        }
        if (active?.isActive == true) return failed("Another device action is running.")
        val windowManager = getSystemService(WindowManager::class.java)
        val stop = Button(this).apply { setText(R.string.stop_device_control) }
        if (!showStop(windowManager, stop)) return failed("Agnoton could not show the on-screen Stop control.")
        active = currentCoroutineContext().job
        stop.setOnClickListener { active?.cancel() }
        return try {
            withTimeoutOrNull(SESSION_TIMEOUT_MS) { DeviceLoop(AccessibilityPort(this@VisibleControlService)).run(request) }
                ?: failed("The device action timed out. Check the app before retrying.")
        } finally {
            active = null
            if (stop.isAttachedToWindow) windowManager.removeViewImmediate(stop)
        }
    }

    private fun showStop(
        windowManager: WindowManager,
        stop: Button,
    ): Boolean {
        val params =
            WindowManager
                .LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.END
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
                    }
                }
        return try {
            windowManager.addView(stop, params)
            true
        } catch (_: WindowManager.BadTokenException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    internal companion object {
        var bound: VisibleControlService? = null
            private set
    }
}

private const val SESSION_TIMEOUT_MS = 24_000L
