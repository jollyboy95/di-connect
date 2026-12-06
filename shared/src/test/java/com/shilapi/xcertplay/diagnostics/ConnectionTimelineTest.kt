package com.shilapi.xcertplay.diagnostics

import com.shilapi.xcertplay.diagnostics.ConnectionTimeline.Reason
import com.shilapi.xcertplay.diagnostics.ConnectionTimeline.Source
import com.shilapi.xcertplay.diagnostics.ConnectionTimeline.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionTimelineTest {
    @Test fun boundedTimelinePreservesObservationOrderAcrossClockChanges() {
        var now = 5000L
        val t = ConnectionTimeline(2) { now }
        t.record(Source.BOOT, State.RECEIVED)
        t.record(Source.LOCAL_ADB, State.ATTEMPT)
        now = 0
        t.record(Source.LOCAL_ADB, State.FAILED, Reason.APPROVAL_REQUIRED)
        assertEquals(listOf(State.ATTEMPT, State.FAILED), t.snapshot().map { it.state })
        assertTrue(t.report().contains("1970-01-01T00:00:00.000Z LOCAL_ADB FAILED (APPROVAL_REQUIRED)"))
        assertFalse(t.report().contains("BOOT"))
    }

    @Test fun pollingStateIsDeduplicatedButAttemptsAreNot() {
        val t = ConnectionTimeline()
        repeat(5) { t.record(Source.GWM_HOME, State.AVAILABLE, changesOnly = true) }
        t.record(Source.GWM_HOME, State.UNAVAILABLE, Reason.NO_READINGS, changesOnly = true)
        t.record(Source.GWM_HOME, State.AVAILABLE, changesOnly = true)
        repeat(2) { t.record(Source.LOCAL_ADB, State.ATTEMPT) }
        assertEquals(listOf(State.AVAILABLE, State.UNAVAILABLE, State.AVAILABLE, State.ATTEMPT, State.ATTEMPT),
            t.snapshot().map { it.state })
    }
}
