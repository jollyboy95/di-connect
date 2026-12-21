package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.shilapi.xcertplay.host.R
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
class ChromaticArtFirstProofTest {
    @Test fun rendersExactArtWithSeparateLiveValuesAtBothSizes() {
        val context=RuntimeEnvironment.getApplication()
        val theme=requireNotNull(ClusterThemes.byId(ClusterThemes.CHROMATIC_NOIR))
        val classic=requireNotNull(ClusterThemes.byId(ClusterThemes.NOIR_HORIZON))
        val panoramic=requireNotNull(ClusterThemes.byId(ClusterThemes.PANORAMIC_HORIZON)).projectionWindow
        assertSame(panoramic,theme.projectionWindow)
        // The two designs deliberately share the real full-screen map request;
        // they remain different named artwork layers, not different provider views.
        assertSame(panoramic,classic.projectionWindow)
        assertNotEquals(classic.id,theme.id)
        assertTrue(theme.projectionWindow.valid)
        val plate=BitmapFactory.decodeResource(context.resources,R.drawable.private_chromatic_art)
        assertEquals(1920,plate.width)
        assertEquals(720,plate.height)
        val classicPlate=BitmapFactory.decodeResource(context.resources,R.drawable.private_quiet_noir_art)
        assertEquals(plate.width,classicPlate.width)
        assertEquals(plate.height,classicPlate.height)
        assertFalse("the approved quiet and chromatic artwork are distinct",plate.sameAs(classicPlate))
        classicPlate.recycle()
        // Neutral art cannot contain any of the illustrated map or its fake navigation.
        for(y in 95 until 615) for(x in 446 until 1260)
            assertEquals("clear central map panel",0,Color.alpha(plate.getPixel(x,y)))
        val out=File("build/reports/gwm-cluster/chromatic-art-first").apply{mkdirs()}
        for(w in listOf(960,1920)){
            val h=w*3/8
            val s=w/960
            val bounds=theme.projectionWindow.pixels(w,h)
            assertEquals(0,bounds.left)
            assertEquals(0,bounds.top)
            assertEquals(w,bounds.right)
            assertEquals(h,bounds.bottom)
            val map=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            ClusterThemePreview.drawMap(Canvas(map),w.toFloat(),h.toFloat(),theme.projectionWindow)
            val sampleCover=Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888).apply{eraseColor(0xff6b5378.toInt())}
            fun render(active:Boolean)=map.copy(Bitmap.Config.ARGB_8888,true).apply {
                val v=ThemedClusterView(context,theme,ClusterConnection.ANDROID_AUTO,preview=true,h7FuelDoorLeft=true)
                v.layout(0,0,w,h)
                if(active){
                    v.setSnapshot(GwmVehicleData.Snapshot(47f,"D",81f,592f,22f,SystemClock.elapsedRealtime()))
                    v.setGuidance(ClusterTurnGuidance(3,0,400,"M42 Grand Coastal Highway",arrivalEpochSeconds=System.currentTimeMillis()/1000+720))
                    v.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Sample track",artist="Sample artist",
                        durationMillis=200_000,elapsedMillis=84_000),sampleCover))
                }
                v.draw(Canvas(this))
            }
            val active=render(true)
            val idle=render(false)
            val attached=map.copy(Bitmap.Config.ARGB_8888,true)
            val liveView=ThemedClusterView(context,theme,ClusterConnection.ANDROID_AUTO)
            liveView.setMapWindow(panoramic)
            liveView.layout(0,0,w,h)
            liveView.draw(Canvas(attached))
            assertEquals("attached map reaches the factory gear area",map.getPixel(w/2,25*s),attached.getPixel(w/2,25*s))
            assertEquals("the attached renderer uses the same original badge",idle.getPixel(100*s,26*s),attached.getPixel(100*s,26*s))
            attached.recycle()
            // Outside the plaque, the live map must touch the top pixel and
            // join the old opening without a dark horizontal strip.
            for(y in 0 until 45*s)for(x in 205*s until 700*s)
                assertEquals("continuous top map at $x,$y",map.getPixel(x,y),idle.getPixel(x,y))
            for(y in 0 until 45*s) for(x in 420*s until 540*s)
                assertEquals("factory gear stays clear between navigation chips",map.getPixel(x,y),active.getPixel(x,y))
            assertNotEquals("original badge stays opaque",map.getPixel(100*s,26*s),active.getPixel(100*s,26*s))
            assertNotEquals("right shoulder is still opaque",map.getPixel(850*s,100*s),active.getPixel(850*s,100*s))
            assertTrue("rose LV appears in the smaller flower slot", (103*s until 122*s).any { y ->
                (878*s until 901*s).any { x ->
                    val pixel=idle.getPixel(x,y)
                    Color.red(pixel)>95 && Color.red(pixel)>Color.green(pixel)+25 && Color.blue(pixel)>Color.green(pixel)
                }
            })
            if (s == 2) for(y in 72*s until 98*s) for(x in 892*s until 937*s)
                assertEquals("larger flower stays as approved",plate.getPixel(x*2/s,y*2/s),idle.getPixel(x,y))
            assertEquals("map replaces the wide matte above the left shoulder",map.getPixel(150*s,73*s),active.getPixel(150*s,73*s))
            assertTrue("the adjacent silver highlight is retained",Color.red(active.getPixel(150*s,84*s))>100)
            for ((x,y) in listOf(320 to 25,555 to 25,666 to 235,673 to 204,692 to 163)) {
                assertNotEquals("live navigation at $x,$y",idle.getPixel(x*s,y*s),active.getPixel(x*s,y*s))
            }
            for(y in 330*s until 352*s) for(x in 440*s until 520*s)
                assertEquals("centre READY area is untouched",idle.getPixel(x,y),active.getPixel(x,y))
            assertEquals("old top bar no longer draws",idle.getPixel(480*s,82*s),active.getPixel(480*s,82*s))
            for ((x,y) in listOf(382 to 315,546 to 317,642 to 216,706 to 263)) {
                assertEquals("ETA keeps clear of old and off-diagonal positions",idle.getPixel(x*s,y*s),active.getPixel(x*s,y*s))
            }
            // Keep a visible gap, not merely zero overlap with the transparent artwork edge.
            for (y in 129*s until 274*s) {
                val edge=(620*s until 728*s).firstOrNull { x -> Color.alpha(plate.getPixel(x*2/s,y*2/s))>0 }
                    ?: error("missing right artwork edge on row $y")
                for (x in edge-3*s until 728*s)
                    assertEquals("ETA clearance next to artwork at $x,$y",idle.getPixel(x,y),active.getPixel(x,y))
            }
            for(y in 271*s until 294*s)for(x in 578*s until 625*s)
                assertEquals("fixture credit gutter",map.getPixel(x,y),active.getPixel(x,y))
            assertTrue("speed is live",(113*s until 165*s).any { y -> (54*s until 130*s).any { x -> idle.getPixel(x,y)!=active.getPixel(x,y) } })
            assertNotEquals("artwork is live",idle.getPixel(771*s,194*s),active.getPixel(771*s,194*s))
            assertEquals("album crop has rounded top-left corner",idle.getPixel(730*s,159*s),active.getPixel(730*s,159*s))
            assertNotEquals("live progress is shown",idle.getPixel(761*s,272*s),active.getPixel(761*s,272*s))
            assertTrue("progress fill differs from the remainder",active.getPixel(761*s,272*s)!=active.getPixel(915*s,272*s))
            assertNotEquals("clock/temperature divider is live",idle.getPixel(102*s,280*s),active.getPixel(102*s,280*s))
            for ((label,bitmap) in listOf("live-fixture" to active,"idle-fixture" to idle))
                File(out,"$label-$w.png").outputStream().use{assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}
            listOf(map,active,idle,sampleCover).forEach(Bitmap::recycle)
        }
        plate.recycle()
    }
}
