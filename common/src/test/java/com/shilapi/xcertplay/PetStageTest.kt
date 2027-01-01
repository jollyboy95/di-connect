package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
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
class PetStageTest {
    private val aa = ClusterConnection.ANDROID_AUTO
    private val cp = ClusterConnection.CARPLAY
    private val atelier = ClusterThemes.builtIn.single { it.id == "co-pilot-stage" }
    private val paw = ClusterThemes.builtIn.single { it.id == "co-pilot" }

    @Test fun originalProfilesRemainSeparateWhenLinked() {
        val app = RuntimeEnvironment.getApplication()
        assertFalse(atelier.availableFor(cp))
        assertTrue(atelier.availableFor(aa))
        assertTrue(paw.availableFor(cp) && paw.availableFor(aa))
        assertEquals(ThemeCategory.PETS, paw.category)
        assertEquals(ThemeCategory.PETS, atelier.category)
        assertEquals(.25f to .75f, atelier.copy(id = "pack-another").mapWindow)
        ClusterThemeStore.select(app, aa, paw.id)
        ClusterThemeStore.setSameForBoth(app, true)
        ClusterThemeStore.select(app, aa, atelier.id)
        ClusterThemeStore.select(app, cp, atelier.id)
        assertEquals(atelier.id, ClusterThemeStore.selected(app, aa).id)
        assertEquals(paw.id, ClusterThemeStore.selected(app, cp).id)
        assertNotEquals(ClusterThemeFamilies.key(atelier), ClusterThemeFamilies.key(paw))
    }

    @Test fun replacingSharedPhotoOnlyChangesPortraitAndNeverThePreview() {
        val app = RuntimeEnvironment.getApplication()
        val input = File(app.cacheDir, "synthetic-portrait.png")
        fun replace(color: Int) {
            val sample = Bitmap.createBitmap(96, 64, Bitmap.Config.ARGB_8888)
            sample.eraseColor(color)
            input.outputStream().use { sample.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue(ClusterThemeStore.saveCoPilot(app, Uri.fromFile(input)))
        }
        for ((theme, connection) in listOf(atelier to aa, paw to aa, paw to cp)) {
            val live = ThemedClusterView(app, theme, connection, luxuryWallClockMillis = { 0L })
            val preview = ThemedClusterView(app, theme, connection, preview = true, luxuryWallClockMillis = { 0L })
            fun frame(view: ThemedClusterView): Bitmap {
                view.layout(0, 0, 960, 360)
                return Bitmap.createBitmap(960, 360, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
            }
            val gallery = frame(preview)
            replace(Color.CYAN)
            val first = frame(live)
            replace(Color.YELLOW)
            val second = frame(live)
            assertEquals(Color.CYAN, first.getPixel(845, 130))
            assertEquals(Color.YELLOW, second.getPixel(845, 130))
            assertTrue(gallery.sameAs(frame(preview)))
            for (y in 0 until 360) for (x in 0 until 960) {
                if (x !in 730..957 || y !in 22..250 || theme == atelier && y >= 199)
                    assertEquals(first.getPixel(x, y), second.getPixel(x, y))
            }
        }
    }

    @Test fun onlyKnownH7WithValidFuelGetsTheLeftMarker() {
        val app = RuntimeEnvironment.getApplication()
        for (theme in listOf(atelier, paw)) {
            val image = Bitmap.createBitmap(960, 360, Bitmap.Config.ARGB_8888)
            val x = if (theme == atelier) 246 else 69
            val y = if (theme == atelier) 303 else 192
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
        for ((theme, connection) in listOf(atelier to aa, paw to aa, paw to cp)) {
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
                assertEquals(bg, blank[83*s*w + 480*s])
                assertNotEquals(bg, active[83*s*w + 480*s])
                val gold = theme == atelier
                assertEquals(Color.MAGENTA, active[260*s*w + (if (gold) 725 else 760)*s])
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
                for ((x,y) in listOf(362 to 84, 318 to 273, if (gold) 270 to 326 else 90 to 215))
                    assertNotEquals("$theme $x,$y", blank[y*s*w+x*s], active[y*s*w+x*s])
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
