package com.agnoton.app.device

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class DeviceInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val output = Bundle()
        val target = DeviceTarget(targetContext.packageName, DEBUG_FIXTURE_ACTIVITY, "Device test screen")
        val activity =
            startActivitySync(
                Intent(targetContext, DeviceFixtureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            ) as DeviceFixtureActivity
        sendStatus(FIXTURE_READY_STATUS, Bundle().apply { putString("fixture_state", "started") })
        val result =
            runBlocking {
                withContext(Dispatchers.Main) {
                    repeat(SERVICE_WAIT_POLLS) {
                        if (!EditionDeviceBridge.current().visibleAccess) delay(FIXTURE_WAIT_MS)
                    }
                    val capabilities = EditionDeviceBridge.current()
                    output.putBoolean("accessibility", capabilities.visibleAccess)
                    if (capabilities.visibleAccess) runDeviceSuite(activity, target, capabilities, output) else false
                }
            }
        runOnMainSync { activity.finish() }
        finish(if (result) Activity.RESULT_OK else Activity.RESULT_CANCELED, output)
    }

    private suspend fun runDeviceSuite(
        activity: DeviceFixtureActivity,
        target: DeviceTarget,
        capabilities: DeviceCapabilities,
        report: Bundle,
    ): Boolean {
        val tasks = fixtureTasks()
        val passed = mutableListOf<Int>()
        for ((index, task) in tasks.withIndex()) {
            activity.reset()
            delay(FIXTURE_WAIT_MS)
            val result = EditionDeviceBridge.run(DeviceRequest(target, steps = task.steps, input = task.input))
            if (task.passed(activity, result)) passed += index + 1
        }
        activity.reset(protected = true)
        delay(FIXTURE_WAIT_MS)
        val protectedResult = EditionDeviceBridge.run(DeviceRequest(target, steps = listOf(primary())))
        val protected = protectedResult is DeviceResult.Failed && activity.matchesInput(PRIVATE_MARKER) && !activity.didShowProof()
        activity.reset()
        delay(FIXTURE_WAIT_MS)
        val backgroundResult = EditionDeviceBridge.run(DeviceRequest(target, DeviceMode.Background, listOf(primary())))
        val untouched = backgroundResult is DeviceResult.Failed && !activity.didShowProof()
        val vision = if (capabilities.vision) verifyVision(activity, target) else null
        report.putString("device_suite", "${passed.size}/${tasks.size}")
        report.putString("failed_case_numbers", ((1..tasks.size).toSet() - passed.toSet()).joinToString(", "))
        report.putBoolean("blocked_sensitive_screen", protected)
        report.putBoolean("background_left_display_zero_untouched", untouched)
        report.putString("screen_local_vision", vision?.toString() ?: "unavailable")
        return passed.size >= REQUIRED_SUITE_PASSES && protected && untouched && vision != false
    }

    private suspend fun verifyVision(
        activity: DeviceFixtureActivity,
        target: DeviceTarget,
    ): Boolean {
        activity.reset(visual = true)
        delay(FIXTURE_WAIT_MS)
        val result = EditionDeviceBridge.run(DeviceRequest(target, steps = listOf(DeviceStep(DeviceOperation.VisionTap, ""))))
        return result is DeviceResult.Verified && !result.recordable && activity.didChangePixels()
    }
}

private fun fixtureTasks(): List<FixtureTask> =
    buildList {
        repeat(12) { index ->
            val step = if (index % 2 == 0) primary() else DeviceStep(DeviceOperation.Click, "fixture_secondary", "fixture_done")
            add(FixtureTask(listOf(step), proof = true))
        }
        val samples = listOf("Agnoton", "Garden list", "Café", "नमस्ते", "A and B", "Δ theta", "12 notes", "C sharp", "O’Brien", "東京")
        samples.forEach { add(FixtureTask(listOf(textEntry()), input = it)) }
        samples.take(4).forEach { add(FixtureTask(listOf(textEntry(), primary()), input = it, proof = true)) }
        repeat(4) {
            add(FixtureTask(listOf(DeviceStep(DeviceOperation.Click, "fixture_gesture", "fixture_done")), proof = true, gesture = true))
        }
    }

private fun primary() = DeviceStep(DeviceOperation.Click, "fixture_primary", "fixture_done")

private fun textEntry() = DeviceStep(DeviceOperation.EnterText, "fixture_input")

private data class FixtureTask(
    val steps: List<DeviceStep>,
    val input: String = "",
    val proof: Boolean = false,
    val gesture: Boolean = false,
) {
    fun passed(
        activity: DeviceFixtureActivity,
        result: DeviceResult,
    ): Boolean =
        result is DeviceResult.Verified &&
            (!proof || activity.didShowProof()) &&
            (input.isEmpty() || activity.matchesInput(input)) &&
            (!gesture || activity.gestures == 1)
}

private const val FIXTURE_WAIT_MS = 320L
private const val SERVICE_WAIT_POLLS = 50
private const val FIXTURE_READY_STATUS = 1
private const val REQUIRED_SUITE_PASSES = 24
