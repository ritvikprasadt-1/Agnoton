package com.agnoton.app.brain.local

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.core.content.edit
import java.io.File

internal enum class DeviceTier { S, A, B, C }

internal data class DeviceProfile(
    val totalRam: Long,
    val availableRam: Long,
    val lowRam: Boolean,
    val android: Int,
    val soc: String,
    val gpuCandidate: Boolean,
    val npuCandidate: Boolean?,
    val freeStorage: Long,
    val thermalStatus: Int?,
    val thermalHeadroom: Float?,
    val batteryPercent: Int?,
    val powerSave: Boolean,
    val tier: DeviceTier,
) {
    fun fits(bytes: Long): Boolean = !lowRam && availableRam >= bytes
}

internal class DeviceProfiler(
    private val context: Context,
) {
    private val settings = context.getSharedPreferences("brain-bench", Context.MODE_PRIVATE)

    fun profile(readHeadroom: Boolean = false): DeviceProfile {
        val activity = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also(activity::getMemoryInfo)
        val power = context.getSystemService(PowerManager::class.java)
        val battery = context.getSystemService(BatteryManager::class.java)
        val initial = tier(memory.totalMem, activity.isLowRamDevice)
        val override = DeviceTier.entries.firstOrNull { it.name == settings.getString("tier", null) }
        val percent = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return DeviceProfile(
            totalRam = memory.totalMem,
            availableRam = memory.availMem,
            lowRam = activity.isLowRamDevice,
            android = Build.VERSION.SDK_INT,
            soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE,
            gpuCandidate = context.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION),
            npuCandidate = null,
            freeStorage = allocatableBytes(context, context.filesDir),
            thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) power.currentThermalStatus else null,
            thermalHeadroom =
                if (readHeadroom && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    power.getThermalHeadroom(0).takeIf(Float::isFinite)
                } else {
                    null
                },
            batteryPercent = percent.takeIf { it in 0..FULL_BATTERY_PERCENT },
            powerSave = power.isPowerSaveMode,
            tier = override ?: initial,
        )
    }

    fun saveMeasuredTier(tier: DeviceTier) {
        settings.edit { putString("tier", tier.name) }
    }
}

internal fun tier(
    ram: Long,
    lowRam: Boolean,
): DeviceTier =
    when {
        lowRam -> DeviceTier.C
        ram >= S_MIN_RAM * GIB -> DeviceTier.S
        ram >= A_MIN_RAM * GIB -> DeviceTier.A
        ram >= B_MIN_RAM * GIB -> DeviceTier.B
        else -> DeviceTier.C
    }

internal const val GIB = 1_073_741_824L

private const val S_MIN_RAM = 12
private const val A_MIN_RAM = 8
private const val B_MIN_RAM = 6

private const val FULL_BATTERY_PERCENT = 100

internal fun allocatableBytes(
    context: Context,
    directory: File,
): Long {
    val storage = context.getSystemService(StorageManager::class.java)
    return try {
        storage.getAllocatableBytes(storage.getUuidForPath(directory))
    } catch (_: java.io.IOException) {
        StatFs(directory.path).availableBytes
    }
}
