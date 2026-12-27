package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.andrerinas.openheadunit.DiConnectViews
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
@Config(sdk=[33],manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TouringDialRenderTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val aa = ClusterConnection.ANDROID_AUTO
    private fun Bitmap.capture(name: String) {
        val dir = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { assertTrue(compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Test fun touringDialsPreserveFullMapRouteAndCreditWithLiveAndMissingInputs() {
        val panorama = requireNotNull(ClusterThemes.byId(ClusterThemes.PANORAMIC_HORIZON))
        for (id in listOf("grand-tourer", "twin-turbo", "midnight-sapphire")) {
            val theme = ClusterThemes.availableFor(aa).single { it.id == id }
            assertEquals(if (id == "grand-tourer") ThemeCategory.LUXURY else ThemeCategory.SPORT, theme.category)
            assertNull(ClusterDesignerGallery.designer(theme))
            assertTrue(theme.availableFor(ClusterConnection.CARPLAY))
            assertFalse(theme.requiresAttachedMap)
            assertEquals(DiConnectViews.MapWindow.FULL, theme.projectionWindow)
            assertEquals(panorama.projectionWindow, theme.projectionWindow)
            ClusterThemePreview.bitmap(app, theme, aa).capture("$id-gallery")
            for (scale in 1..2) exercise(theme, scale)
        }
    }

    private fun exercise(theme: ClusterTheme, scale: Int) {
        val w = 960 * scale
        val h = 360 * scale
        val view = ThemedClusterView(app, theme, aa, preview = true, h7FuelDoorLeft = true,
            luxuryWallClockMillis = { 1_800_000_000_000L })
        view.layout(0, 0, w, h)
        val cover = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(34, 65, 151))
            Canvas(this).drawCircle(32f, 32f, 22f, android.graphics.Paint().apply { color = Color.MAGENTA })
        }
        val data = GwmVehicleData.Snapshot(114f, "D", 57f, 422f, 22f, SystemClock.elapsedRealtime(), 123456f)
        val music = CarPlayNowPlaying(title = "Night Drive", artist = "Coastline", playing = true,
            durationMillis = 200000L, elapsedMillis = 90000L)
        val turn = ClusterTurnGuidance(3, 0, 400, "Pacific Highway", arrivalEpochSeconds = 1_800_001_800L)
        val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        ClusterThemePreview.drawMap(Canvas(map), w.toFloat(), h.toFloat(), theme.projectionWindow)
        for (mode in listOf("dark", "bright")) {
            if (mode == "bright") Canvas(map).drawColor(0xcaffffff.toInt())
            val prefix = "${theme.id}-$w-$mode"
            fun render(snapshot: GwmVehicleData.Snapshot?, route: ClusterTurnGuidance? = turn,
                       info: CarPlayNowPlaying = music, art: Bitmap? = cover): Bitmap {
                view.setSnapshot(snapshot)
                view.setGuidance(route)
                view.setPreviewMusic(ClusterMusicState.Snapshot(info, art))
                return map.copy(Bitmap.Config.ARGB_8888, true).apply { view.draw(Canvas(this)) }
            }
            val active = render(data)
            active.capture("$prefix-active")
            val idle = render(null, null, CarPlayNowPlaying(), null)
            idle.capture("$prefix-idle")
            val invalid = render(data.copy(speedKph = -1f, fuelPercent = 101f, rangeKm = Float.NaN,
                outsideTempC = Float.NaN, odometerKm = Float.POSITIVE_INFINITY), null, CarPlayNowPlaying(), null)
            assertTrue(prefix, invalid.sameAs(idle))
            invalid.recycle()
            val long = render(data.copy(odometerKm = 1234567f, outsideTempC = -32f),
                turn.copy(road = "Pacific Highway and the very long exit name".repeat(3)),
                music.copy(title = "Long track name ".repeat(8), artist = "Multiple artists ".repeat(6)), null)
            long.capture("$prefix-long")
            for (frame in listOf(active, idle, long)) {
                for ((left, top, right, bottom) in listOf(listOf(440,130,520,245), listOf(850,315,960,360))) {
                    for (y in top*scale until bottom*scale) for (x in left*scale until right*scale)
                        if (map.getPixel(x, y) != frame.getPixel(x, y)) fail("$prefix route/credit $x,$y")
                }
                for ((top, end) in listOf(0 to 45, 320 to 360)) {
                    for (y in top*scale until end*scale) for (x in 420*scale until 540*scale)
                        if (idle.getPixel(x, y) != frame.getPixel(x, y)) fail("$prefix OEM $x,$y")
                }
            }
            fun changed(other: Bitmap, l: Int, t: Int, r: Int, b: Int) {
                var n = 0
                for (y in t*scale until b*scale) for (x in l*scale until r*scale)
                    if (active.getPixel(x,y) != other.getPixel(x,y)) n++
                assertTrue("$prefix $l,$t", n > 15*scale*scale)
            }
            val missing = render(data.copy(odometerKm = null))
            val grand = theme.id == "grand-tourer"
            if (grand) changed(missing, 5, 218, 74, 240) else changed(missing, 8, 320, 146, 345)
            if (grand) {
                changed(long, 5, 218, 74, 240)
                for (y in 80*scale until 273*scale) for (x in 100*scale until 310*scale)
                    if (active.getPixel(x,y) != missing.getPixel(x,y)) fail("$prefix ODO inside dial")
                changed(long, 865, 175, 957, 208)
            }
            for (x in 690*scale until 800*scale) {
                val y = 353*scale
                assertNotEquals("$prefix lower trim $x", map.getPixel(x,y), active.getPixel(x,y))
            }
            missing.recycle()
            val stopped = render(data.copy(speedKph = 0f))
            changed(stopped, 85, 130, 280, 190)
            stopped.recycle()
            val noFuel = render(data.copy(fuelPercent = null, rangeKm = null))
            if (grand) changed(noFuel, 5, 107, 64, 174) else changed(noFuel, 146, 320, 289, 350)
            noFuel.recycle()
            changed(idle, 770, 175, 960, 240)
            val top = if (grand) 4 else 78
            val left = when (theme.id) {
                "grand-tourer" -> 732
                "twin-turbo" -> 768
                else -> 787
            }
            assertEquals(Color.MAGENTA, active.getPixel((left+19)*scale, (top+19)*scale))
            val unknown = render(data, info = music.copy(elapsedMillis = null))
            changed(unknown, left+44, top+38, 952, top+42)
            unknown.recycle()
            listOf(active, idle, long).forEach { it.recycle() }
        }
        map.recycle()
        cover.recycle()
    }
}
