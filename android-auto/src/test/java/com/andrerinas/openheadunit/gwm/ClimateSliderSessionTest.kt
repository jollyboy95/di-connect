package com.andrerinas.openheadunit.gwm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ClimateSliderSessionTest {
    private val park = GwmVehicleData.Snapshot(0f, "P", null, null, null, 1_000L)
    private val drive = park.copy(gear = "D")

    private fun ready() = checkNotNull(
        ParkedClimateSliderSession.open(ClimateSliderScale.FAN, 3f, park, 1_100L, true)
    )

    @Test fun movingBackgroundAndMissingValuesDoNotOpenAPanel() {
        assertNull(ParkedClimateSliderSession.open(ClimateSliderScale.FAN, 3f, drive, 1_100L, true))
        assertNull(ParkedClimateSliderSession.open(ClimateSliderScale.FAN, 3f, park, 1_100L, false))
        assertNull(ParkedClimateSliderSession.open(ClimateSliderScale.TEMPERATURE, Float.NaN, park, 1_100L, true))
    }

    @Test fun cancelAndLostParkPermanentlyInvalidateQueuedProposals() {
        for (stop in listOf("cancel", "drive", "hidden", "missing")) {
            val session = ready()
            session.preview(4)
            val request = checkNotNull(session.requestApply(park, 1_150L, true))
            when (stop) {
                "cancel" -> session.close()
                "drive" -> assertFalse(session.observe(drive, 1_155L, true))
                "hidden" -> assertFalse(session.observe(park, 1_155L, false))
                "missing" -> assertFalse(session.observe(null, 1_155L, true))
            }
            assertNull(session.takeForDispatch(request, park, 1_160L, true))
            assertNull(session.requestApply(park, 1_165L, true))
        }
    }

    @Test fun explicitApplyIsSingleUseAndNeedsFreshParkAgainAtDispatch() {
        val session = ready()
        assertNull(session.requestApply(park, 1_120L, true))
        session.preview(4)
        val request = checkNotNull(session.requestApply(park, 1_150L, true))
        assertNull(session.requestApply(park, 1_155L, true))
        assertEquals(5f, checkNotNull(session.takeForDispatch(request, park, 1_165L, true)), 0f)
        assertNull(session.takeForDispatch(request, park, 1_166L, true))

        val stale = ready()
        stale.preview(4)
        val queued = stale.requestApply(park, 1_150L, true)
        assertNotNull(queued)
        assertNull(stale.takeForDispatch(checkNotNull(queued), park, 1_751L, true))

        val expired = ready()
        expired.preview(4)
        val expiredRequest = checkNotNull(expired.requestApply(park, 1_150L, true))
        assertNull(expired.takeForDispatch(expiredRequest, park.copy(atMillis = 1_925L), 1_925L, true))
    }
}
