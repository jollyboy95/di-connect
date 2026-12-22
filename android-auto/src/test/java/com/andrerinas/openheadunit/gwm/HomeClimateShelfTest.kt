package com.andrerinas.openheadunit.gwm

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], application = Application::class)
class HomeClimateShelfTest {
    private val state = HomeClimateShelf.State(
        night = true, passengerTemp = 22f, driverTemp = 24.5f, passengerSeat = 0, driverSeat = 1,
        fan = 3, ac = true, auto = false, frontDemist = false, rearDemist = false,
        recirculation = HomeClimateShelf.Recirculation.FRESH,
    )

    private fun targets(state: HomeClimateShelf.State): Map<HomeClimateShelf.Action, RectF> {
        val bitmap = Bitmap.createBitmap(1280, 56, Bitmap.Config.ARGB_8888)
        val found = linkedMapOf<HomeClimateShelf.Action, RectF>()
        try {
            HomeClimateShelf(RuntimeEnvironment.getApplication()).draw(
                Canvas(bitmap), RectF(0f, 0f, 1280f, 56f), state,
            ) { rect, action -> assertEquals(null, found.put(action, RectF(rect))) }
        } finally {
            bitmap.recycle()
        }
        return found
    }

    @Test fun theRightHandDriveHomeShelfPreservesControlOrder() {
        val geometry = targets(state)
        val order = geometry.keys.sortedBy { geometry.getValue(it).centerX() }
        assertEquals(
            listOf(
                HomeClimateShelf.Action.PASSENGER_DOWN, HomeClimateShelf.Action.PASSENGER,
                HomeClimateShelf.Action.PASSENGER_UP, HomeClimateShelf.Action.PASSENGER_SEAT,
                HomeClimateShelf.Action.FAN_DOWN, HomeClimateShelf.Action.FAN, HomeClimateShelf.Action.FAN_UP,
                HomeClimateShelf.Action.AC, HomeClimateShelf.Action.RECIRCULATION,
                HomeClimateShelf.Action.AUTO, HomeClimateShelf.Action.DEMIST, HomeClimateShelf.Action.REAR,
                HomeClimateShelf.Action.DRIVER_SEAT, HomeClimateShelf.Action.DRIVER_DOWN,
                HomeClimateShelf.Action.DRIVER, HomeClimateShelf.Action.DRIVER_UP,
            ), order,
        )
        assertEquals(geometry, targets(state.copy(night = false)))
        val lhd = targets(state.copy(rightHandDrive = false))
        assertTrue(lhd.getValue(HomeClimateShelf.Action.DRIVER).centerX() <
            lhd.getValue(HomeClimateShelf.Action.PASSENGER).centerX())
    }

    @Test fun palettePreservesAllTargetsAndOpaqueContrast() {
        val shelf = HomeClimateShelf(RuntimeEnvironment.getApplication())
        val bitmap = Bitmap.createBitmap(1280, 56, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val geometry = targets(state)
        try {
            for (night in listOf(true, false)) for (green in listOf(false, true)) {
                val fill = if (green) 0xFF14783C.toInt() else 0xFF2645F6.toInt()
                val accent = if (!night) fill else if (green) 0xFF4ADE80.toInt() else 0xFF5CA4FF.toInt()
                val sample = state.copy(night = night, brandAccent = accent, brandFill = fill,
                    open = HomeClimateShelf.Action.FAN)
                assertEquals(HomeClimateShelf.Action.entries.toSet(), geometry.keys)
                assertEquals(geometry, targets(sample))
                assertEquals(targets(state.copy(rightHandDrive = false)), targets(sample.copy(rightHandDrive = false)))
                bitmap.eraseColor(0)
                shelf.draw(canvas, RectF(0f, 0f, 1280f, 56f), sample) { _, _ -> }
                val base = if (night) 0xFF050615.toInt() else 0xFFF6F7FB.toInt()
                assertEquals(base, bitmap.getPixel(640, 52))
                assertEquals(fill, bitmap.getPixel(640, 1))
                for (y in 0 until 56) for (x in 32 until 1248)
                    assertEquals(255, android.graphics.Color.alpha(bitmap.getPixel(x, y)))
                val panel = bitmap.getPixel(485, 12)
                val expectedPanel = when {
                    night && green -> 0xFF071A1C.toInt()
                    night -> 0xFF0A113D.toInt()
                    green -> 0xFFE1EBE9.toInt()
                    else -> 0xFFE3E6FA.toInt()
                }
                assertEquals(expectedPanel, panel)
                fun graphic(x: Int, y: Int, surface: Int) {
                    assertTrue("contrast at $x,$y night=$night green=$green",
                        ColorUtils.calculateContrast(bitmap.getPixel(x,y), surface) > 3.0)
                }
                assertEquals(accent, bitmap.getPixel(458, 35))
                graphic(458, 35, panel)
                graphic(560, 35, panel)
                graphic(298, 39, base)
                graphic(989, 39, panel)
                graphic(996, 39, panel)
                val text = if (night) 0xFFF2F7FF.toInt() else 0xFF162436.toInt()
                val quiet = if (night) 0xFFAFBFDA.toInt() else 0xFF30435B.toInt()
                for (ink in listOf(text, quiet)) for (surface in listOf(base, panel, bitmap.getPixel(60, 18)))
                    assertTrue(ColorUtils.calculateContrast(ink, surface) > 4.5)
            }
        } finally { bitmap.recycle() }
    }

    @Test fun absentReadingsDoNotRegisterVehicleActions() {
        val geometry = targets(state.copy(fan = null, driverSeat = null, recirculation = null))
        assertFalse(HomeClimateShelf.Action.DRIVER_SEAT in geometry)
        assertFalse(HomeClimateShelf.Action.RECIRCULATION in geometry)
        assertFalse(HomeClimateShelf.Action.FAN_UP in geometry)
        assertFalse(HomeClimateShelf.Action.FAN_DOWN in geometry)
        assertTrue(HomeClimateShelf.Action.PASSENGER_SEAT in geometry)
    }
}
