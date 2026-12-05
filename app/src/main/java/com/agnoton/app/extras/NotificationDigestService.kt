package com.agnoton.app.extras

import android.app.Notification
import android.service.notification.NotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class NotificationDigestService : NotificationListenerService() {
    override fun onListenerConnected() {
        bound = this
        ready.value = true
    }

    override fun onListenerDisconnected() {
        if (bound === this) {
            bound = null
            ready.value = false
        }
    }

    internal companion object {
        private var bound: NotificationDigestService? = null
        private val ready = MutableStateFlow(false)
        val connected = ready.asStateFlow()

        fun counts(ownPackage: String): List<Pair<String, Int>> =
            bound
                ?.activeNotifications
                .orEmpty()
                .asSequence()
                .filter { notification ->
                    notification.packageName != ownPackage &&
                        !notification.isOngoing &&
                        notification.notification.visibility != Notification.VISIBILITY_SECRET
                }.groupingBy { it.packageName }
                .eachCount()
                .toList()
                .sortedByDescending { it.second }
                .take(MAX_APPS)
    }
}

private const val MAX_APPS = 12
