package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MonoLineRenderTest {
    private val app = RuntimeEnvironment.getApplication()
    private val mono = ClusterThemes.builtIn.single { it.id == "mono-line" }
    private val now = SystemClock.elapsedRealtime()
    private val sample = GwmVehicleData.Snapshot(64f, "D", 72f, 480f, 22f, now, 35500f, 35f)
    private val route = ClusterTurnGuidance(3, 0, 350, "Harbour Road", arrivalText = "8:35")
    private val song = CarPlayNowPlaying(title = "Night Drive", artist = "Coastline",
        durationMillis = 200000L, elapsedMillis = 104000L)

    @Test fun shelfKeepsMapClearAndOnlyLiveValuesChange() {
        assertEquals(ThemeCategory.EVERYDAY, mono.category)
        assertTrue(mono.projectionWindow.full)
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        for (connection in ClusterConnection.entries) for (s in 1..2) {
            assertTrue(mono.availableFor(connection))
            val w = 960*s
            val h = 360*s
            val view = ThemedClusterView(app, mono, connection, preview = true,
                h7FuelDoorLeft = true, luxuryWallClockMillis = { 0L })
            view.layout(0, 0, w, h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cover = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
            fun draw(data: GwmVehicleData.Snapshot?, active: Boolean = true, bg: Int = Color.WHITE): IntArray {
                bitmap.eraseColor(bg)
                view.setSnapshot(data)
                view.setGuidance(if (active) route else null)
                view.setPreviewMusic(if (active) ClusterMusicState.Snapshot(song, cover) else ClusterMusicState.Snapshot())
                view.draw(Canvas(bitmap))
                return IntArray(w*h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
            }
            val empty = draw(null)
            assertArrayEquals(empty, draw(sample.copy(speedKph = Float.NaN, fuelPercent = -1f,
                rangeKm = 3001f, outsideTempC = Float.POSITIVE_INFINITY, odometerKm = -1f, batteryCurrentA = null)))
            val idle = draw(sample, false)
            val active = draw(sample)
            val high = draw(sample.copy(odometerKm = 1987654f))
            var odo = 0
            var turn = 0
            var media = 0
            for (i in active.indices) {
                val x = i % w / s
                val y = i / w / s
                if (active[i] != high[i]) {
                    assertTrue(x in 240..376 && y in 296..317)
                    odo++
                }
                if (active[i] != idle[i]) {
                    when {
                        x in 562..842 && y in 16..74 -> turn++
                        x in 720..898 && y in 268..313 -> media++
                        else -> fail("Unexpected navigation or music pixel at $x,$y")
                    }
                }
                if (x in 440..520 && y in 130..245 || x <= 65 && y in 253..279 ||
                    x >= 850 && y >= 315 || x in 420..554 && y <= 58 || x >= 900 && y in 269..320) {
                    if (active[i] != Color.WHITE) fail("Map covered at $x,$y")
                }
                if (x in 14..233 && y in 277..345 || x in 430..554 && y >= 318 ||
                    x in 715..807 && y >= 331) {
                    if (active[i] != empty[i]) fail("Live reading in stock zone $x,$y")
                }
            }
            assertTrue(odo > 60 && media > 500 && turn > 500)
            for (bg in listOf(Color.BLACK, Color.WHITE)) {
                draw(sample, bg = bg)
                File(output, "mono-line-$connection-$w-$bg.png").outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
            cover.recycle()
            bitmap.recycle()
        }
    }
}
