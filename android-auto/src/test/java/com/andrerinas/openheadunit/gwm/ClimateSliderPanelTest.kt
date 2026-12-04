package com.andrerinas.openheadunit.gwm

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [29], application = Application::class, manifest = Config.NONE, qualifiers = "en-w480dp-h320dp-land-xhdpi")
class ClimateSliderPanelTest {
    @Test fun compactTemperaturePreviewShowsCurrentValueAndLimitsWithoutSendingAnAction() {
        val panel = ClimateSliderPanel(RuntimeEnvironment.getApplication(), "Driver temperature",
            ClimateSliderScale.TEMPERATURE, 15, ClimateStripReadout::temperature,
            onPreview = { error("Constructing or updating the preview must not dispatch a user action") })
        fun views(root: View): Sequence<View> = sequence {
            yield(root)
            if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(views(root.getChildAt(i)))
        }

        val slider = views(panel).filterIsInstance<SeekBar>().single()
        val labels = views(panel).filterIsInstance<TextView>().map { it.text.toString() }.toList()
        assertEquals("Driver temperature", slider.contentDescription.toString())
        assertEquals(15, slider.progress)
        assertTrue(labels.containsAll(listOf("23.5°C", "16.0°C", "32.0°C")))

        slider.progress = 16
        assertTrue(views(panel).filterIsInstance<TextView>().any { it.text.toString() == "24.0°C" })
    }
}
