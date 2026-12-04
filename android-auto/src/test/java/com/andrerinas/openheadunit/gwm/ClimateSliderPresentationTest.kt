package com.andrerinas.openheadunit.gwm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimateSliderPresentationTest {
    @Test fun expandedPanelRequiresConfirmedParkAtRest() {
        val parked = GwmVehicleData.Snapshot(0f, "P", null, null, null, 1_000L)
        assertTrue(ClimateSliderParkGuard.permits(parked, 1_250L))
        assertFalse(ClimateSliderParkGuard.permits(null, 1_250L))
        assertFalse(ClimateSliderParkGuard.permits(parked.copy(gear = null), 1_250L))
        assertFalse(ClimateSliderParkGuard.permits(parked.copy(gear = "D"), 1_250L))
        assertFalse(ClimateSliderParkGuard.permits(parked.copy(speedKph = null), 1_250L))
        assertFalse(ClimateSliderParkGuard.permits(parked.copy(speedKph = 0.5f), 1_250L))
        assertFalse(ClimateSliderParkGuard.permits(parked, 1_751L))
        assertFalse(ClimateSliderParkGuard.permits(parked, 999L))
    }

    @Test fun temperatureAndFanUseTheSameStepsAsTheQuickControls() {
        val temperature = ClimateSliderScale.TEMPERATURE
        val fan = ClimateSliderScale.FAN
        assertEquals(32, temperature.lastPosition)
        assertEquals(23.5f, temperature.valueAt(15), 0f)
        assertEquals(15, temperature.positionFor(23.5f))
        assertEquals(16f, temperature.valueAt(-1), 0f)
        assertEquals(32f, temperature.valueAt(100), 0f)
        assertEquals(6, fan.lastPosition)
        assertEquals(4f, fan.valueAt(3), 0f)
        assertNull(fan.positionFor(0f))
        assertNull(temperature.positionFor(Float.NaN))
    }
}
