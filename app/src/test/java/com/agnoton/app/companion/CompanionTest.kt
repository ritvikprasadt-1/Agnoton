package com.agnoton.app.companion

import android.view.KeyEvent
import com.agnoton.app.agent.AgentIntent
import com.agnoton.app.data.ResearchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionTest {
    @Test
    fun queueAcceptsOnlyBackgroundReadOnlyResearch() {
        val intent = scheduledResearch("Who is Ada Lovelace?") as AgentIntent.Search
        assertEquals(ResearchMode.Background, intent.mode)
        assertTrue(scheduledResearch("Browse https://example.org") is AgentIntent.Browse)
        assertNull(scheduledResearch("Who is Ada Lovelace in visible mode?"))
        assertNull(scheduledResearch("Remember this note"))
        assertNull(scheduledResearch("Share source"))
        assertNull(scheduledResearch("Forget this note"))
    }

    @Test
    fun foregroundVolumeChordFiresOncePerPress() {
        val keys = VolumeStopChord()
        assertFalse(keys.update(KeyEvent.KEYCODE_VOLUME_UP, true))
        assertFalse(keys.update(KeyEvent.KEYCODE_VOLUME_UP, true))
        assertTrue(keys.update(KeyEvent.KEYCODE_VOLUME_DOWN, true))
        assertFalse(keys.update(KeyEvent.KEYCODE_VOLUME_DOWN, true))
        assertFalse(keys.update(KeyEvent.KEYCODE_VOLUME_UP, false))
        assertTrue(keys.update(KeyEvent.KEYCODE_VOLUME_UP, true))
        keys.reset()
        assertFalse(keys.update(KeyEvent.KEYCODE_VOLUME_DOWN, true))
        assertFalse(keys.update(KeyEvent.KEYCODE_BACK, true))
    }
}
