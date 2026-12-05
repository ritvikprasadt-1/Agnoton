package com.agnoton.app.companion

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import com.agnoton.app.MainActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class CompanionInstrumentation : Instrumentation() {
    private var stage = ""

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        stage = arguments?.getString("stage").orEmpty()
        start()
    }

    override fun onStart() {
        val output = Bundle()
        val queue = CompanionQueue.from(targetContext)
        val success =
            when (stage) {
                "seed" -> runBlocking { seed(queue, output) }
                "stops" -> verifyStopRoutes(queue, output)
                else -> false
            }
        finish(if (success) Activity.RESULT_OK else Activity.RESULT_CANCELED, output)
    }

    private suspend fun seed(
        queue: CompanionQueue,
        output: Bundle,
    ): Boolean {
        check(queue.add(TaskKind.Reminder, "Due fixture", 0))
        check(queue.add(TaskKind.Reminder, "Persisted stop fixture", DELAY_MINUTES))
        val due =
            withTimeoutOrNull(WORKER_TIMEOUT_MS) {
                var active = locate(queue, "Due fixture")
                while (active?.state != TaskState.Done.name) {
                    delay(POLL_MS)
                    active = locate(queue, "Due fixture")
                }
                active
            }
        output.putBoolean("scheduled_work_completed", due != null)
        return due != null
    }

    private fun verifyStopRoutes(
        queue: CompanionQueue,
        output: Bundle,
    ): Boolean {
        val restored =
            runBlocking {
                val stopped = locate(queue, "Persisted stop fixture")?.state == TaskState.Stopped.name
                val done = locate(queue, "Due fixture")?.state == TaskState.Done.name
                stopped && done
            }
        output.putBoolean("restored_and_panel_stop", restored)
        val notified = runBlocking { notificationStop(queue) }
        output.putBoolean("notification_stop", notified)
        val volume = volumeStop(queue)
        output.putBoolean("volume_stop", volume)
        return restored && notified && volume
    }

    private suspend fun notificationStop(queue: CompanionQueue): Boolean {
        val name = "Notification stop fixture"
        check(queue.add(TaskKind.Reminder, name, DELAY_MINUTES))
        val notification = CompanionNotifications.live(targetContext, approval = true, status = "Fixture")
        val stop = notification.actions.firstOrNull { it.title == "Stop all" } ?: return false
        if (notification.actions.none { it.title == "Review approval" }) return false
        stop.actionIntent.send()
        return awaitStopped(queue, name)
    }

    private fun volumeStop(queue: CompanionQueue): Boolean {
        val name = "Volume stop fixture"
        val activity =
            startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        runBlocking { check(queue.add(TaskKind.Reminder, name, DELAY_MINUTES)) }
        runOnMainSync {
            val up = KeyEvent.KEYCODE_VOLUME_UP
            val down = KeyEvent.KEYCODE_VOLUME_DOWN
            activity.onKeyDown(up, KeyEvent(KeyEvent.ACTION_DOWN, up))
            activity.onKeyDown(down, KeyEvent(KeyEvent.ACTION_DOWN, down))
            activity.onKeyUp(down, KeyEvent(KeyEvent.ACTION_UP, down))
            activity.onKeyUp(up, KeyEvent(KeyEvent.ACTION_UP, up))
        }
        val stopped = runBlocking { awaitStopped(queue, name) }
        runOnMainSync { activity.finish() }
        return stopped
    }

    private suspend fun awaitStopped(
        queue: CompanionQueue,
        name: String,
    ): Boolean =
        withTimeoutOrNull(STOP_TIMEOUT_MS) {
            while (locate(queue, name)?.state != TaskState.Stopped.name) delay(POLL_MS)
            true
        } ?: false

    private suspend fun locate(
        queue: CompanionQueue,
        name: String,
    ): CompanionTask? =
        queue.dao
            .observe()
            .first()
            .firstOrNull { decodeTask(it.payload).request == name }
}

private const val DELAY_MINUTES = 60
private const val POLL_MS = 200L
private const val STOP_TIMEOUT_MS = 5_000L
private const val WORKER_TIMEOUT_MS = 35_000L
