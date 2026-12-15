package com.andrerinas.openheadunit.gwm

import org.junit.Assert.*
import org.junit.Test

/** Ported from jollyboy95/d-play-gwm-h7 @ 1460810. */
class GwmVehicleDataTest {
    private val keys = GwmVehicleData.KEYS

    @Test fun valuesInKeyOrderAndKeyedRepliesBothParse() {
        val ordered = GwmVehicleData.pair(keys, arrayOf("62.5", "2", "4", "48", "390", "23.0"))
        val keyed = GwmVehicleData.pair(keys, keys.zip(arrayOf("62.5", "2", "4", "48", "390", "23.0"))
            .map { (k, v) -> "$k=$v" }.reversed().toTypedArray())
        assertEquals(ordered, keyed)
        val snapshot = GwmVehicleData.snapshotFrom(ordered, 1000L)
        assertEquals(62.5f, snapshot.speedKph!!, 0.01f)
        assertEquals("D4", snapshot.gear)
        assertEquals(48f, snapshot.fuelPercent!!, 0.01f)
        assertEquals(390f, snapshot.rangeKm!!, 0.01f)
        assertEquals(23f, snapshot.outsideTempC!!, 0.01f)
    }


    @Test fun odometerUsesValidFallbackWhenThePrimaryIsOutOfRange() {
        val values = mapOf(GwmVehicleData.TOTAL_ODOMETER to "2100000 km",
            GwmVehicleData.ODOMETER to "8175.2 km")
        assertEquals(8175.2f, GwmVehicleData.snapshotFrom(values, 0L).odometerKm!!, .01f)
    }

    @Test fun odometerDoesNotReplaceValidPrimaryOrInventZero() {
        val primary = GwmVehicleData.TOTAL_ODOMETER
        val fallback = GwmVehicleData.ODOMETER
        fun read(a: String, b: String? = null): Float? = GwmVehicleData.snapshotFrom(
            if (b == null) mapOf(primary to a) else mapOf(primary to a, fallback to b), 0L).odometerKm
        assertEquals(2000000f, read("2000000", "8175.2")!!, .01f)
        assertEquals(8175.2f, read("0", "8175.2")!!, .01f)
        assertEquals(0f, read("-1001", "0")!!, .01f)
        assertNull(read("0"))
        assertNull(read("2100000", "2500000"))
        assertNull(read("-1001", "-1001"))
    }

    @Test fun gearStatusFollowsTheH7Encoding() {
        assertEquals("N", GwmVehicleData.gearLabel(0, 3))
        assertEquals("D", GwmVehicleData.gearLabel(2, 0))
        assertEquals("P", GwmVehicleData.gearLabel(3, 2))
        assertEquals("R", GwmVehicleData.gearLabel(4, 1))
        assertEquals("M3", GwmVehicleData.gearLabel(5, 3))
        assertNull(GwmVehicleData.gearLabel(9, 1))
        assertNull(GwmVehicleData.gearLabel(null, null))
    }

    @Test fun unitsAndJunkAreToleratedButNonsenseIsDropped() {
        val values = mapOf(
            GwmVehicleData.SPEED to "61 km/h",
            GwmVehicleData.FUEL_PERCENT to "180",
            GwmVehicleData.RANGE_KM to "--",
            GwmVehicleData.OUTSIDE_TEMP to "-4.5",
        )
        val snapshot = GwmVehicleData.snapshotFrom(values, 0L)
        assertEquals(61f, snapshot.speedKph!!, 0.01f)
        assertNull(snapshot.fuelPercent)
        assertNull(snapshot.rangeKm)
        assertEquals(-4.5f, snapshot.outsideTempC!!, 0.01f)
        assertNull(snapshot.gear)
    }
}

class GwmVehicleDataOdometerTest {
    @Test fun totalOdometerWinsAndStaleSnapshotsAreNotFresh() {
        val snapshot = GwmVehicleData.snapshotFrom(mapOf(
            GwmVehicleData.TOTAL_ODOMETER to "12345.6",
            GwmVehicleData.ODOMETER to "99",
        ), 1_000L)
        assertEquals(12345.6f, snapshot.odometerKm!!, 0.01f)
        assertTrue(snapshot.fresh(1_000L + GwmVehicleData.STALE_MILLIS))
        assertFalse(snapshot.fresh(1_001L + GwmVehicleData.STALE_MILLIS))
    }

    @Test fun missingValuesStayMissing() {
        val snapshot = GwmVehicleData.snapshotFrom(emptyMap(), 0L)
        assertNull(snapshot.speedKph)
        assertNull(snapshot.fuelPercent)
        assertNull(snapshot.rangeKm)
        assertNull(snapshot.odometerKm)
    }
}
