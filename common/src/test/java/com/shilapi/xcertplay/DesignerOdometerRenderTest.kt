package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignerOdometerRenderTest {
    @Test fun louisVuittonStylesDrawRealMileageOnlyInTheReservedPanel() {
        val app = RuntimeEnvironment.getApplication()
        val slots = mapOf(
            ClusterThemes.CHROMATIC_NOIR to intArrayOf(44, 252, 150, 268),
            ClusterThemes.NOIR_HORIZON to intArrayOf(83, 251, 172, 267),
            ClusterThemes.PLATINUM_HORIZON to intArrayOf(574, 216, 673, 232),
        )
        for ((id, slot) in slots) {
            val theme = requireNotNull(ClusterThemes.byId(id))
            for (scale in 1..2) {
                val w = 960 * scale
                val h = 360 * scale
                for (connection in ClusterConnection.entries.filter(theme::availableFor)) {
                    // Only mileage changes between these renders, not time.
                    val view = ThemedClusterView(app, theme, connection, luxuryWallClockMillis = { 1_800_000_000_000L })
                    view.setMapWindow(theme.projectionWindow)
                    view.layout(0, 0, w, h)
                    view.setGuidance(ClusterTurnGuidance(3, 0, 400, "Pacific Hwy",
                        arrivalText = "10:31 AM"))
                    fun render(km: Float?) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                        view.setSnapshot(GwmVehicleData.Snapshot(54f, "D", 78f, 590f, 22f,
                            SystemClock.elapsedRealtime(), odometerKm = km))
                        val canvas = Canvas(this)
                        canvas.drawColor(Color.rgb(29, 83, 127))
                        view.draw(canvas)
                    }
                    val none = render(null)
                    val present = render(48_273f)
                    val changed = render(51_764f)
                    val invalid = render(Float.NaN)
                    val absent = IntArray(w * h)
                    val live = IntArray(w * h)
                    val updated = IntArray(w * h)
                    try {
                        assertTrue("Missing and invalid mileage must look the same for $id", none.sameAs(invalid))
                        none.getPixels(absent, 0, w, 0, 0, w, h)
                        present.getPixels(live, 0, w, 0, 0, w, h)
                        changed.getPixels(updated, 0, w, 0, 0, w, h)
                        var drawn = 0
                        var liveUpdates = 0
                        for (y in 0 until h) for (x in 0 until w) {
                            val i = y * w + x
                            if (absent[i] == live[i] && live[i] == updated[i]) continue
                            assertTrue("$id $connection @ $w changed outside ODO panel $x,$y",
                                x in slot[0]*scale until slot[2]*scale && y in slot[1]*scale until slot[3]*scale)
                            if (absent[i] != live[i]) drawn++
                            if (live[i] != updated[i]) liveUpdates++
                        }
                        assertTrue("$id $connection @ $w shows readable odometer ink", drawn >= 28 * scale * scale)
                        assertTrue("$id $connection @ $w responds to fresh vehicle mileage", liveUpdates > 0)
                        assertEquals("Map, artwork, ETA and navigation never change with mileage", absent[w/2], live[w/2])
                    } finally {
                        listOf(none, present, changed, invalid).forEach(Bitmap::recycle)
                    }
                }
            }
        }
    }
}
