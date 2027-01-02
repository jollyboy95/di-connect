package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.View
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaterialMotionTest {
    private val aa = ClusterConnection.ANDROID_AUTO
    private val cp = ClusterConnection.CARPLAY
    private val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.MATERIAL_MOTION))

    @Test fun builtInOnlyKeepsTheSameProfileAndRequiresFullMap() {
        val app = RuntimeEnvironment.getApplication()
        assertTrue(theme.availableFor(aa))
        assertFalse(theme.availableFor(cp))
        assertEquals(ThemeCategory.CONCEPT, theme.category)
        assertEquals(ClusterTheme.MATERIAL_MOTION_WINDOW, theme.copy(id = "pack-motion").projectionWindow)
        ClusterThemeStore.select(app, aa, theme.id)
        assertEquals(theme.id, ClusterThemeStore.selected(app, aa).id)
        val frame = ClusterThemeFrame(app, aa)
        frame.setMapWindow(ClusterTheme.MATERIAL_MOTION_WINDOW)
        fun exact(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
        frame.measure(exact(960), exact(360))
        frame.layout(0, 0, 960, 360)
        val image = Bitmap.createBitmap(960, 360, Bitmap.Config.ARGB_8888)
        val blank = image.copy(Bitmap.Config.ARGB_8888, false)
        frame.draw(Canvas(image))
        assertTrue(image.sameAs(blank))
        frame.setMapWindow(theme.projectionWindow)
        frame.draw(Canvas(image))
        assertFalse(image.sameAs(blank))
        blank.recycle()
        image.recycle()
    }

    @Test fun onlyKnownH7WithValidFuelGetsTheLeftMarker() {
        val app = RuntimeEnvironment.getApplication()
        run {
            val image = Bitmap.createBitmap(960, 360, Bitmap.Config.ARGB_8888)
            val x = 86
            val y = 212
            val views = listOf(true, false).map { known ->
                ThemedClusterView(app, theme, aa, preview = true, h7FuelDoorLeft = known,
                    luxuryWallClockMillis = { 0L }).apply { layout(0, 0, 960, 360) }
            }
            for (level in listOf(null, -1f, Float.NaN, 101f, 0f, 100f)) {
                val rows = views.map { view ->
                    view.setSnapshot(GwmVehicleData.Snapshot(30f, "D", level, 180f, 18f, SystemClock.elapsedRealtime()))
                    image.eraseColor(Color.BLACK)
                    view.draw(Canvas(image))
                    IntArray(9 * 15).also { image.getPixels(it, 0, 9, x - 9, y, 9, 15) }
                }
                assertEquals(level != null && level in 0f..100f, !rows[0].contentEquals(rows[1]))
            }
            image.recycle()
        }
    }

    @Test fun fullMapLiveReadoutsAndClearances() {
        val context = RuntimeEnvironment.getApplication()
        val normal = GwmVehicleData.Snapshot(64f, "D", 72f, 480f, 22f, SystemClock.elapsedRealtime(), 1987654f)
        val bad = normal.copy(speedKph = Float.NaN, fuelPercent = -1f, rangeKm = Float.POSITIVE_INFINITY,
            outsideTempC = 100f, odometerKm = 2_000_001f)
        val road = "Pacific Highway ".repeat(8)
        val turn = ClusterTurnGuidance(3, 0, 400, road, 1_800_001_800L, 1800, 23000)
        val song = ClusterMusicState.Snapshot(CarPlayNowPlaying(title = road, artist = road,
            durationMillis = 120000L, elapsedMillis = 60000L),
            Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) })
        run {
            val connection = aa
            assertTrue(theme.projectionWindow.full)
            val view = ThemedClusterView(context, theme, connection, preview = true,
                h7FuelDoorLeft = true, luxuryWallClockMillis = { 0L })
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
                val active = frame(normal, true)
                assertEquals(Color.MAGENTA, active[125*s*w + 805*s])
                for (i in active.indices) {
                    val x = i % w / s
                    val y = i / w / s
                    if (x in 440..520 && y in 130..245 || x <= 65 && y in 253..279 ||
                        x >= 850 && y >= 315 || x >= 900 && y in 269..320) {
                        if (active[i] != bg || blank[i] != bg) fail("Covered map or sensor $x,$y")
                    }
                    if (x in 14..233 && y in 277..345 || x in 430..554 && y >= 318 ||
                        x in 715..807 && y >= 331 || x in 420..554 && y <= 58 ||
                        x in 14..59 && y in 146..227) {
                        if (active[i] != blank[i]) fail("Live content in stock area $x,$y")
                    }
                }
                for ((x,y) in listOf(100 to 155, 78 to 240, 242 to 325, 750 to 215, 859 to 210, 849 to 94)) {
                    assertTrue("No live data at $x,$y", (y*s until (y+25)*s).any { row ->
                        (x*s until (x+80)*s).any { col -> active[row*w+col] != blank[row*w+col] }
                    })
                }
                val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
                File(output, "${theme.id}-$connection-$w-$bg.png").outputStream().use {
                    image.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                assertArrayEquals(blank, frame(null))
                image.recycle()
            }
        }
    }
}
