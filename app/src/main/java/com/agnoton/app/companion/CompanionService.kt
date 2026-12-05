package com.agnoton.app.companion

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal enum class CompanionStatus(
    val label: String,
) {
    Idle("Ready"),
    Thinking("Working on your request"),
    Acting("Running visible device actions"),
    Approval("Waiting for your approval"),
}

internal object CompanionLive {
    val state = MutableStateFlow(CompanionStatus.Idle)

    fun publish(
        context: Context,
        status: CompanionStatus,
    ) {
        val previous = state.value
        state.value = status
        if (previous != CompanionStatus.Idle || status == CompanionStatus.Idle) return
        if (!CompanionNotifications.allowed(context)) return
        try {
            ContextCompat.startForegroundService(context, Intent(context, CompanionService::class.java))
        } catch (_: IllegalStateException) {
            // Android can restrict a background start after the user leaves the activity.
        } catch (_: SecurityException) {
            // Inline controls remain available when Android denies the notification.
        }
    }
}

class CompanionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!notify(CompanionLive.state.value)) return
        scope.launch {
            CompanionLive.state.collect { status ->
                if (status == CompanionStatus.Idle) {
                    stopSelf()
                } else {
                    notify(status)
                }
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int = START_NOT_STICKY

    override fun onTimeout(
        startId: Int,
        fgsType: Int,
    ) {
        scope.launch {
            try {
                StopAll.run(applicationContext)
            } finally {
                stopSelf(startId)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    // Lint misses the service entry in the Power variant. CI checks the type in both packaged manifests.
    @SuppressLint("ForegroundServiceType")
    private fun notify(status: CompanionStatus): Boolean =
        try {
            val notification = CompanionNotifications.live(this, status == CompanionStatus.Approval, status.label)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(LIVE_NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(LIVE_NOTIFICATION, notification)
            }
            true
        } catch (_: SecurityException) {
            stopSelf()
            false
        } catch (_: IllegalStateException) {
            stopSelf()
            false
        }
}
