package com.andrerinas.openheadunit.gwm

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.os.Looper
import java.time.Duration
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [29], application = Application::class, manifest = Config.NONE)
class ClimateSliderPopoverTest {
    @Test fun dialogClosesWhenParkDataExpiresAndCannotReopenWithoutIt() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        val park = GwmVehicleData.Snapshot(0f, "P", null, null, null, 1_000L)
        var now = 1_050L
        var visible = true
        var proposals = 0
        val host = ClimateSliderPopover(activity, { park }, { now }, { visible })
        try {
            fun open() = host.show("Fan", ClimateSliderScale.FAN, 4f, ClimateStripReadout::fan) { proposals++ }
            val dialog = checkNotNull(open())
            assertTrue(dialog.isShowing)
            assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled)
            now = 1_751L
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(110))
            assertFalse(dialog.isShowing)
            assertNull(open())

            now = 1_500L
            val reopened = checkNotNull(open())
            visible = false
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(110))
            assertFalse(reopened.isShowing)
            assertNull(open())
            assertTrue(proposals == 0)
        } finally {
            host.close()
            controller.pause().stop().destroy()
        }
    }
}
