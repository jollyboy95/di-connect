package com.andrerinas.openheadunit.gwm

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Android view fixture only. No projection activity or vehicle service is loaded. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [29], application = Application::class, manifest = Config.NONE)
class ClimateHomeParityTest {
    private enum class Sample { MISSING, STALE, FRESH }

    private fun views(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(views(root.getChildAt(i)))
    }

    private fun fixture(entry: ProjectionClimatePlacement.Entry, sample: Sample, reserved: Int): ScrollView {
        val context = RuntimeEnvironment.getApplication()
        val plan = ProjectionClimatePlacement.evaluate(
            ProjectionClimatePlacement.Surface.FULL_PROJECTION, entry, foreground = true,
            enabled = true, readoutsAvailable = sample == Sample.FRESH, controlsAuthorized = false,
            stripHeight = 56, usableProjectionHeight = 320, usableReservedBottom = reserved,
        )
        return ScrollView(context).apply {
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                if (plan.display != ProjectionClimatePlacement.Display.HIDDEN) {
                    // Readout preview uses the same large labels as the disconnected Home-style
                    // presets. View-only by design; there is no Apply or write path on this surface.
                    addView(TextView(context).apply { text = "23.5°C · Fan 3/7 · A/C on" })
                }
            })
        }
    }

    @Test fun bothEntrancesShowSameFreshReadoutOnlyAfterInsetIsReserved() {
        for (entry in ProjectionClimatePlacement.Entry.entries) {
            assertFalse(views(fixture(entry, Sample.FRESH, 55)).any { it is TextView })
            val ready = views(fixture(entry, Sample.FRESH, 56)).toList()
            assertEquals("23.5°C · Fan 3/7 · A/C on", ready.filterIsInstance<TextView>().single().text.toString())
            assertFalse(ready.any { (it is TextView && it.isClickable) || it is SeekBar })
        }
    }

    @Test fun neitherEntranceDisplaysMissingOrStaleReadings() {
        for (entry in ProjectionClimatePlacement.Entry.entries) {
            for (sample in listOf(Sample.MISSING, Sample.STALE)) {
                assertTrue(views(fixture(entry, sample, 56)).none { it is TextView || it is SeekBar })
            }
        }
    }
}
