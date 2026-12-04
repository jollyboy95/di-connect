package com.andrerinas.openheadunit.gwm

import com.andrerinas.openheadunit.gwm.ProjectionClimatePlacement.Display
import com.andrerinas.openheadunit.gwm.ProjectionClimatePlacement.Entry
import com.andrerinas.openheadunit.gwm.ProjectionClimatePlacement.Plan
import com.andrerinas.openheadunit.gwm.ProjectionClimatePlacement.Surface
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectionClimatePlacementTest {
    private fun plan(
        entry: Entry = Entry.HOME,
        surface: Surface = Surface.FULL_PROJECTION,
        foreground: Boolean = true,
        enabled: Boolean = true,
        readouts: Boolean = true,
        authorized: Boolean = false,
        strip: Int = 81,
        height: Int = 1080,
        reserved: Int = 81,
    ) = ProjectionClimatePlacement.evaluate(surface, entry, foreground, enabled, readouts, authorized,
        strip, height, reserved)

    @Test fun homeHandoffPreservesReturnAffordanceWithoutGrantingControlAccess() {
        assertEquals(Plan(Display.HIDDEN, 0, false), plan(surface = Surface.HOME))
        assertEquals(Plan(Display.HIDDEN, 81, true), plan(reserved = 0))
        assertEquals(Plan(Display.READOUTS, 81, true), plan())
    }

    @Test fun ordinaryEntryDoesNotAddHomeButton() {
        assertEquals(Plan(Display.READOUTS, 81, false), plan(entry = Entry.CONNECTION_SCREEN))
        assertEquals(Plan(Display.CONTROLS, 81, false), plan(entry = Entry.CONNECTION_SCREEN, authorized = true))
    }

    @Test fun noStripInPictureInPictureOrWhileBackgrounded() {
        assertEquals(Plan(Display.HIDDEN, 0, false), plan(surface = Surface.PICTURE_IN_PICTURE, authorized = true))
        assertEquals(Plan(Display.HIDDEN, 0, false), plan(foreground = false, authorized = true))
    }

    @Test fun disabledAndUnavailableStatesNeverRenderAnOverlay() {
        assertEquals(Plan(Display.HIDDEN, 0, true), plan(enabled = false))
        assertEquals(Plan(Display.HIDDEN, 0, true), plan(readouts = false))
    }

    @Test fun compactLayoutMustReserveEnoughSpaceBeforeDisplay() {
        assertEquals(Plan(Display.HIDDEN, 27, true), plan(strip = 27, height = 360, reserved = 26))
        assertEquals(Plan(Display.READOUTS, 27, true), plan(strip = 27, height = 360, reserved = 27))
        assertEquals(Plan(Display.HIDDEN, 27, true), plan(strip = 27, height = 360, reserved = 360))
        assertEquals(Plan(Display.HIDDEN, 0, true), plan(strip = 360, height = 360))
    }
}
