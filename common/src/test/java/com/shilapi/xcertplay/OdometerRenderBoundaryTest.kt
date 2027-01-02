package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.View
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
class OdometerRenderBoundaryTest {
    @Test fun transparentArcsKeepFlatCustomInkVisibleOnMatchingMaps() {
        val app = RuntimeEnvironment.getApplication()
        val oldInk = ClusterThemeStore.textColor(app, false)
        val oldOutline = ClusterThemeStore.textOutline(app, false)
        val oldGradient = ClusterThemeStore.textGradient(app, false)
        try {
            ClusterThemeStore.saveTextFinish(app, false, 0, false)
            for (id in listOf("vector", "solar")) for (color in listOf(Color.WHITE, Color.BLACK)) {
                ClusterThemeStore.saveTextColor(app, false, color)
                val theme = requireNotNull(ClusterThemes.byId(id))
                for (connection in ClusterConnection.entries.filter(theme::availableFor)) {
                    val view = ThemedClusterView(app, theme, connection)
                    view.layout(0, 0, 960, 360)
                    val image = Bitmap.createBitmap(960, 360, Bitmap.Config.ARGB_8888)
                    fun slot(km: Float?): IntArray {
                        image.eraseColor(color)
                        view.setSnapshot(GwmVehicleData.Snapshot(68f, "D", 68f, 456f, 22f,
                            SystemClock.elapsedRealtime(), km))
                        view.draw(Canvas(image))
                        return IntArray(160 * 30).also { image.getPixels(it, 0, 160, 230, 300, 160, 30) }
                    }
                    val blank = slot(null)
                    val full = slot(1_987_654f)
                    assertTrue(id, full.count { it != color } > 100)
                    assertFalse(id, full.contentEquals(slot(8_175f)))
                    assertArrayEquals(id, blank, slot(null))
                    image.recycle()
                }
            }
        } finally {
            ClusterThemeStore.saveTextColor(app, false, oldInk)
            ClusterThemeStore.saveTextFinish(app, false, oldOutline, oldGradient)
        }
    }

    @Test fun liveTotalsStayInsideTheInstrumentBayOnBothMapBackgrounds() {
        val app = RuntimeEnvironment.getApplication()
        // Native 960 x 360 coordinates, excluding the map and factory indicators.
        val slots = mapOf(
            "junction-lens" to android.graphics.Rect(34, 245, 166, 273),
            "panorama-gt" to android.graphics.Rect(224, 318, 356, 345),
            "rally-works" to android.graphics.Rect(762, 70, 895, 96),
            "opal-tourer" to android.graphics.Rect(114, 216, 278, 250),
            "material-motion" to android.graphics.Rect(238, 308, 400, 350),
            "silverglass" to android.graphics.Rect(199, 247, 332, 273),
            "one-drive" to android.graphics.Rect(750, 67, 883, 93),
            "vector" to android.graphics.Rect(236, 302, 390, 330),
            "solar" to android.graphics.Rect(236, 302, 390, 330),
        )
        val data = GwmVehicleData.Snapshot(68f, "D", 68f, 456f, 22f, SystemClock.elapsedRealtime())
        val cover = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        val song = ClusterMusicState.Snapshot(com.shilapi.xcertplay.media.CarPlayNowPlaying(
            title = "Long album track title for the dashboard", artist = "Test artist",
            durationMillis = 240_000L, elapsedMillis = 102_000L, playing = true), cover)
        for ((id, slot) in slots) for (scale in 1..2) {
            val theme = requireNotNull(ClusterThemes.byId(id))
            val view = if (id == ClusterThemes.MATERIAL_MOTION) ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO, luxuryWallClockMillis = { 0L })
                else ClusterThemeFrame.create(app, theme, ClusterConnection.ANDROID_AUTO) as ThemedClusterView
            view.setMapWindow(theme.projectionWindow)
            val w = 960 * scale
            val h = 360 * scale
            view.layout(0, 0, w, h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            for (background in listOf(Color.BLACK, Color.WHITE)) {
                fun pixels(km: Float?): IntArray {
                    bitmap.eraseColor(background)
                    view.setSnapshot(data.copy(odometerKm = km))
                    view.draw(Canvas(bitmap))
                    val pixels = IntArray(w * h)
                    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                    // Vector and Solar draw a live wall clock at the top. Exclude just that field.
                    if (id == "vector" || id == "solar") for (y in 0 until 32 * scale) {
                        pixels.fill(0, y * w + 490 * scale, y * w + 580 * scale)
                    }
                    if (id == "opal-tourer") for (y in 10 * scale until 37 * scale) {
                        pixels.fill(0, y * w + 556 * scale, y * w + 632 * scale)
                    }
                    return pixels
                }
                view.setPreviewMusic(ClusterMusicState.Snapshot())
                val idle = pixels(null)
                view.setPreviewMusic(song)
                val blank = pixels(null)
                val high = pixels(1_987_654f)
                var changed = 0
                for (i in high.indices) if (high[i] != blank[i]) {
                    assertTrue("$id outside odometer slot", slot.contains(i % w / scale, i / w / scale))
                    assertEquals("$id displaced media", idle[i], blank[i])
                    changed++
                }
                assertTrue("$id missing total on $background", changed > 40 * scale * scale)
                assertFalse(id, high.contentEquals(pixels(8_175f)))
                assertArrayEquals(id, blank, pixels(Float.NaN))
            }
            bitmap.recycle()
        }
        cover.recycle()
    }

    @Test fun onlyRealTotalsDrawAndClearingRemovesThePreviousReading() {
        val app = RuntimeEnvironment.getApplication()
        val data = GwmVehicleData.Snapshot(68f, "D", 68f, 456f, 22f, SystemClock.elapsedRealtime())
        val themes = ClusterThemes.builtIn.filter { it.native != null } + listOf(
            ClusterTheme("probe-aurora", "Aurora", ThemeCategory.TECH, layout = ClusterTheme.Layout.AURORA_PLUS),
            ClusterTheme("probe-onyx", "Onyx", ThemeCategory.TECH, layout = ClusterTheme.Layout.SIG_ONYX),
        )
        for (theme in themes) for (scale in 1..2) {
            val view = ClusterThemeFrame.create(app, theme, theme.native ?: ClusterConnection.ANDROID_AUTO)
            val w = 960 * scale
            val h = 360 * scale
            fun exact(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
            view.measure(exact(w), exact(h))
            view.layout(0, 0, w, h)
            val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            fun lowerRow(km: Float?): IntArray {
                val sample = data.copy(odometerKm = km)
                when (view) {
                    is GwmAndroidAutoClusterView -> view.setSnapshot(sample)
                    is GwmClusterHudView -> view.setSnapshot(sample)
                    is ThemedClusterView -> view.setSnapshot(sample)
                }
                image.eraseColor(Color.BLACK)
                view.draw(Canvas(image))
                return IntArray(w * 70 * scale).also {
                    image.getPixels(it, 0, w, 0, 290 * scale, w, 70 * scale)
                }
            }
            val blank = lowerRow(null)
            if (view is GwmAndroidAutoClusterView) {
                assertEquals(Color.BLACK, image.getPixel(830 * scale, 337 * scale))
            }
            val high = lowerRow(1_987_654f)
            assertFalse(theme.id, high.contentEquals(blank))
            assertFalse(theme.id, high.contentEquals(lowerRow(8_175f)))
            for (bad in listOf(null, -1f, Float.NaN, Float.POSITIVE_INFINITY, 2_000_001f)) {
                assertArrayEquals("${theme.id} $bad", blank, lowerRow(bad))
            }
            image.recycle()
        }
    }
}
