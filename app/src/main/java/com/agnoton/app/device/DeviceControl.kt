package com.agnoton.app.device

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class DeviceRun(
    val result: DeviceResult? = null,
    val recorded: DeviceRequest? = null,
    val running: Boolean = false,
)

internal class DeviceControl(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val launcher = DeviceLauncher(context)
    private val runState = MutableStateFlow(DeviceRun())
    val state = runState.asStateFlow()
    private var job: Job? = null

    fun apps() = launcher.targets()

    fun settings(
        activity: Activity,
        action: String,
    ) {
        if (runState.value.running) return
        if (settingsShortcuts.none { it.second == action }) return
        runState.value = DeviceRun(launcher.openSettings(activity, action))
    }

    fun start(
        activity: Activity,
        request: DeviceRequest,
    ) {
        if (runState.value.running) return
        val result =
            when (EditionDeviceBridge.current().select(request)) {
                DeviceRoute.Intent -> launcher.open(activity, request.target)
                DeviceRoute.Accessibility -> launchVisible(activity, request)
                DeviceRoute.Unavailable -> failed(unavailable(request))
            }
        if (result != null) runState.value = DeviceRun(result)
    }

    fun stop() {
        job?.cancel()
    }

    fun dismissRecording() {
        runState.value = runState.value.copy(recorded = null)
    }

    @Suppress("ReturnCount")
    private fun launchVisible(
        activity: Activity,
        request: DeviceRequest,
    ): DeviceResult? {
        validationError(request, activity.packageName)?.let { return failed(it) }
        val launch = launcher.open(activity, request.target)
        if (launch is DeviceResult.Failed) return launch
        runState.value = DeviceRun(running = true)
        job =
            scope.launch {
                try {
                    val result = EditionDeviceBridge.run(request)
                    val recording =
                        request.copy(input = "").takeIf { result is DeviceResult.Verified && result.recordable }
                    runState.value = DeviceRun(result, recording)
                } catch (cancelled: CancellationException) {
                    runState.value = DeviceRun(failed("Stopped. Any changes already made remain in the selected app."))
                    throw cancelled
                } catch (_: RuntimeException) {
                    runState.value =
                        DeviceRun(failed("Android ended the action. Check the selected app before retrying."))
                }
            }
        return null
    }
}

private fun unavailable(request: DeviceRequest): String =
    when {
        request.mode == DeviceMode.Background ->
            "The isolated display has not passed device tests. Android was left untouched."
        EditionDeviceBridge.SUPPORTS_ACCESSIBILITY ->
            "Enable Agnoton visible controls in Android Accessibility settings to inspect or interact with controls."
        else -> "This edition can open apps and settings. Visible UI actions require the Power edition."
    }

private fun validationError(
    request: DeviceRequest,
    ownPackage: String,
): String? =
    when {
        !allowsVisibleSteps(request.target, ownPackage) ->
            "Its controls are protected. Use Android’s Open app action."
        request.usesVision && !EditionDeviceBridge.current().vision ->
            "Visual tapping requires Android 14 or newer and the Power accessibility service."
        !request.validSteps -> "Use IDs from Inspect controls. Taps need a control ID and an expected result ID."
        request.requiresInput && !request.input.validDeviceInput() ->
            "Enter a short, non-sensitive value for the field."
        else -> null
    }
