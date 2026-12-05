package com.agnoton.app.device

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.agnoton.app.BuildConfig

internal class DeviceLauncher(
    private val context: Context,
) {
    fun targets(): List<DeviceTarget> {
        val manager = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed =
            manager
                .queryIntentActivities(launcher, 0)
                .mapNotNull { resolve ->
                    val info = resolve.activityInfo
                    if (!allowedPackage(info.packageName, context.packageName)) return@mapNotNull null
                    DeviceTarget(
                        info.packageName,
                        info.name,
                        resolve
                            .loadLabel(manager)
                            .toString()
                            .trim()
                            .take(TARGET_TITLE_CHARS),
                    )
                }.distinctBy { it.packageName to it.activity }
                .sortedBy { it.title.lowercase() }
        return (listOfNotNull(debugTarget()) + installed).take(MAX_TARGETS)
    }

    fun open(
        activity: Activity,
        target: DeviceTarget,
    ): DeviceResult {
        val choice =
            targets().firstOrNull { it.packageName == target.packageName && it.activity == target.activity }
                ?: return failed("That app is unavailable or blocked for device actions.")
        return start(
            activity,
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(choice.packageName, choice.activity))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun openSettings(
        activity: Activity,
        action: String,
    ): DeviceResult = start(activity, Intent(action))

    private fun start(
        activity: Activity,
        intent: Intent,
    ): DeviceResult =
        try {
            activity.startActivity(intent)
            DeviceResult.HandedOff
        } catch (_: ActivityNotFoundException) {
            failed("Android could not find a screen for that action.")
        } catch (_: SecurityException) {
            failed("Android did not allow that screen to open.")
        }

    private fun debugTarget(): DeviceTarget? =
        if (BuildConfig.DEBUG) {
            val name = DEBUG_FIXTURE_ACTIVITY
            val component = ComponentName(context.packageName, name)
            val intent = Intent().setComponent(component)
            intent.resolveActivity(context.packageManager)?.let {
                DeviceTarget(context.packageName, name, "Device test screen")
            }
        } else {
            null
        }
}

internal val settingsShortcuts =
    listOf(
        "Wi-Fi settings" to Settings.ACTION_WIFI_SETTINGS,
        "Bluetooth settings" to Settings.ACTION_BLUETOOTH_SETTINGS,
        "Display settings" to Settings.ACTION_DISPLAY_SETTINGS,
        "Sound settings" to Settings.ACTION_SOUND_SETTINGS,
        "Battery settings" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
    )

internal fun allowedPackage(
    packageName: String,
    ownPackage: String,
): Boolean =
    packageName.validPackage() &&
        packageName != ownPackage &&
        BLOCKED_PACKAGES.none(packageName.lowercase()::contains)

internal fun allowsVisibleSteps(
    target: DeviceTarget,
    ownPackage: String,
): Boolean =
    (BuildConfig.DEBUG && target.packageName == ownPackage && target.activity == DEBUG_FIXTURE_ACTIVITY) ||
        (
            allowedPackage(target.packageName, ownPackage) &&
                AUTOMATION_BLOCKS.none(target.packageName.lowercase()::contains)
        )

internal const val DEBUG_FIXTURE_ACTIVITY = "com.agnoton.app.device.DeviceFixtureActivity"
private const val TARGET_TITLE_CHARS = 64
private const val MAX_TARGETS = 150
private val BLOCKED_PACKAGES =
    listOf("password", "authenticator", "bank", "payments", "wallet", "phonepe", "paytm", "gpay")
private val AUTOMATION_BLOCKS =
    listOf(
        "settings",
        "systemui",
        "permission",
        "packageinstaller",
        "browser",
        "chrome",
        "firefox",
        "edge",
        "brave",
    )
