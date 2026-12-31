package com.shilapi.xcertplay

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.andrerinas.openheadunit.DiConnectViews
import com.andrerinas.openheadunit.gwm.GwmClimateBar
import com.andrerinas.openheadunit.gwm.HomeClimateShelf
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class, qualifiers = "en-rAU-w1280dp-h720dp-land-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ExactHomeClimateParityTest {
    @Test fun climatePanelsWaitForIdleAndRetireWithTheirView() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        fun waitMs(ms: Long) = main.idleFor(ms, java.util.concurrent.TimeUnit.MILLISECONDS)
        for (overlay in listOf(false, true)) {
            val writes = mutableListOf<Pair<String, Float>>()
            val view = HomeDashboardView(app, climateOnly = overlay, climateOutput = { writes.addAll(it) })
            val image = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
            fun touch(action: Int, x: Float = 489f) {
                val event = MotionEvent.obtain(0, 1, action, x, 554f, 0)
                try { view.dispatchTouchEvent(event) } finally { event.recycle() }
            }
            try {
                view.layout(0, 0, 1280, 720)
                view.fan = 3
                view.airflowKey = null
                view.popover = HomeDashboardView.Popover.FAN
                view.draw(Canvas(image))
                touch(MotionEvent.ACTION_DOWN)
                touch(MotionEvent.ACTION_UP)
                assertEquals(4, view.fan)
                waitMs(2500)
                assertTrue(view.climatePanelOpen)
                touch(MotionEvent.ACTION_DOWN, 569f)
                touch(MotionEvent.ACTION_UP, 569f)
                assertEquals(5, view.fan)
                waitMs(2999)
                assertTrue(view.climatePanelOpen)
                val count = writes.size
                waitMs(1)
                assertFalse(view.climatePanelOpen)
                assertEquals(count, writes.size)

                view.popover = HomeDashboardView.Popover.FAN
                view.draw(Canvas(image))
                touch(MotionEvent.ACTION_DOWN)
                waitMs(3500)
                touch(MotionEvent.ACTION_MOVE, 649f)
                assertTrue(view.climatePanelOpen)
                touch(MotionEvent.ACTION_UP, 649f)
                assertEquals(6, view.fan)
                waitMs(2000)
                assertTrue(view.dismissClimatePanel())
                view.popover = HomeDashboardView.Popover.DRIVER_TEMP
                waitMs(1000)
                assertTrue(view.climatePanelOpen)
                waitMs(2000)
                assertFalse(view.climatePanelOpen)
                view.popover = HomeDashboardView.Popover.PASSENGER_TEMP
                touch(MotionEvent.ACTION_DOWN)
                touch(MotionEvent.ACTION_CANCEL)
                waitMs(3000)
                assertFalse(view.climatePanelOpen)
                view.popover = HomeDashboardView.Popover.FAN
                view.stop()
                assertFalse(view.climatePanelOpen)
                view.popover = HomeDashboardView.Popover.SETTINGS
                waitMs(3500)
                assertEquals(HomeDashboardView.Popover.SETTINGS, view.popover)
            } finally {
                view.stop()
                image.recycle()
            }
        }
    }

    private fun HomeDashboardView.sample(dark: Boolean) {
        night = dark
        rightHandDrive = true
        driverTemp = 24.5f
        passengerTemp = 21f
        fan = 4
        driverSeat = 3
        passengerSeat = 1
        ac = true
        auto = false
        recirculation = HomeRecirculation.RECIRCULATE
        frontDemist = false
        rearDemist = true
    }

    @Test fun sameMountedHomeBarInDay() = compare(false, 1280, 720, "light")
    @Test fun sameMountedHomeBarAtNight() = compare(true, 1280, 720, "dark")
    @Test fun sameMountedHomeBarOnCompactScreen() = compare(true, 960, 540, "compact")

    @Test fun h7Day() = compare(false, 1920, 1080, "h7-day")
    @Test fun h7Night() = compare(true, 1920, 1080, "h7-night")
    @Test fun h7GreenDay() = compare(false, 1920, 1080, "h7-green-day", 6)
    @Test fun h7GreenNight() = compare(true, 1920, 1080, "h7-green-night", 6)
    @Test fun greenControls() = compare(false, 1280, 720, "green-controls", 6)

    private fun compare(dark: Boolean, width: Int, height: Int, label: String, accent: Int = 0) {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        val previousAccent = DiConnectAccent.index(activity)
        val originalFactory = DiConnectViews.projectionHomeClimate
        val preferences = activity.getSharedPreferences("xcertplay_airplay", Context.MODE_PRIVATE)
        val forced = preferences.getBoolean("gwm_forced", false)
        val enabled = GwmClimateBar.enabled(activity)
        val writes = mutableListOf<Pair<String, Float>>()
        lateinit var mounted: HomeDashboardView
        val home = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val projection = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pair = Bitmap.createBitmap(width * 2, height, Bitmap.Config.ARGB_8888)
        try {
            DiConnectAccent.save(activity, accent)
            preferences.edit().putBoolean("gwm_forced", true).apply()
            GwmClimateBar.setEnabled(activity, true)
            DiConnectViews.projectionHomeClimate = { context ->
                DiConnectPlayViews.createProjectionHomeClimate(context) { writes.addAll(it) }.also {
                    mounted = it.view as HomeDashboardView
                }
            }
            val root = activity.window.decorView
            GwmClimateBar.showProjection(activity) {}
            assertTrue(mounted.parent === root)
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, width, height)
            mounted.sample(dark)
            val original = HomeDashboardView(activity)
            original.sample(dark)
            original.layout(0, 0, width, height)
            original.draw(Canvas(home))
            Canvas(projection).apply {
                drawColor(if (dark) Color.rgb(32, 48, 63) else Color.rgb(227, 235, 239))
                mounted.draw(this)
            }
            val scale = width / 1280f
            val left = (32 * scale).toInt()
            val top = (664 * scale).toInt()
            val count = width - 2 * left
            val rows = height - top
            if (width >= 1280) {
                val expectedFill = if (accent == 0) 0xFF2645F6.toInt() else 0xFF14783C.toInt()
                assertEquals(expectedFill, projection.getPixel(width / 2, top + 1))
            }
            val originals = IntArray(count * rows)
            val replacements = IntArray(originals.size)
            home.getPixels(originals, 0, count, left, top, count, rows)
            projection.getPixels(replacements, 0, count, left, top, count, rows)
            assertTrue("Opaque parts of the same installed component must be pixel-identical",
                originals.contentEquals(replacements))
            assertEquals(rows, GwmClimateBar.visibleProjectionContentBottomInset(activity, height, 0))
            Canvas(pair).apply {
                drawBitmap(home, 0f, 0f, null)
                drawBitmap(projection, width.toFloat(), 0f, null)
            }
            val file = File("build/reports/di-connect-home/exact-home-climate-$label.png")
            val outputDirectory = checkNotNull(file.parentFile)
            check(outputDirectory.mkdirs() || outputDirectory.isDirectory)
            file.outputStream().use { assertTrue(pair.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            val down = MotionEvent.obtain(0, 1, MotionEvent.ACTION_DOWN, 640f * scale, 300f * scale, 0)
            try { assertFalse(mounted.dispatchTouchEvent(down)) } finally { down.recycle() }
            if (label == "light" || label == "green-controls") checkControls(activity, mounted, projection, writes)
            if (width == 1280 && accent == 0) compareReferencePopovers(original, mounted, dark, home, projection, pair)
            if (label == "green-controls") {
                mounted.popover = HomeDashboardView.Popover.FAN
                assertTrue(mounted.isAttachedToWindow)
                (mounted.parent as android.view.ViewGroup).removeView(mounted)
                assertFalse(mounted.climatePanelOpen)
            }
            GwmClimateBar.hideProjection(activity)
            assertNull(mounted.parent)
            assertEquals(0, GwmClimateBar.visibleProjectionContentBottomInset(activity, height, 0))
        } finally {
            GwmClimateBar.hideProjection(activity)
            DiConnectAccent.save(activity, previousAccent)
            DiConnectViews.projectionHomeClimate = originalFactory
            preferences.edit().putBoolean("gwm_forced", forced).apply()
            GwmClimateBar.setEnabled(activity, enabled)
            controller.pause().stop().destroy()
            home.recycle()
            projection.recycle()
            pair.recycle()
        }
    }

    /** Synthetic replies recreate the three panels photographed on the H7, not a vehicle write. */
    private fun compareReferencePopovers(
        homeView: HomeDashboardView,
        projectionView: HomeDashboardView,
        dark: Boolean,
        home: Bitmap,
        projection: Bitmap,
        pair: Bitmap,
    ) {
        val panels = listOf(
            Triple(HomeDashboardView.Popover.PASSENGER_TEMP, "passenger-sync", RectF(50f, 452f, 510f, 560f)),
            Triple(HomeDashboardView.Popover.DRIVER_TEMP, "driver-sync", RectF(770f, 452f, 1230f, 560f)),
            Triple(HomeDashboardView.Popover.FAN, "fan-airflow", RectF(239f, 370f, 739f, 560f)),
        )
        for ((page, label, bounds) in panels) {
            for (view in listOf(homeView, projectionView)) {
                view.sample(dark)
                view.driverTemp = 16f
                view.passengerTemp = 16f
                view.sync = true
                view.eco = true
                view.fan = 2
                // A fixture-only reply displays the existing airflow row without claiming a real key.
                view.airflowKey = "simulated-airflow"
                view.airflow = 1
                view.popover = page
            }
            home.eraseColor(Color.TRANSPARENT)
            homeView.draw(Canvas(home))
            projection.eraseColor(if (dark) Color.rgb(32, 48, 63) else Color.rgb(227, 235, 239))
            projectionView.draw(Canvas(projection))
            val x = bounds.left.toInt()
            val y = bounds.top.toInt()
            val w = bounds.width().toInt()
            val h = bounds.height().toInt()
            val original = IntArray(w * h)
            val mounted = IntArray(w * h)
            home.getPixels(original, 0, w, x, y, w, h)
            projection.getPixels(mounted, 0, w, x, y, w, h)
            assertTrue("$label must match the opaque part of the Home popover", original.contentEquals(mounted))
            Canvas(pair).apply {
                drawBitmap(home, 0f, 0f, null)
                drawBitmap(projection, home.width.toFloat(), 0f, null)
            }
            val theme = if (dark) "dark" else "light"
            val capture = File("build/reports/di-connect-home/exact-home-climate-$label-$theme.png")
            capture.outputStream().use { assertTrue(pair.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }
    }

    private fun checkControls(activity: Activity, view: HomeDashboardView, bitmap: Bitmap,
        writes: MutableList<Pair<String, Float>>) {
        val bar = GwmClimateBar
        val hits = mutableMapOf<HomeClimateShelf.Action, RectF>()
        val canvas = Canvas(bitmap)
        HomeClimateShelf(activity).draw(canvas, RectF(0f, 664f, 1280f, 720f),
            HomeClimateShelf.State(false, passengerTemp = 21f, driverTemp = 24.5f,
                passengerSeat = 1, driverSeat = 3, fan = 4, ac = true,
                recirculation = HomeClimateShelf.Recirculation.RECIRCULATE,
                auto = false, frontDemist = false, rearDemist = true)) { bounds, action -> hits[action] = bounds }
        assertEquals(HomeClimateShelf.Action.entries.toSet(), hits.keys)
        assertTrue(hits.getValue(HomeClimateShelf.Action.DRIVER).left >
            hits.getValue(HomeClimateShelf.Action.PASSENGER).right)
        val expected = mapOf(
            HomeClimateShelf.Action.DRIVER_UP to (bar.DRIVER_TEMP to 25f),
            HomeClimateShelf.Action.DRIVER_DOWN to (bar.DRIVER_TEMP to 24f),
            HomeClimateShelf.Action.PASSENGER_UP to (bar.PASS_TEMP to 21.5f),
            HomeClimateShelf.Action.PASSENGER_DOWN to (bar.PASS_TEMP to 20.5f),
            HomeClimateShelf.Action.DRIVER_SEAT to (bar.DRIVER_VENT to 0f),
            HomeClimateShelf.Action.PASSENGER_SEAT to (bar.PASS_VENT to 2f),
            HomeClimateShelf.Action.FAN_UP to (bar.FAN to 5f),
            HomeClimateShelf.Action.FAN_DOWN to (bar.FAN to 3f),
            HomeClimateShelf.Action.AC to (bar.AC to 0f),
            HomeClimateShelf.Action.RECIRCULATION to (HomeFactoryTargets.CLIMATE_CYCLE_MODE to 1f),
            HomeClimateShelf.Action.AUTO to ("car.hvac.auto_enable" to 1f),
            HomeClimateShelf.Action.DEMIST to ("car.hvac.front_defrost_enable" to 1f),
            HomeClimateShelf.Action.REAR to ("car.hvac.rear_defrost_enable" to 0f),
        )
        fun tap(x: Float, y: Float) {
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(0, 1, action, x, y, 0)
                try { assertTrue(view.dispatchTouchEvent(event)) } finally { event.recycle() }
            }
        }
        val popovers = mapOf(HomeClimateShelf.Action.DRIVER to HomeDashboardView.Popover.DRIVER_TEMP,
            HomeClimateShelf.Action.PASSENGER to HomeDashboardView.Popover.PASSENGER_TEMP,
            HomeClimateShelf.Action.FAN to HomeDashboardView.Popover.FAN)
        // Use a synthetic reply from the existing Home allow-list, with an injected output only.
        val testAirflowKey = HomeAirflow.CANDIDATES.first()
        view.sample(false)
        view.airflowKey = testAirflowKey
        view.airflow = 1
        view.popover = HomeDashboardView.Popover.FAN
        for (mode in 0..3) {
            view.draw(canvas)
            writes.clear()
            // Centre of each existing airflow chip. All four must remain tappable over projection.
            tap(333f + 128f * mode, 538f)
            assertEquals(listOf(testAirflowKey to mode.toFloat()), writes)
            assertEquals(mode, view.airflow)
        }
        assertTrue(bar.dismissProjectionPanel(activity))
        view.airflowKey = null
        view.airflow = null

        hits.forEach { (action, bounds) ->
            view.sample(false)
            view.draw(canvas)
            writes.clear()
            tap(bounds.centerX(), bounds.centerY())
            if (action in popovers) {
                assertTrue(writes.isEmpty())
                assertEquals(popovers[action], view.popover)
                assertTrue(bar.hasProjectionPanel(activity))
                view.draw(canvas)
                val (x, key, minimum) = when (action) {
                    HomeClimateShelf.Action.DRIVER -> Triple(780f, bar.DRIVER_TEMP, 16f)
                    HomeClimateShelf.Action.PASSENGER -> Triple(60f, bar.PASS_TEMP, 16f)
                    else -> Triple(249f, bar.FAN, 1f)
                }
                tap(x, 554f)
                assertEquals(key to minimum, writes.last())
                assertTrue(bar.dismissProjectionPanel(activity))
                assertFalse(bar.hasProjectionPanel(activity))
            } else {
                assertEquals(action.name, listOf(expected.getValue(action)), writes)
            }
        }

        // Exercise the mounted projection entry point with the existing injected HVAC sink.
        val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        fun waitMs(ms: Long) = main.idleFor(ms, java.util.concurrent.TimeUnit.MILLISECONDS)
        fun openDriver() {
            view.draw(canvas)
            val driver = hits.getValue(HomeClimateShelf.Action.DRIVER)
            tap(driver.centerX(), driver.centerY())
            assertEquals(HomeDashboardView.Popover.DRIVER_TEMP, view.popover)
            view.draw(canvas)
        }
        view.sample(false)
        openDriver()
        tap(780f, 554f)
        assertEquals(bar.DRIVER_TEMP to 16f, writes.last())
        waitMs(2000)
        assertTrue(bar.dismissProjectionPanel(activity))
        openDriver()
        tap(1000f, 554f)
        assertEquals(bar.DRIVER_TEMP to 24f, writes.last())
        val count = writes.size
        waitMs(2999)
        assertTrue(bar.hasProjectionPanel(activity))
        waitMs(1)
        assertFalse(bar.hasProjectionPanel(activity))
        assertEquals(count, writes.size)
    }
}
