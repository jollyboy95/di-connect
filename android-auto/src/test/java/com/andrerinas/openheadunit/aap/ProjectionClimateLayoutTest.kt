package com.andrerinas.openheadunit.aap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectionClimateLayoutTest {
    @Test fun homeHandoffClearsThenRestoresClimateReservation() {
        val home = ProjectionClimateLayout(showingHome = true, foreground = true, pictureInPicture = false)
        assertFalse(home.canShowStrip)
        assertEquals(0, home.contentInset(attachedInset = 81, discoveryInset = 81, previousInset = 81))
        val full = home.copy(showingHome = false)
        assertTrue(full.canShowStrip)
        assertEquals(64, full.contentInset(attachedInset = 64, discoveryInset = 81, previousInset = 0))
    }

    @Test fun backgroundAndPipRemoveTheReservationEvenIfViewIsStillAttached() {
        val full = ProjectionClimateLayout(showingHome = false, foreground = true, pictureInPicture = false)
        for (hidden in listOf(full.copy(foreground = false), full.copy(pictureInPicture = true))) {
            assertFalse(hidden.canShowStrip)
            assertEquals(0, hidden.contentInset(attachedInset = 64, discoveryInset = 0, previousInset = 64))
        }
    }

    @Test fun collapseOrMissingAttachmentWithdrawsPreNegotiatedSpace() {
        val full = ProjectionClimateLayout(showingHome = false, foreground = true, pictureInPicture = false)
        assertEquals(0, full.contentInset(attachedInset = 0, discoveryInset = 64, previousInset = null))
    }

    @Test fun unrelatedProjectionKeepsMarginOnlyUpdates() {
        val full = ProjectionClimateLayout(showingHome = false, foreground = true, pictureInPicture = false)
        assertNull(full.contentInset(attachedInset = 0, discoveryInset = 0, previousInset = null))
    }
}
