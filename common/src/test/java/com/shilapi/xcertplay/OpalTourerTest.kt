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
class OpalTourerTest {
    @Test fun originalIdUsesFullMapAndKeepsLiveDataClearOfStockZones() {
        val context = RuntimeEnvironment.getApplication()
        val theme = ClusterThemes.builtIn.single { it.id == "opal-tourer" }
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertTrue(theme.projectionWindow.full)
        assertFalse(theme.copy(id = "pack-opal").projectionWindow.full)
        val view = ThemedClusterView(context, theme, ClusterConnection.ANDROID_AUTO,
            preview = true, h7FuelDoorLeft = true, luxuryWallClockMillis = { 1_800_000_000_000L })
        view.setMapWindow(theme.projectionWindow)
        val normal = GwmVehicleData.Snapshot(64f, "D", 72f, 480f, 22f, SystemClock.elapsedRealtime(), 35500f)
        val bad = normal.copy(speedKph = Float.NaN, fuelPercent = -1f, rangeKm = Float.POSITIVE_INFINITY,
            outsideTempC = 100f, odometerKm = 2_000_001f)
        val road = "Pacific Highway ".repeat(8)
        val turn = ClusterTurnGuidance(3, 0, 400, road, 1_800_001_800L, 1800, 23000)
        val song = ClusterMusicState.Snapshot(CarPlayNowPlaying(title = road, artist = road,
            durationMillis = 120000L, elapsedMillis = 60000L),
            Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) })
        for (s in 1..2) for (bg in listOf(Color.BLACK, Color.WHITE)) {
            val w = 960*s
            val h = 360*s
            view.layout(0, 0, w, h)
            val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            fun frame(data: GwmVehicleData.Snapshot?, active: Boolean = false): IntArray {
                image.eraseColor(bg)
                view.setSnapshot(data)
                view.setGuidance(if (active) turn else null)
                view.setPreviewMusic(if (active) song else ClusterMusicState.Snapshot())
                view.draw(Canvas(image))
                return IntArray(w*h).also { image.getPixels(it, 0, w, 0, 0, w, h) }
            }
            val blank = frame(null)
            assertArrayEquals(blank, frame(bad))
            val zero = frame(normal.copy(fuelPercent = 0f))
            val full = frame(normal.copy(fuelPercent = 100f))
            val active = frame(normal, true)
            // A 72% tank starts at y=134. The same grain stays fixed below the level.
            val shades = mutableSetOf<Int>()
            for (y in 100*s until 234*s) {
                val i = y*w + 909*s
                assertEquals(blank[i], zero[i])
                assertNotEquals(zero[i], full[i])
                assertEquals(if (y < 134*s) zero[i] else full[i], active[i])
                shades.add(full[i])
            }
            assertTrue("Missing opal grain", shades.size > 16)
            // Sample only the silver lip. The dial rim crosses x=237 below it.
            for (y in 11*s until 18*s) {
                val i = y*w + 237*s
                assertTrue("Hard rail edge", kotlin.math.abs(Color.red(active[i]) - Color.red(active[i - 1])) < 12)
            }
            assertEquals(Color.MAGENTA, active[120*s*w + 778*s])
            assertArrayEquals(blank, frame(null))
            for (i in active.indices) {
                val x = i % w / s
                val y = i / w / s
                if (x in 440..520 && y in 130..245 || x <= 65 && y in 253..279 ||
                    x >= 850 && y >= 315 || x >= 900 && y in 269..320) {
                    if (active[i] != bg || blank[i] != bg) fail("Covered map or sensor $x,$y")
                }
                if (x in 14..233 && y in 277..345 || x in 430..554 && y >= 318 ||
                    x in 715..807 && y >= 331 || x in 420..554 && y <= 58) {
                    if (active[i] != blank[i]) fail("Live content in stock area $x,$y")
                }
            }
            for ((x, y) in listOf(480 to 82, 485 to 295, 909 to 207)) {
                assertNotEquals(blank[y*s*w + x*s], active[y*s*w + x*s])
            }
            val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
            frame(normal, true)
            File(output, "opal-$w-$bg.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            image.recycle()
        }
    }
}
