package com.andrerinas.openheadunit.gwm

import com.andrerinas.openheadunit.gwm.H7ClusterVisibility.Centre
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class H7ClusterVisibilityTest {
    @Test fun confirmedOffHidesOnConnectAndUnknownCannotWakeIt() {
        assertTrue(H7ClusterVisibility.hidden(true, false, Centre.OFF))
        assertTrue(H7ClusterVisibility.hidden(true, true, Centre.OFF))
        assertTrue(H7ClusterVisibility.hidden(true, true, Centre.UNCONFIRMED))
        assertFalse(H7ClusterVisibility.hidden(true, true, Centre.ON))
    }

    @Test fun unknownAtStartupAndOtherVehiclesKeepExistingBehaviour() {
        assertFalse(H7ClusterVisibility.hidden(true, false, Centre.UNCONFIRMED))
        for (state in Centre.entries) {
            assertFalse(H7ClusterVisibility.hidden(false, false, state))
            assertFalse(H7ClusterVisibility.hidden(false, true, state))
        }
    }
}
