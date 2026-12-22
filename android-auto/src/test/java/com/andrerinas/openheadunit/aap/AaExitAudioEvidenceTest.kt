package com.andrerinas.openheadunit.aap

import com.andrerinas.openheadunit.aap.AaExitAudioEvidence.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AaExitAudioEvidenceTest {
    @Test fun reportsObservationsOnlyAndPreservesUnknownPlayback() {
        val evidence = AaExitAudioEvidence()
        assertEquals("no observations", evidence.report())
        evidence.record(Event.SESSION_START, 1000, true, null)
        evidence.record(Event.SCREEN_OFF, 1100, true, true)
        evidence.record(Event.PAUSE_REQUESTED, 1102, true, true)
        evidence.record(Event.SESSION_END, 1200, false, false)
        assertEquals(
            "+0ms SESSION_START connected=true playing=unknown | " +
                "+100ms SCREEN_OFF connected=true playing=yes | " +
                "+102ms PAUSE_REQUESTED connected=true playing=yes | " +
                "+200ms SESSION_END connected=false playing=no",
            evidence.report()
        )
    }

    @Test fun centreDisplayChangesDoNotImplySessionEnd() {
        val evidence = AaExitAudioEvidence()
        evidence.recordCentreDisplay(AaExitAudioEvidence.CentreDisplay.ON, 10, true, false)
        evidence.recordCentreDisplay(AaExitAudioEvidence.CentreDisplay.ON, 11, true, false)
        evidence.recordCentreDisplay(AaExitAudioEvidence.CentreDisplay.OFF, 15, true, null)
        evidence.recordCentreDisplay(AaExitAudioEvidence.CentreDisplay.OFF, 16, true, null)
        evidence.recordCentreDisplay(AaExitAudioEvidence.CentreDisplay.UNKNOWN, 18, true, null)
        assertEquals(
            "+0ms CENTRE_DISPLAY_ON connected=true playing=no | " +
                "+5ms CENTRE_DISPLAY_OFF connected=true playing=unknown | " +
                "+8ms CENTRE_DISPLAY_UNKNOWN connected=true playing=unknown",
            evidence.report()
        )
    }

    @Test fun boundedHistoryDropsOlderSamplesAndIgnoresClockReversal() {
        val evidence = AaExitAudioEvidence()
        evidence.record(Event.POWER_DISCONNECTED, -1, true, null)
        evidence.record(Event.SESSION_START, 1, true, null)
        (2L..20L).forEach { evidence.record(Event.SCREEN_ON, it, true, null) }
        evidence.record(Event.SHUTDOWN, 16, true, true)
        val report = evidence.report()
        assertEquals(16, report.split(" | ").size)
        assertTrue(report.startsWith("+0ms SCREEN_ON"))
        assertTrue(report.endsWith("+15ms SCREEN_ON connected=true playing=unknown"))
        assertFalse(report.contains("SHUTDOWN"))
        assertFalse(report.contains("SESSION_START"))
    }
}
