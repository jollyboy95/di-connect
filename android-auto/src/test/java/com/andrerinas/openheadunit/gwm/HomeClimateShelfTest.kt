package com.andrerinas.openheadunit.gwm

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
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

    @Test fun absentReadingsDoNotRegisterVehicleActions() {
        val geometry = targets(state.copy(fan = null, driverSeat = null, recirculation = null))
        assertFalse(HomeClimateShelf.Action.DRIVER_SEAT in geometry)
        assertFalse(HomeClimateShelf.Action.RECIRCULATION in geometry)
        assertFalse(HomeClimateShelf.Action.FAN_UP in geometry)
        assertFalse(HomeClimateShelf.Action.FAN_DOWN in geometry)
        assertTrue(HomeClimateShelf.Action.PASSENGER_SEAT in geometry)
    }
}
