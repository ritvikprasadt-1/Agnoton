package com.agnoton.app.device

import android.os.Build

internal object EditionDeviceBridge {
    const val SUPPORTS_ACCESSIBILITY = true

    fun current(): DeviceCapabilities =
        DeviceCapabilities(
            VisibleControlService.bound != null,
            VisibleControlService.bound != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
        )

    suspend fun run(request: DeviceRequest): DeviceResult =
        VisibleControlService.bound?.run(request)
            ?: failed("Enable Agnoton visible controls in Android Accessibility settings first.")
}
