package com.agnoton.app.extras

import android.content.Context
import androidx.core.content.edit

internal enum class ConnectionKind { Gateway, PublicResearch, Connector, ModelDownload, SystemSpeech }

internal object PrivacyHistory {
    private val lock = Any()

    private fun events(context: Context) = context.getSharedPreferences("connection-counts", Context.MODE_PRIVATE)

    fun add(
        context: Context,
        kind: ConnectionKind,
    ) {
        synchronized(lock) {
            val prefs = events(context)
            prefs.edit { putLong(kind.name, prefs.getLong(kind.name, 0) + 1) }
        }
    }

    fun count(
        context: Context,
        kind: ConnectionKind,
    ): Long = events(context).getLong(kind.name, 0)
}
