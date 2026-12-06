package com.andrerinas.openheadunit.gwm

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.andrerinas.openheadunit.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
// Same near-head-unit API as the existing Home screenshot suite. This fixture has no TLS or I/O.
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [29], application = Application::class, qualifiers = "en-rAU-w900dp-h480dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProjectionClimateStripTest {
    private val fake = mutableMapOf(
        ProjectionClimateControl.DRIVER.key to 24.5f,
        ProjectionClimateControl.PASSENGER.key to 22f,
        ProjectionClimateControl.FAN.key to 3f,
        ProjectionClimateControl.AC.key to 1f,
        ProjectionClimateControl.AUTO.key to 0f,
        ProjectionClimateControl.DEMIST.key to 0f,
        ProjectionClimateControl.REAR_DEMIST.key to 0f,
        ProjectionClimateControl.DRIVER_SEAT.key to 1f,
        ProjectionClimateControl.PASSENGER_SEAT.key to 0f,
    )
    private val writes = mutableListOf<Pair<ProjectionClimateControl, Int>>()
    private val collapseEvents = mutableListOf<Boolean>()

    private class Fixture(val root: FrameLayout, val strip: ProjectionClimateStrip, val w: Int, val h: Int) {
        fun layout(width: Int = w, height: Int = h) {
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, width, height)
        }
    }

    private fun mount(dark: Boolean, width: Int = 960, height: Int = 480): Fixture {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val sampleMap = object : View(activity) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.parseColor(if (dark) "#17283A" else "#E5EEF7"))
                p.color = Color.parseColor(if (dark) "#2C445C" else "#BED1E4")
                p.strokeWidth = 5f
                for (i in -3..12) {
                    val x = i * width / 10f
                    canvas.drawLine(x, height.toFloat(), x + width * .48f, 0f, p)
                    val y = i * height / 8f
                    canvas.drawLine(0f, y + height * .3f, width.toFloat(), y, p)
                }
                p.strokeWidth = 11f
                p.strokeCap = Paint.Cap.ROUND
                p.color = if (dark) 0xff80b9ff.toInt() else 0xff2368cc.toInt()
                canvas.drawLine(width * .14f, height * .69f, width * .42f, height * .45f, p)
                canvas.drawLine(width * .42f, height * .45f, width * .33f, height * .25f, p)
                canvas.drawLine(width * .33f, height * .25f, width * .54f, height * .11f, p)
                p.color = if (dark) Color.WHITE else 0xff162944.toInt()
                p.textSize = 17f
                canvas.drawText("ANDROID AUTO  /  SIMULATED READINGS", 26f, 37f, p)
                canvas.drawText("450 m  •  Harbour Esplanade", 26f, 68f, p)
            }
        }
        val strip = ProjectionClimateStrip(activity, false, dark, { control, step ->
            writes += control to step
            control.validTarget(fake[control.key], step)?.let { fake[control.key] = it }
        }, {}, { collapseEvents += it }, {})
        root.addView(sampleMap, FrameLayout.LayoutParams(-1, -1))
        root.addView(strip, FrameLayout.LayoutParams(-1, -1))
        activity.setContentView(root)
        val f = Fixture(root, strip, width, height)
        f.layout()
        shadowOf(Looper.getMainLooper()).idle()
        f.layout()
        strip.refresh(fake::get)
        return f
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
    }
    private fun Fixture.button(desc: String) = descendants(strip).first { it.contentDescription?.toString() == desc }
    private fun Fixture.description(resource: Int) = strip.context.getString(resource)
    private fun Fixture.press(resource: Int) { button(description(resource)).performClick(); layout() }
    private fun Fixture.temp(desc: String) = descendants(strip).filterIsInstance<TextView>()
        .first { it.contentDescription?.toString()?.startsWith(desc) == true }

    @Test fun driverStaysOnTheRightAndOpenCloseDoesNotSendCommands() {
        val f = mount(dark = false)
        val driver = f.temp("Driver,")
        val passenger = f.temp("Passenger,")
        assertTrue(driver.x > passenger.x)
        assertTrue(driver.width >= 48 && driver.height >= 48)
        driver.performClick()
        assertTrue(f.strip.hasOpenPanel)
        assertTrue(f.strip.dismissPanel())
        assertFalse(f.strip.dismissPanel())
        f.press(R.string.dc_aa_climate_collapse)
        assertTrue(f.strip.collapsed)
        assertEquals(1, (f.button(f.description(R.string.dc_aa_climate_restore)) as TextView).lineCount)
        f.press(R.string.dc_aa_climate_restore)
        assertFalse(f.strip.collapsed)
        assertEquals(listOf(true, false), collapseEvents)
        assertTrue(writes.isEmpty())
    }

    @Test fun sliderInitiatesNoCommandUntilReleaseAndCancellingDoesNotWrite() {
        val f = mount(dark = true)
        f.temp("Driver,").performClick()
        f.layout()
        val slider = descendants(f.strip).filterIsInstance<SeekBar>().single()
        fun gesture(action: Int, fraction: Float) {
            val e = MotionEvent.obtain(1, 1L + action, action, slider.width * fraction, slider.height / 2f, 0)
            try { slider.dispatchTouchEvent(e) } finally { e.recycle() }
        }
        gesture(MotionEvent.ACTION_DOWN, .2f)
        gesture(MotionEvent.ACTION_MOVE, .8f)
        assertTrue(writes.isEmpty())
        gesture(MotionEvent.ACTION_CANCEL, .8f)
        assertTrue(writes.isEmpty())
        gesture(MotionEvent.ACTION_DOWN, .2f)
        gesture(MotionEvent.ACTION_MOVE, .8f)
        gesture(MotionEvent.ACTION_UP, .8f)
        assertEquals(1, writes.size)
        assertEquals(ProjectionClimateControl.DRIVER, writes.single().first)
    }

    @Test fun separateSeatButtonsCycleOnlyTheirOwnSeatAndDisableMissingValues() {
        val f = mount(dark = false, width = 530, height = 330)
        val driver = f.temp("Driver seat ventilation,")
        val passenger = f.temp("Passenger seat ventilation,")
        assertTrue(driver.x > passenger.x)
        for (button in listOf(driver, passenger)) assertTrue(button.width >= 48 && button.height >= 48)
        assertTrue(driver.isSelected)
        assertFalse(passenger.isSelected)
        driver.performClick()
        passenger.performClick()
        assertFalse(f.strip.hasOpenPanel)
        assertEquals(listOf(ProjectionClimateControl.DRIVER_SEAT to 2, ProjectionClimateControl.PASSENGER_SEAT to 1), writes)
        fake.remove(ProjectionClimateControl.DRIVER_SEAT.key)
        f.strip.refresh(fake::get)
        assertFalse(driver.isEnabled)
        driver.performClick()
        assertEquals(2, writes.size)
    }

    @Test fun wideStepButtonsAdjustFanAndBothTemperaturesWithoutOpeningASlider() {
        val f = mount(dark = true)
        val expected = listOf(
            Triple("Increase Fan", ProjectionClimateControl.FAN, 4),
            Triple("Decrease Fan", ProjectionClimateControl.FAN, 3),
            Triple("Decrease Driver temperature", ProjectionClimateControl.DRIVER, 48),
            Triple("Increase Driver temperature", ProjectionClimateControl.DRIVER, 49),
            Triple("Increase Passenger temperature", ProjectionClimateControl.PASSENGER, 45),
            Triple("Decrease Passenger temperature", ProjectionClimateControl.PASSENGER, 44),
        )
        for ((label, control, step) in expected) {
            val button = f.button(label)
            assertTrue(button.width >= 48 && button.height >= 48)
            button.performClick()
            f.strip.refresh(fake::get)
            assertEquals(control to step, writes.last())
            assertFalse(f.strip.hasOpenPanel)
        }
        assertEquals(expected.size, writes.size)
        fake[ProjectionClimateControl.FAN.key] = ProjectionClimateControl.FAN.maximum.toFloat()
        fake.remove(ProjectionClimateControl.PASSENGER.key)
        f.strip.refresh(fake::get)
        for (label in listOf("Increase Fan", "Increase Passenger temperature", "Decrease Passenger temperature")) {
            val button = f.button(label)
            assertFalse(button.isEnabled)
            button.performClick()
        }
        assertEquals(expected.size, writes.size)
        f.temp("Fan,").performClick()
        assertTrue(f.strip.hasOpenPanel)
    }

    @Test fun changingWidthSwitchesControlDensityBeforeTheNextFrame() {
        val f = mount(dark = true)
        assertTrue(f.button("Increase Fan").width >= 48)
        f.layout(width = 530, height = 330)
        assertFalse(descendants(f.strip).any { it.contentDescription == "Increase Fan" })
        assertTrue(f.temp("Driver seat ventilation,").width >= 48)
        f.layout(width = 460, height = 330)
        assertFalse(descendants(f.strip).any { it.contentDescription?.startsWith("Driver seat ventilation,") == true })
        f.layout()
        assertTrue(f.button("Increase Fan").width >= 48)
        assertTrue(writes.isEmpty())
    }

    @Test fun narrowMoreKeepsSeparateSeatsAndDisablesUnavailableControls() {
        fake.remove(ProjectionClimateControl.DEMIST.key)
        val f = mount(dark = true, width = 460, height = 330)
        f.press(R.string.dc_aa_climate_more)
        val panel = descendants(f.strip).filterIsInstance<ScrollView>().single()
        assertTrue(panel.top >= 80)
        val demist = f.temp("Front demist,")
        assertFalse(demist.isEnabled)
        f.temp("Driver seat ventilation,").performClick()
        f.temp("Passenger seat ventilation,").performClick()
        assertEquals(listOf(ProjectionClimateControl.DRIVER_SEAT to 2, ProjectionClimateControl.PASSENGER_SEAT to 1), writes)
        f.strip.dismissPanel()
        f.temp("Driver,").performClick()
        assertTrue(f.strip.hasOpenPanel)
    }

    private fun Fixture.snapshot(file: String) {
        val output = File("build/outputs/haval-climate-screenshots", "$file.png")
        check(output.parentFile.mkdirs() || output.parentFile.isDirectory)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        output.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }

    @Test fun captureLightAndDarkSimulatedPresentation() {
        val light = mount(dark = false)
        light.temp("Driver,").performClick()
        light.layout()
        light.snapshot("01-wide-light-driver-temperature")
        light.press(R.string.dc_aa_climate_collapse)
        light.snapshot("04-wide-light-collapsed")
        val dark = mount(dark = true)
        dark.temp("Fan,").performClick()
        dark.layout()
        dark.snapshot("02-wide-dark-fan")
        val compact = mount(dark = true, width = 530, height = 330)
        compact.press(R.string.dc_aa_climate_more)
        compact.snapshot("03-compact-dark-additional-controls")
        assertTrue(compact.strip.dismissPanel())
        compact.snapshot("05-compact-dark-seat-ventilation")
        assertTrue(writes.isEmpty())
    }
}
