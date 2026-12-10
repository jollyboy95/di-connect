package com.andrerinas.openheadunit.gwm

import com.andrerinas.openheadunit.DiConnectViews.MapWindow.Pixels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GwmMapPreviewFitTest {
    @Test fun wideStreamStaysWholeInsideTallPreviewWindow() {
        assertEquals(Pixels(480, 180, 960, 360),
            GwmMapPreviewFit.inside(1920, 720, Pixels(480, 0, 960, 720)))
    }

    @Test fun tallStreamStaysWholeInsideWidePreviewWindow() {
        assertEquals(Pixels(742, 120, 576, 432),
            GwmMapPreviewFit.inside(960, 720, Pixels(460, 120, 1140, 432)))
    }

    @Test fun matchedWindowAndInvalidContent() {
        val box = Pixels(121, 47, 960, 360)
        assertEquals(box, GwmMapPreviewFit.inside(1920, 720, box))
        assertNull(GwmMapPreviewFit.inside(0, 720, box))
        assertNull(GwmMapPreviewFit.inside(1920, 720, box.copy(width = 0)))
    }
}
