package com.agnoton.app.device

internal object EditionDeviceBridge {
    const val SUPPORTS_ACCESSIBILITY = false

    fun current() = DeviceCapabilities(false)

    suspend fun run(request: DeviceRequest): DeviceResult =
        failed(
            if (request.mode == DeviceMode.Background) {
                "Background device control is unavailable. Your screen was untouched."
            } else {
                "This edition opens apps and system settings through Android."
            },
        )
}
