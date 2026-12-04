package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapFirstClusterStudyTest {
    @Test fun mapFirstKeepsRouteAndProtectedZonesAndShowsOnlyAvailableCards() {
        val ctx = RuntimeEnvironment.getApplication()
        val catalogue = sequenceOf(File("../_integration/themes.json"), File("_integration/themes.json"))
            .first { it.isFile }.readText().let(ThemePacks::parse)
        val map = catalogue.first { it.layout == ClusterTheme.Layout.MAP_FOCUS }
        val panorama = catalogue.first { it.layout == ClusterTheme.Layout.MAP_PANORAMIC }
        val centre = ClusterThemes.builtIn.first { it.id == "centre-stage" }
        assertNull(map.mapWindow)
        assertEquals(.25f to .75f, centre.mapWindow)
        val output = File("build/reports/map-first-study").apply { mkdirs() }
        for ((w, h) in listOf(1920 to 720, 960 to 360)) {
            fun save(label: String, bitmap: Bitmap) {
                File(output, "$label-$w.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bitmap.recycle()
            }
            for (theme in listOf(map, panorama, centre)) {
                save(theme.id, ClusterThemePreview.render(ctx, theme, ClusterConnection.ANDROID_AUTO, w, h))
            }
            save("map-first-study", ClusterThemePreview.render(ctx, map, ClusterConnection.ANDROID_AUTO, w, h,
                mapFirstStudy = true))

            val view = ThemedClusterView(ctx, map, ClusterConnection.ANDROID_AUTO,
                preview = true, mapFirstStudy = true)
            view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, h)
            val backdrop = Color.rgb(55, 105, 125)
            fun draw() = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                eraseColor(backdrop)
                view.draw(Canvas(this))
            }
            val empty = draw()
            assertEquals(backdrop, empty.getPixel((w * .14f).toInt(), (h * .65f).toInt()))
            assertEquals(backdrop, empty.getPixel((w * .84f).toInt(), (h * .095f).toInt()))
            empty.recycle()

            view.setGuidance(ClusterTurnGuidance(3, 0, 300, "Harbour Road"))
            view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title = "Blue Hour", artist = "Demo Track")))
            val active = draw()
            assertNotEquals(backdrop, active.getPixel((w * .14f).toInt(), (h * .65f).toInt()))
            assertNotEquals(backdrop, active.getPixel((w * .84f).toInt(), (h * .095f).toInt()))
            fun untouched(left: Float, top: Float, right: Float, bottom: Float) {
                for (y in (h * top).toInt() until (h * bottom).toInt() step 4)
                    for (x in (w * left).toInt() until (w * right).toInt() step 4)
                        assertEquals("Overlay entered the clear region at $x,$y", backdrop, active.getPixel(x, y))
            }
            untouched(.27f, 0f, .72f, .91f) // extended map corridor
            untouched(.75f, .40f, .99f, .75f) // Google guidance
            untouched(.89f, .17f, .99f, .40f) // door and assistance
            untouched(.05f, .80f, .20f, .895f) // EV, speed-limit and lane lamps
            untouched(.76f, .92f, .82f, .99f) // drive mode
            untouched(.44f, .92f, .55f, .99f) // READY
            active.recycle()
        }
    }
}
