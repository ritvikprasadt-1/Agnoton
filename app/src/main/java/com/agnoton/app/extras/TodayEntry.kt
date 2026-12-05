package com.agnoton.app.extras

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import com.agnoton.app.MainActivity
import com.agnoton.app.R

internal const val OPEN_TODAY = "com.agnoton.app.OPEN_TODAY"

private fun todayIntent(context: Context) =
    Intent(context, MainActivity::class.java)
        .setAction(OPEN_TODAY)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)

private fun todayPending(context: Context) =
    PendingIntent.getActivity(context, TODAY_REQUEST, todayIntent(context), PendingIntent.FLAG_IMMUTABLE)

class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) {
        val widget = RemoteViews(context.packageName, R.layout.today_widget)
        widget.setOnClickPendingIntent(R.id.today_widget_button, todayPending(context))
        manager.updateAppWidget(ids, widget)
    }
}

class TodayTile : TileService() {
    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        unlockAndRun {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(todayPending(this))
            } else {
                startActivityAndCollapse(todayIntent(this))
            }
        }
    }
}

internal fun ensureTodayShortcut(context: Context) {
    val manager = context.getSystemService(ShortcutManager::class.java)
    if (manager.dynamicShortcuts.any { it.id == "today" } || manager.isRateLimitingActive) return
    val shortcut =
        ShortcutInfo
            .Builder(context, "today")
            .setShortLabel("Today")
            .setIcon(Icon.createWithResource(context, R.drawable.companion_status))
            .setIntent(todayIntent(context))
            .build()
    manager.addDynamicShortcuts(listOf(shortcut))
}

private const val TODAY_REQUEST = 712
