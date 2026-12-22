package com.andrerinas.openheadunit.aap

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class H7CentreMediaPauseTest {
    @Test fun confirmedOffPausesOnlyWhenExplicitlyPlaying() {
        val gate = H7CentreMediaPause()
        assertFalse(gate.onDisplay(false, true))
        assertFalse(gate.onPlayback(true, true))
        assertTrue(gate.onDisplay(true, true))
        assertFalse(gate.onDisplay(true, true))
        assertFalse(gate.onPlayback(true, true))
    }

    @Test fun startingNewMediaDuringConfirmedOffRequestsOnePause() {
        val gate = H7CentreMediaPause()
        assertFalse(gate.onDisplay(true, true))
        assertTrue(gate.onPlayback(true, true))
        assertFalse(gate.onPlayback(false, true))
        assertTrue(gate.onPlayback(true, true))
        assertFalse(gate.onPlayback(true, true))
        assertFalse(gate.onDisplay(false, true))
        assertFalse(gate.onPlayback(true, true))
    }

    @Test fun disconnectedOrUnconfirmedDisplayDoNotSendPause() {
        val gate = H7CentreMediaPause()
        gate.onDisplay(true, false)
        assertFalse(gate.onPlayback(true, false))
        gate.resetSession()
        assertFalse(gate.onDisplay(true, true))
        assertTrue(gate.onPlayback(true, true))
        gate.resetSession()
        gate.onDisplay(false, true)
        assertFalse(gate.onPlayback(true, true))
    }
}
