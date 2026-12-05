package com.agnoton.app.companion

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.agnoton.app.MainActivity
import com.agnoton.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

internal object StopAll {
    private val signal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val events = signal.asSharedFlow()

    suspend fun run(context: Context) {
        signal.emit(Unit)
        try {
            CompanionQueue.from(context).stopAll()
        } finally {
            CompanionNotifications.clearProgress(context)
        }
    }
}

class CompanionStopReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != STOP_ACTION) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                StopAll.run(context.applicationContext)
            } catch (_: Exception) {
                CompanionNotifications.reportStopFailure(context)
            } finally {
                pending.finish()
            }
        }
    }
}

internal object CompanionNotifications {
    fun allowed(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
            (
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            )

    fun live(
        context: Context,
        approval: Boolean,
        status: String,
    ): Notification =
        base(context, ACTIVE_CHANNEL)
            .setContentTitle("Agnoton companion")
            .setContentText(status)
            .setContentIntent(open(context, approval))
            .setOngoing(true)
            .addAction(stop(context))
            .apply {
                if (approval) {
                    addAction(Notification.Action.Builder(null, "Review approval", open(context, true)).build())
                }
            }.build()

    fun progressing(
        context: Context,
        task: CompanionTask,
    ) {
        if (!allowed(context)) return
        val notice =
            base(context, ACTIVE_CHANNEL)
                .setContentTitle("Agnoton task running")
                .setContentText("Working on your queued request")
                .setContentIntent(open(context))
                .addAction(stop(context))
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .build()
        context.getSystemService(NotificationManager::class.java).notify(task.id, PROGRESS_ID, notice)
    }

    fun completed(
        context: Context,
        task: CompanionTask,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(task.id, PROGRESS_ID)
        if (!allowed(context)) return
        val title =
            when {
                task.state == TaskState.Failed.name -> "Agnoton task needs attention"
                task.kind == TaskKind.Reminder.name -> "Agnoton reminder due"
                task.kind == "Routine" -> "Agnoton routine due"
                else -> "Agnoton task result is ready"
            }
        val notice =
            base(context, RESULT_CHANNEL)
                .setContentTitle(title)
                .setContentText("Open the companion to view details.")
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(open(context))
                .build()
        manager.notify(task.id, RESULT_ID, notice)
    }

    fun clearProgress(
        context: Context,
        id: String? = null,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (id != null) {
            manager.cancel(id, PROGRESS_ID)
        } else {
            manager.activeNotifications.filter { it.id == PROGRESS_ID }.forEach { manager.cancel(it.tag, it.id) }
        }
    }

    fun reportStopFailure(context: Context) {
        if (!allowed(context)) return
        val notice =
            base(context, RESULT_CHANNEL)
                .setContentTitle("Could not clear the task queue")
                .setContentText("Open the companion to check your scheduled tasks.")
                .setContentIntent(open(context))
                .build()
        context.getSystemService(NotificationManager::class.java).notify(STOP_ERROR_ID, notice)
    }

    private fun base(
        context: Context,
        channel: String,
    ): Notification.Builder {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(ACTIVE_CHANNEL, "Active companion", NotificationManager.IMPORTANCE_LOW),
        )
        manager.createNotificationChannel(
            NotificationChannel(RESULT_CHANNEL, "Task results", NotificationManager.IMPORTANCE_DEFAULT),
        )
        return Notification
            .Builder(context, channel)
            .setSmallIcon(R.drawable.companion_status)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
    }

    private fun open(
        context: Context,
        approval: Boolean = false,
    ): PendingIntent {
        val intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(OPEN_COMPANION, !approval)
        return PendingIntent.getActivity(context, if (approval) 1 else 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun stop(context: Context): Notification.Action {
        val intent = Intent(context, CompanionStopReceiver::class.java).setAction(STOP_ACTION)
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(null, "Stop all", pending).build()
    }
}

internal const val OPEN_COMPANION = "open_companion"
internal const val LIVE_NOTIFICATION = 610
private const val PROGRESS_ID = 611
private const val RESULT_ID = 612
private const val STOP_ERROR_ID = 613
private const val STOP_ACTION = "com.agnoton.app.STOP_ALL"
private const val ACTIVE_CHANNEL = "companion_active"
private const val RESULT_CHANNEL = "companion_results"
