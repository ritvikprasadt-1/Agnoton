package com.agnoton.app.brain

import com.agnoton.app.data.BrainMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class BrainTest {
    @Test
    fun localAnswerPrecedesGateway() {
        assertEquals("**432**", LocalBrain.answer("Calculate 24 × 18"))
        assertEquals("Division by zero is undefined.", LocalBrain.answer("5 / 0"))
        assertEquals(Route.Local, pickRoute(BrainMode.Fast, true, true, true, true))
    }

    @Test
    fun localPrivacyAndOfflineRoute() {
        assertEquals(Route.Local, pickRoute(BrainMode.Private, true, true, true, false))
        assertEquals(Route.Local, pickRoute(BrainMode.Auto, true, true, false, false))
        assertEquals(Route.Local, pickRoute(BrainMode.Auto, false, true, true, false))
        assertEquals(Route.Gateway, pickRoute(BrainMode.Smart, true, true, true, false))
    }

    @Test
    fun ignoresMetadataAndReadsActualContent() {
        assertNull(parseDelta("""{"choices":[{"delta":{"role":"assistant"}}]}"""))
        assertNull(parseDelta("""{"choices":[{"delta":{"content":null}}]}"""))
        assertEquals("Agnoton", parseDelta("""{"choices":[{"delta":{"content":"Agnoton"}}]}"""))
    }

    @Test(expected = IOException::class)
    fun reportsProviderError() {
        parseDelta("""{"error":{"message":"unavailable"}}""")
    }
}
