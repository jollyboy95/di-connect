package com.andrerinas.openheadunit.gwm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClimateStripReadoutTest {
    @Test fun temperatureKeepsHalfDegreesAndShowsItsUnit() {
        assertEquals("23.5°C", ClimateStripReadout.temperature(23.5f))
        assertEquals("16.0°C", ClimateStripReadout.temperature(16f))
        assertEquals("32.0°C", ClimateStripReadout.temperature(32f))
        assertEquals("—", ClimateStripReadout.temperature(null))
        assertEquals("—", ClimateStripReadout.temperature(200f))
    }

    @Test fun fanDisplaysTheActualLevelAndDoesNotAssumeMissingMeansOff() {
        assertEquals("0/7", ClimateStripReadout.fan(0f))
        assertEquals("4/7", ClimateStripReadout.fan(4f))
        assertEquals("7/7", ClimateStripReadout.fan(7f))
        assertEquals("—", ClimateStripReadout.fan(null))
        assertEquals("—", ClimateStripReadout.fan(8f))
        assertEquals("—", ClimateStripReadout.fan(4.5f))
    }

    @Test fun acDistinguishesOffFromMissing() {
        assertEquals(false, ClimateStripReadout.acState(0f))
        assertEquals(true, ClimateStripReadout.acState(1f))
        assertNull(ClimateStripReadout.acState(null))
        assertNull(ClimateStripReadout.acState(2f))
    }
}
