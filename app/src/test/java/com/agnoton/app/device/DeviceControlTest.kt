package com.agnoton.app.device

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceControlTest {
    @Test
    fun backgroundNeverFallsBackToTheDefaultDisplay() =
        runBlocking {
            val fixture = Fixture()
            val request = DeviceRequest(target, DeviceMode.Background, steps = listOf(click))
            assertEquals(DeviceRoute.Unavailable, DeviceCapabilities(true, true).select(request))
            assertEquals(DeviceRoute.Unavailable, DeviceCapabilities(false).select(request.copy(steps = emptyList())))
            assertTrue(DeviceLoop(fixture).run(request) is DeviceResult.Failed)
            assertEquals(0, fixture.observations)
            assertEquals(0, fixture.mutations)
        }

    @Test
    fun playFallsBackToUserInitiatedIntentForOpening() {
        assertEquals(DeviceRoute.Intent, DeviceCapabilities(false).select(DeviceRequest(target)))
        val tap = DeviceRequest(target, steps = listOf(click))
        assertEquals(DeviceRoute.Unavailable, DeviceCapabilities(false).select(tap))
        assertEquals(DeviceRoute.Accessibility, DeviceCapabilities(true).select(DeviceRequest(target, inspect = true)))
    }

    @Test
    fun snapshotsAreBoundedAndNeverExposeEditableTextOrSecrets() {
        val marker = "SyntheticFixturePassword123456789"
        val sample =
            listOf(
                node("secret", "password_field", marker, password = true),
                node("field", "note", "A private draft", editable = true),
                node("mail", "person", "person@example.org"),
            )
        val state = pruneSnapshot(1, 7, sample, completeScan = true)
        val encoded = Json.encodeToString(state.nodes.values.toList())
        assertTrue(state.sensitive)
        assertFalse(encoded.contains(marker))
        assertFalse(encoded.contains("A private draft"))
        assertFalse(encoded.contains("person@example.org"))
        val many = (1..180).map { node("$it", "control_$it", "Button label for fixture number $it") }
        val bounded = pruneSnapshot(1, 7, many, completeScan = true)
        assertFalse(bounded.complete)
        assertTrue(Json.encodeToString(bounded.nodes.values.toList()).encodeToByteArray().size <= SNAPSHOT_BYTES)
    }

    @Test
    fun diffTracksMutationsWithoutTreatingNewSnapshotIdsAsChanges() {
        val initial = snapshot(1, listOf(node("a", "tap"), node("b", "removed"), node("c", "other")))
        val updated = snapshot(2, listOf(node("a", "tap", "Changed label"), node("c", "other"), node("d", "done")))
        val diff = updated.diff(initial)
        assertEquals(listOf("done"), diff.added.map { it.resId })
        assertEquals(listOf("tap"), diff.updated.map { it.resId })
        assertEquals(listOf(initial.nodes.getValue("b").id), diff.removed)
        assertFalse(initial.find("tap")?.id == updated.find("tap")?.id)
    }

    @Test
    fun clickRequiresNewEvidenceAndStopsOnHandoff() =
        runBlocking {
            val fixture = Fixture()
            val request = DeviceRequest(target, steps = listOf(click))
            assertEquals(DeviceResult.Verified(1, true), DeviceLoop(fixture).run(request))
            val duplicate = Fixture(alreadyVisible = true)
            assertTrue(DeviceLoop(duplicate).run(DeviceRequest(target, steps = listOf(click))) is DeviceResult.Failed)
            assertEquals(0, duplicate.mutations)
            val handoff = Fixture(leaveAfterClick = true)
            assertTrue(DeviceLoop(handoff).run(DeviceRequest(target, steps = listOf(click))) is DeviceResult.Failed)
            assertEquals(1, handoff.mutations)
        }

    @Test
    fun duplicateSelectorsCannotIdentifyAControl() =
        runBlocking {
            val fixture = Fixture(duplicateControl = true)
            assertNull(fixture.observe(target)?.find("tap"))
            assertTrue(DeviceLoop(fixture).run(DeviceRequest(target, steps = listOf(click))) is DeviceResult.Failed)
            assertEquals(0, fixture.mutations)
        }

    @Test
    fun replayUsesFreshReadBackAndNeverContainsTheInput() =
        runBlocking {
            val skill = DeviceSkill("id", "Fill test", target, listOf(typing))
            val stored = Json.encodeToString(skill)
            assertFalse(stored.contains("New input"))
            val request = DeviceRequest(skill.target, steps = skill.steps, input = "New input")
            assertEquals(DeviceResult.Verified(1, true), DeviceLoop(Fixture()).run(request))
            val unchanged = Fixture(typeHasEffect = false)
            assertTrue(DeviceLoop(unchanged) {}.run(request) is DeviceResult.Failed)
            assertFalse("password 123456".validDeviceInput())
        }

    @Test
    fun verifiedVisionActionsCannotBeSavedAsSkills() =
        runBlocking {
            val request = DeviceRequest(target, steps = listOf(DeviceStep(DeviceOperation.VisionTap, "")))
            assertEquals(DeviceResult.Verified(1, false), DeviceLoop(Fixture()).run(request))
        }
}

private val target = DeviceTarget("app.test", "Test", "Fixture")
private val click = DeviceStep(DeviceOperation.Click, "tap", "done")
private val typing = DeviceStep(DeviceOperation.EnterText, "entry")

private class Fixture(
    private val alreadyVisible: Boolean = false,
    private val leaveAfterClick: Boolean = false,
    private val duplicateControl: Boolean = false,
    private val typeHasEffect: Boolean = true,
) : VisibleDevicePort {
    var mutations = 0
        private set
    var observations = 0
        private set
    private var typed = ""

    override fun observe(target: DeviceTarget): DeviceSnapshot? {
        if (leaveAfterClick && mutations != 0) return null
        observations++
        val nodes =
            buildList {
                add(node("a", "tap"))
                add(node("b", "entry", editable = true))
                if (duplicateControl) add(node("c", "tap"))
                if (alreadyVisible || mutations != 0) add(node("d", "done"))
            }
        return snapshot(observations.toLong(), nodes)
    }

    override suspend fun click(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ): Boolean {
        mutations++
        return true
    }

    override suspend fun enterText(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ): Boolean {
        if (typeHasEffect) typed = request.input
        return true
    }

    override fun readBack(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        resource: String,
    ) = typed == request.input

    override suspend fun visionTap(
        request: DeviceRequest,
        frame: DeviceSnapshot,
        step: DeviceStep,
    ) = true
}

private fun snapshot(
    id: Long,
    nodes: List<RawDeviceNode>,
) = pruneSnapshot(id, 7, nodes, completeScan = true)

private fun node(
    path: String,
    resource: String,
    text: String = "",
    editable: Boolean = false,
    password: Boolean = false,
) = RawDeviceNode(
    path = path,
    role = "Control",
    resource = resource,
    bounds = ScreenBounds(0, 0, 100, 100),
    label = text,
    clickable = !editable,
    editable = editable,
    enabled = true,
    password = password,
)
