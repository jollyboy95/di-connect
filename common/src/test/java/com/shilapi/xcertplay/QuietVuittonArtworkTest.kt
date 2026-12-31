package com.shilapi.xcertplay

import com.andrerinas.openheadunit.DiConnectViews

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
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
@Config(sdk=[33],manifest=Config.NONE,shadows=[QuietVuittonArtworkTest.PlatformText::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuietVuittonArtworkTest {
    // Robolectric's length-based TextUtils shadow treats pixels as characters.
    // Let the Android implementation measure glyphs against the actual slot.
    @org.robolectric.annotation.Implements(android.text.TextUtils::class)
    class PlatformText

    @Test fun exactQuietPhotoAndLiveOverlayBothSizes() {
        val context=RuntimeEnvironment.getApplication()
        val out=File("build/reports/gwm-cluster/quiet-vuitton-art-first").apply{mkdirs()}
        for (noir in listOf(false,true)) {
            val id=if (noir) ClusterThemes.NOIR_HORIZON else ClusterThemes.PLATINUM_HORIZON
            val theme=requireNotNull(ClusterThemes.byId(id))
            val plate=BitmapFactory.decodeResource(context.resources,if(noir) R.drawable.private_quiet_noir_art
                else R.drawable.private_quiet_platinum_art)
            assertEquals(1920,plate.width)
            assertEquals(720,plate.height)
            val cover=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888).apply {
                Canvas(this).drawRect(0f,0f,128f,128f,Paint().apply {
                    shader=LinearGradient(0f,0f,128f,128f,0xff10253b.toInt(),0xffa97852.toInt(),Shader.TileMode.CLAMP)
                })
            }
            for (w in listOf(960,1920)) {
                val h=w*3/8
                val s=w/960
                assertSame(DiConnectViews.MapWindow.FULL,theme.projectionWindow)
                val source=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                ClusterThemePreview.drawMap(Canvas(source),w.toFloat(),h.toFloat(),theme.projectionWindow)
                val arrival=System.currentTimeMillis()/1000+720
                fun render(active:Boolean, elapsed:Long=84_000, extended:Boolean=false)=source.copy(Bitmap.Config.ARGB_8888,true).apply {
                    val v=ThemedClusterView(context,theme,ClusterConnection.ANDROID_AUTO,preview=true,h7FuelDoorLeft=true)
                    v.layout(0,0,w,h)
                    if (active) {
                        v.setSnapshot(GwmVehicleData.Snapshot(84f,"D",74f,580f,22f,SystemClock.elapsedRealtime(),odometerKm=123456f))
                        v.setGuidance(ClusterTurnGuidance(3,0,400,if (extended)
                            "Long Harbour Boulevard toward North Coast National Highway interchange" else "Sample Road",
                            arrivalEpochSeconds=arrival))
                        v.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(
                            title=if (extended) "A very long track title with a second and third movement" else "Sample track",
                            artist=if (extended) "Very Long Orchestra Name and Additional Guest Performers" else "Sample artist",
                            durationMillis=200_000,elapsedMillis=elapsed),cover))
                    }
                    v.draw(Canvas(this))
                }
                val active=render(true)
                val idle=render(false)
                val later=render(true,140_000)
                for (frame in listOf(active,idle,later)) {
                    fun clear(left:Int,top:Int,right:Int,bottom:Int) {
                        for (y in top*s until bottom*s) for (x in left*s until right*s)
                            assertEquals("$id protected map at $x,$y",source.getPixel(x,y),frame.getPixel(x,y))
                    }
                    clear(440,130,520,245)
                    clear(0,253,65,360)
                    clear(900,269,960,320)
                    clear(850,315,960,360)
                    assertNotEquals("retain trim below media",source.getPixel(796*s,319*s),frame.getPixel(796*s,319*s))
                }
                val longLabels=render(true,extended=true)
                val turn=if(noir) NoirHorizonLayout.nextTurn else PlatinumHorizonLayout.turn
                val music=if(noir) NoirHorizonLayout.media else PlatinumHorizonLayout.mediaText.copy(left=716f,right=880f)
                fun checkRow(top:Int,bottom:Int,left:Float,right:Float) {
                    var changes=0
                    for(y in top*s until bottom*s) for(x in 0 until w) {
                        if(active.getPixel(x,y)==longLabels.getPixel(x,y)) continue
                        assertTrue("$id label escaped at $x,$y",x>=left*s && x<right*s)
                        changes++
                    }
                    assertTrue("$id label must update",changes>0)
                }
                checkRow(54,110,turn.left,turn.right)
                checkRow(if(noir) 176 else 199,if(noir) 219 else 246,music.left,music.right)
                val probeX=if(noir) 602 else 512
                for(y in 270*s until 287*s)for(x in (probeX-10)*s until (probeX+10)*s)
                    assertEquals("quiet attribution gutter clear",source.getPixel(x,y),active.getPixel(x,y))
                for ((x,y) in listOf(480 to 173,360 to 140,40 to 266,920 to 341,958 to 358))
                    assertEquals("full map/credit protected at $x,$y",source.getPixel(x*s,y*s),active.getPixel(x*s,y*s))
                val coverX=if(noir) 729 else 732
                val coverY=if(noir) 158 else 65
                assertEquals("rounded ART corner",idle.getPixel((coverX+1)*s,(coverY+1)*s),active.getPixel((coverX+1)*s,(coverY+1)*s))
                assertNotEquals("live ART centre",idle.getPixel((coverX+45)*s,(coverY+45)*s),active.getPixel((coverX+45)*s,(coverY+45)*s))
                val barY=if(noir)272 else 259
                val barX=if(noir)840 else 810
                assertNotEquals("live progress position moves",active.getPixel(barX*s,barY*s),later.getPixel(barX*s,barY*s))
                assertNotEquals("named clock divider responds to temperature",idle.getPixel((if(noir)122 else 629)*s,281*s),
                    active.getPixel((if(noir)122 else 629)*s,281*s))
                for ((name,bitmap) in listOf("active" to active,"idle" to idle,"long" to longLabels))
                    File(out,"$id-$name-$w.png").outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
                listOf(source,active,idle,later,longLabels).forEach(Bitmap::recycle)
            }
            listOf(plate,cover).forEach(Bitmap::recycle)
        }
    }
}
