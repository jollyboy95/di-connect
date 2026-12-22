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

    @Test fun allFiveRenderLiveOdometerAndLeaveBothProviderPocketsUnchanged() {
        val app=RuntimeEnvironment.getApplication()
        val map=Color.rgb(28,86,138)
        for ((id, _) in variants) for (width in listOf(960,1920)) {
            val h=width*3/8
            val scale=width/960
            val theme=requireNotNull(ClusterThemes.byId(id))
            fun render(odo:Float?) = Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888).apply {
                val canvas=Canvas(this)
                canvas.drawColor(map)
                val view=ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=true,
                    luxuryWallClockMillis={1_800_000_000_000L})
                view.layout(0,0,width,h)
                view.setSnapshot(GwmVehicleData.Snapshot(84f,"D",74f,580f,22f,SystemClock.elapsedRealtime(),odometerKm=odo))
                view.setGuidance(ClusterTurnGuidance(3,0,400,"Pacific Highway"))
                view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Song title",artist="Artist")))
                view.draw(canvas)
            }
            val present=render(123456f)
            val absent=render(null)
            val invalid=render(Float.NaN)
            assertTrue("$id invalid ODO is blank",absent.sameAs(invalid))
            assertFalse("$id real ODO is drawn",absent.sameAs(present))
            for ((l,t,r,b) in listOf(listOf(0,253,65,279),listOf(918,330,960,360),listOf(440,130,520,245))) {
                for (y in t*scale until b*scale) for (x in l*scale until r*scale) {
                    assertEquals("$id protected map pixel $x,$y",map,present.getPixel(x,y))
                }
            }
            val directory=File("build/reports/gwm-cluster/designer-collection/$id").apply { mkdirs() }
            File(directory,"live-$width.png").outputStream().use { assertTrue(present.compress(Bitmap.CompressFormat.PNG,100,it)) }
            present.recycle(); absent.recycle(); invalid.recycle()
        }
    }
}
