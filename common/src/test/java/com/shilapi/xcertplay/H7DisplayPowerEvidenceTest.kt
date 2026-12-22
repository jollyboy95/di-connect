package com.shilapi.xcertplay

import org.junit.Assert.*
import org.junit.Test

class H7DisplayPowerEvidenceTest {
    @Test fun exactAndroidNineFormatKeepsOnlyNumericPowerState() {
        val line = "mCurrentState:PowerState state:2, param:0,mProcessingStartTime:1010,mLastSleepEntryTime:20"
        assertEquals(H7DisplayPowerEvidence.RawPower(2, 0), H7DisplayPowerEvidence.parsePower(line))
        assertEquals(H7DisplayPowerEvidence.RawPower(3, 0), H7DisplayPowerEvidence.parsePower("  mCurrentState:PowerState state:3, param:0"))
    }
    @Test fun unavailableMalformedAndAmbiguousNeverBecomeAState() {
        for (value in listOf(null, "", "permission denied", "PowerState state:2, param:0", "mCurrentState:PowerState state:999, param:0", "mCurrentState:PowerState state:2, param:0\nmCurrentState:PowerState state:3, param:0")) {
            assertNull(H7DisplayPowerEvidence.parsePower(value))
        }
    }
    @Test fun onlyParkAndExactZeroStartTheCapture() {
        assertTrue(H7DisplayPowerEvidence.parked(0f, "P"))
        for (speed in listOf(null, Float.NaN, Float.POSITIVE_INFINITY, -.1f, .1f, 1f)) assertFalse(H7DisplayPowerEvidence.parked(speed, "P"))
        for (gear in listOf(null, "D", "N", "R")) assertFalse(H7DisplayPowerEvidence.parked(0f, gear))
    }
    @Test fun malformedSuffixAndRepeatedFieldsFailClosed() {
        val line = "mCurrentState:PowerState state:2, param:0"
        for (tail in listOf(", param:1", ",", ",mProcessingStartTime:1", ",unknown",
            ",mProcessingStartTime:x,mLastSleepEntryTime:2", "\nmCurrentState:PowerState state:?")) {
            assertNull(H7DisplayPowerEvidence.parsePower(line + tail))
        }
    }

    @Test fun slowOrAmbiguousVehicleReadsCannotConfirmPark() {
        assertTrue(H7DisplayPowerEvidence.freshPark("0.0 km/h", "3", 10))
        assertFalse(H7DisplayPowerEvidence.freshPark("0", "3", GwmVehicleData.STALE_MILLIS + 1))
        for (gear in listOf(null, "3.5", "2", "3 2"))
            assertFalse(H7DisplayPowerEvidence.freshPark("0", gear, 1))
        for (speed in listOf(null, "0 then 1", "0.01", "NaN"))
            assertFalse(H7DisplayPowerEvidence.freshPark(speed, "3", 1))
    }

    @Test fun finalReadCannotRequestMoreThanRemainingTime() {
        assertEquals(3000, H7DisplayPowerEvidence.timeout(0))
        assertEquals(1, H7DisplayPowerEvidence.timeout(44999))
        assertEquals(0, H7DisplayPowerEvidence.timeout(45000))
    }
}
