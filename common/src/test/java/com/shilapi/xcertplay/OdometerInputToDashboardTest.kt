package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.shilapi.xcertplay.media.CarPlayNowPlaying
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
class OdometerInputToDashboardTest {
    @Test fun recoveredOdometerRendersLikeTheSameValidPrimaryReading() {
        val theme = requireNotNull(ClusterThemes.byId("command"))
        assertEquals(ClusterTheme.Layout.SIDEBAR, theme.layout)
        val app = RuntimeEnvironment.getApplication()
        val base = mapOf(
            GwmVehicleData.SPEED to "42", GwmVehicleData.FUEL_PERCENT to "56",
            GwmVehicleData.RANGE_KM to "520", GwmVehicleData.OUTSIDE_TEMP to "19",
        )
        val now = SystemClock.elapsedRealtime()
        fun input(primary: String, fallback: String) = GwmVehicleData.snapshotFrom(base + mapOf(
            GwmVehicleData.TOTAL_ODOMETER to primary, GwmVehicleData.ODOMETER to fallback,
        ), now)
        val lost = input("2100000 km", "-1001")
        val recovered = input("2100000 km", "8175.2 km")
        val valid = input("8175.2 km", "10150 km")
        for ((w, h) in listOf(1920 to 720, 960 to 360)) {
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val view = ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO, preview = true).apply {
                layout(0, 0, w, h)
                setMapWindow(theme.projectionWindow)
            }
            fun render(snapshot: GwmVehicleData.Snapshot): IntArray {
                bitmap.eraseColor(Color.rgb(29, 55, 64))
                view.setSnapshot(snapshot)
                view.draw(Canvas(bitmap))
                return IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
            }
            try {
                for (on in listOf(false, true)) {
                    view.setPreviewMusic(if (on) ClusterMusicState.Snapshot(CarPlayNowPlaying(
                        title = "Fixture music", artist = "Fixture artist", playing = true,
                    ), null) else ClusterMusicState.Snapshot())
                    val blank = render(lost)
                    val actual = render(recovered)
                    val expected = render(valid)
                    assertTrue("Recovery must draw the same screen as a valid total (size=$w music=$on)",
                        actual.contentEquals(expected))
                    val changed = actual.indices.filter { actual[it] != blank[it] }
                    assertTrue("The real alternate reading must visibly replace the blank", changed.size > 25)
                    assertTrue("Only the Sidebar odometer slot may change", changed.all {
                        it % w < .205f * w && it / w >= .65f * h && it / w < .71f * h
                    })
                }
            } finally {
                bitmap.recycle()
            }
        }
    }
}
