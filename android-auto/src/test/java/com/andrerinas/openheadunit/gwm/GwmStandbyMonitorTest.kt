package com.andrerinas.openheadunit.gwm

import org.junit.Assert.assertEquals
import org.junit.Test

class GwmStandbyMonitorTest {
    @Test fun ignitionOffKeepsAccessoryPlaybackUntilTheCarEntersStandby() {
        val state = HavalPowerState()
        val modes = listOf(3f, 4f, 4f, 2f, 2f, null, 0f, 2f, 3f)
        assertEquals(listOf(false, true, false), modes.mapNotNull(state::change))
    }

    @Test fun newSessionAlreadyInStandbyClosesItsOutputOnce() {
        val state = HavalPowerState()
        val modes = listOf(null, -1001f, Float.NaN, 2f, null, 2f)
        assertEquals(listOf(true), modes.mapNotNull(state::change))
    }
}
