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
class DesignerCollectionRenderTest {
    private val variants = linkedMapOf(
        ClusterThemes.BOTTEGA_WOVEN to ClusterDesigner.BOTTEGA_VENETA,
        ClusterThemes.BURBERRY_CHECK to ClusterDesigner.BURBERRY,
        ClusterThemes.CELINE_GOLD_EDGE to ClusterDesigner.CELINE,
        ClusterThemes.LOEWE_COGNAC to ClusterDesigner.LOEWE,
        ClusterThemes.LOEWE_OBSIDIAN to ClusterDesigner.LOEWE
    )

    @Test fun approvedDesignersKeepStableGalleryGroupingAndUseFullMap() {
        val catalogue = ClusterThemes.availableFor(ClusterConnection.ANDROID_AUTO)
        for ((id, designer) in variants) {
            val theme = requireNotNull(ClusterThemes.byId(id))
            assertTrue(catalogue.any { it.id == id })
            assertEquals(ThemeCategory.LUXURY_INSPIRED,theme.category)
            assertEquals(designer,ClusterDesignerGallery.designer(theme))
            assertTrue(ClusterDesignerGallery.matches(theme,designer.displayName))
            assertEquals(DiConnectViews.MapWindow.FULL,theme.projectionWindow)
            assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        }
        assertEquals(4, variants.values.toSet().size)
    }

    @Test fun allFiveRenderLiveOdometerWithoutArtificialMapHoles() {
        val app=RuntimeEnvironment.getApplication()
        val map=Color.rgb(28,86,138)
        for ((id, _) in variants) for (width in listOf(960,1920)) {
            val h=width*3/8
            val scale=width/960
            val theme=requireNotNull(ClusterThemes.byId(id))
            fun render(odo:Float?, speed:Float?=84f, fuel:Float?=74f, details:Boolean=true, background:Int=map) = Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888).apply {
                val canvas=Canvas(this)
                canvas.drawColor(background)
                val view=ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=true,
                    luxuryWallClockMillis={1_800_000_000_000L})
                view.layout(0,0,width,h)
                view.setSnapshot(GwmVehicleData.Snapshot(speed,"D",fuel,fuel?.let { 580f },22f,SystemClock.elapsedRealtime(),odometerKm=odo))
                view.setGuidance(ClusterTurnGuidance(3,0,400,"Pacific Highway",
                    arrivalEpochSeconds=if (details) 1_800_001_800L else null))
                view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Song title",artist="Artist",
                    playing=true, durationMillis=200_000L, elapsedMillis=if (details) 90_000L else null)))
                view.draw(canvas)
            }
            val present=render(123456f)
            val absent=render(null)
            val invalid=render(Float.NaN)
            assertTrue("$id invalid ODO is blank",absent.sameAs(invalid))
            assertFalse("$id real ODO is drawn",absent.sameAs(present))
            val check = id == ClusterThemes.BURBERRY_CHECK
            val gold = id == ClusterThemes.CELINE_GOLD_EDGE
            val woven = id == ClusterThemes.BOTTEGA_WOVEN
            fun differences(other: Bitmap, l:Int, t:Int, r:Int, b:Int): Int {
                var count = 0
                for (y in t*scale until b*scale) for (x in l*scale until r*scale)
                    if (present.getPixel(x,y) != other.getPixel(x,y)) count++
                return count
            }
            val odoPixels = when {
                check -> differences(absent, 5, 302, 142, 330)
                gold -> differences(absent, 100, 240, 260, 264)
                else -> differences(absent, 80, 307, 220, 335)
            }
            assertTrue("$id live ODO slot", odoPixels > 30)
            val noSpeed = render(123456f, speed=null)
            val noFuel = render(123456f, fuel=null)
            fun speedPixels(other: Bitmap) = if (check) differences(other,149,300,272,333)
                else differences(other,65,110,252,190)
            fun fuelPixels(other: Bitmap) = if (check) differences(other,283,300,432,333)
                else differences(other,65,210,260,245)
            assertTrue("$id live speed", speedPixels(noSpeed) > 50)
            assertTrue("$id live fuel", fuelPixels(noFuel) > 30)
            assertEquals("$id independent speed", 0, speedPixels(noFuel))
            assertEquals("$id independent fuel", 0, fuelPixels(noSpeed))
            if (woven) {
                assertTrue(differences(noFuel,62,248,182,254) > 100)
                assertTrue((120 until 180).any { y -> (65 until 180).any { x ->
                    present.getPixel(x*scale,y*scale) == theme.accent
                } })
            }
            noSpeed.recycle()
            noFuel.recycle()
            val basic = render(123456f, details=false)
            val barY = when {
                check -> 330
                woven -> 209
                gold -> 207
                else -> 220
            }
            assertTrue("$id known media progress", differences(basic,600,barY-1,925,barY+1) > 50)
            assertTrue("$id live arrival", differences(basic,445,280,565,340) > 40)
            if (!check) {
                val tripY = if (gold) 300 else 320
                assertEquals("$id no empty trip plaque", map, basic.getPixel(480*scale, tripY*scale))
            }
            basic.recycle()
            val directory=File("build/reports/gwm-cluster/designer-collection/$id").apply { mkdirs() }
            fun verifyContour(image: Bitmap, background: Int, name: String) {
                for (y in 130*scale until 245*scale) for (x in 440*scale until 520*scale) {
                    assertEquals("$id protected map pixel $x,$y",background,image.getPixel(x,y))
                }
                assertEquals("$id left plate", !check && !gold, image.getPixel(32*scale,266*scale) != background)
                assertEquals("$id right plate", !gold, image.getPixel(938*scale,345*scale) != background)
                File(directory,"$name-$width.png").outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it)) }
            }
            verifyContour(present, map, "live")
            val daylight = Color.rgb(241,238,222)
            val bright = render(123456f, background=daylight)
            verifyContour(bright, daylight, "daylight")
            bright.recycle()
            present.recycle(); absent.recycle(); invalid.recycle()
        }
    }
}
