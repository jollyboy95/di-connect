package com.andrerinas.openheadunit.gwm

import org.junit.Assert.*
import org.junit.Test

class ProjectionClimateControlTest {
    @Test fun driverAndPassengerUseExistingHalfDegreeValues() {
        for (control in listOf(ProjectionClimateControl.DRIVER, ProjectionClimateControl.PASSENGER)) {
            assertEquals(47, control.stepValue(23.5f))
            assertEquals(24f, control.validTarget(23.5f, 48))
            assertNull(control.validTarget(23.5f, 31))
            assertNull(control.validTarget(23.5f, 65))
            assertNull(control.validTarget(23.5f, 47))
            assertEquals("23.5", climateWire(23.5f))
            assertEquals("24", climateWire(24f))
        }
    }

    @Test fun unavailableOrUnrecognisedFeedbackCannotProduceAWrite() {
        for (control in ProjectionClimateControl.entries) {
            assertNull(control.validTarget(null, control.minimum))
            assertNull(control.validTarget(Float.NaN, control.minimum))
            assertNull(control.validTarget(-1000f, control.minimum))
        }
        assertNull(ProjectionClimateControl.AC.validTarget(2f, 0))
        assertEquals(2f, ProjectionClimateControl.FAN.validTarget(3f, 2))
        assertEquals(0f, ProjectionClimateControl.DRIVER_SEAT.validTarget(3f, 0))
        assertTrue(ProjectionClimateControl.entries.none { "airflow" in it.key || "outlet" in it.key })
    }

    @Test fun insetScalesToNegotiatedMapAndDoesNotReserveSpaceWhenCollapsed() {
        assertEquals(64, projectionClimateInset(800, 0, 800, 64))
        assertEquals(48, projectionClimateInset(800, 100, 800, 64))
        assertEquals(0, projectionClimateInset(800, 100, 800, 0))
        assertEquals(0, projectionClimateInset(800, 100, 0, 64))
    }
}
