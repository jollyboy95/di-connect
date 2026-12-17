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
        assertNotEquals(classic.projectionWindow,theme.projectionWindow)
        assertTrue(theme.projectionWindow.valid)
        val plate=BitmapFactory.decodeResource(context.resources,R.drawable.private_chromatic_art)
        assertEquals(1920,plate.width)
        assertEquals(720,plate.height)
        // Neutral art cannot contain any of the illustrated map or its fake navigation.
        for(y in 95 until 615) for(x in 446 until 1260)
            assertEquals("clear central map panel",0,Color.alpha(plate.getPixel(x,y)))
        val out=File("build/reports/gwm-cluster/chromatic-art-first").apply{mkdirs()}
        for(w in listOf(960,1920)){
            val h=w*3/8
            val s=w/960
            val map=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            ClusterThemePreview.drawMap(Canvas(map),w.toFloat(),h.toFloat(),theme.projectionWindow)
            val sampleCover=Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888).apply{eraseColor(0xff6b5378.toInt())}
            fun render(active:Boolean)=map.copy(Bitmap.Config.ARGB_8888,true).apply {
                val v=ThemedClusterView(context,theme,ClusterConnection.ANDROID_AUTO,preview=true,h7FuelDoorLeft=true)
                v.layout(0,0,w,h)
                if(active){
                    v.setSnapshot(GwmVehicleData.Snapshot(47f,"D",81f,592f,22f,SystemClock.elapsedRealtime()))
                    v.setGuidance(ClusterTurnGuidance(3,0,400,"Sample Road",arrivalEpochSeconds=System.currentTimeMillis()/1000+720))
                    v.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Sample track",artist="Sample artist",
                        durationMillis=200_000,elapsedMillis=84_000),sampleCover))
                }
                v.draw(Canvas(this))
            }
            val active=render(true)
            val idle=render(false)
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
