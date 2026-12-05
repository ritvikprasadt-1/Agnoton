package com.agnoton.app.device

import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal interface VisibleDevicePort {
    fun observe(target: DeviceTarget): DeviceSnapshot?

    suspend fun click(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ): Boolean

    suspend fun enterText(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ): Boolean

    fun readBack(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ): Boolean

    suspend fun visionTap(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        step: DeviceStep,
    ): Boolean
}

internal class DeviceLoop(
    private val port: VisibleDevicePort,
    private val wait: suspend () -> Unit = { delay(POLL_MS) },
) {
    @Suppress("ReturnCount")
    suspend fun run(request: DeviceRequest): DeviceResult {
        if (request.mode != DeviceMode.Visible) {
            return failed("Background device control is awaiting display isolation tests.")
        }
        if (!request.inspect && (request.steps.isEmpty() || !request.validSteps)) {
            return failed("Check the action selectors and enter the expected result for each tap.")
        }
        if (request.requiresInput && !request.input.validDeviceInput()) {
            return failed("Enter a short, non-sensitive value for the editable field.")
        }
        val launch = awaitTarget(request.target) ?: return failed("The selected app did not become active.")
        if (request.inspect) {
            if (launch.sensitive) return failed(SENSITIVE_SCREEN)
            val controls =
                launch.nodes.values
                    .map { it.resId }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
            return DeviceResult.Inspected(controls, truncated = !launch.complete)
        }
        var current = launch
        for ((index, step) in request.steps.withIndex()) {
            val blocked = current.blockReason()
            if (blocked != null) return failed(blocked)
            val verified =
                runStep(request, current, step)
                    ?: return failed("Step ${index + 1} could not be verified. Check the app before retrying.")
            current = verified
        }
        return DeviceResult.Verified(
            steps = request.steps.size,
            recordable = !request.usesVision,
        )
    }

    private suspend fun runStep(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        step: DeviceStep,
    ): DeviceSnapshot? =
        when (step.operation) {
            DeviceOperation.Click -> verifyClick(request, frame, step)
            DeviceOperation.EnterText -> {
                val editable = frame.find(step.resource)?.flags?.contains("editable") == true
                if (editable && port.enterText(request, frame, step.resource)) {
                    observeUntil(request.target) { port.readBack(request, it, step.resource) }
                } else {
                    null
                }
            }
            DeviceOperation.VisionTap ->
                if (port.visionTap(request, frame, step)) {
                    port.observe(request.target)?.takeIf { it.blockReason() == null && it.windowId == frame.windowId }
                } else {
                    null
                }
        }

    private suspend fun verifyClick(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        step: DeviceStep,
    ): DeviceSnapshot? {
        val ready = frame.find(step.resource) != null && frame.nodes.values.none { it.resId == step.evidence }
        if (!ready || !port.click(request, frame, step.resource)) return null
        return observeUntil(request.target) { updated ->
            val changes = updated.diff(frame)
            changes.added.any { it.resId == step.evidence } || changes.updated.any { it.resId == step.evidence }
        }
    }

    private suspend fun observeUntil(
        target: DeviceTarget,
        matches: (DeviceSnapshot) -> Boolean,
    ): DeviceSnapshot? {
        repeat(VERIFY_POLLS) {
            val snapshot = port.observe(target)?.takeIf { it.blockReason() == null }
            if (snapshot == null || matches(snapshot)) return snapshot
            wait()
        }
        return null
    }

    private suspend fun awaitTarget(target: DeviceTarget): DeviceSnapshot? =
        withTimeoutOrNull(LAUNCH_TIMEOUT) {
            var frame = port.observe(target)
            while (frame == null) {
                wait()
                frame = port.observe(target)
            }
            frame
        }
}

internal fun String.validDeviceInput(): Boolean {
    val acceptableLength = length <= MAX_INPUT_LENGTH && isNotBlank()
    return acceptableLength && none { it.isISOControl() } && !isSensitive()
}

internal fun failed(reason: String) = DeviceResult.Failed(reason)

internal fun DeviceSnapshot.blockReason(): String? =
    when {
        sensitive -> SENSITIVE_SCREEN
        !complete -> "The app screen is too dense to verify a unique control. Agnoton stopped."
        else -> null
    }

private const val POLL_MS = 150L
private const val VERIFY_POLLS = 12
private const val LAUNCH_TIMEOUT = 5_000L

private const val SENSITIVE_SCREEN = "This screen may contain credentials or a sensitive action. Agnoton stopped."
