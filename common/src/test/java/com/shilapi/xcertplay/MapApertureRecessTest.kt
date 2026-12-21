package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import kotlin.math.abs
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
class MapApertureRecessTest {
    @Test fun outsideOnlyRecessSoftensTheFixtureSideStepWithoutChangingAnyMapPixel() {
        val cases = listOf(ClusterThemes.CHAMPAGNE_NOIR,ClusterThemes.NOIR_HORIZON,
            ClusterThemes.CHROMATIC_NOIR,ClusterThemes.SCARLET_FOIL,ClusterThemes.JADE_CANOPY)
        val output=File("build/reports/gwm-cluster/aperture-recess").apply{mkdirs()}
        for ((index,id) in cases.withIndex()) {
            val theme=requireNotNull(ClusterThemes.byId(id))
            for (w in listOf(960,1920)){
                val h=w*3/8
                val map=theme.projectionWindow.pixels(w,h)
                fun render(recess:Boolean)=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                    val c=Canvas(this)
                    ClusterThemePreview.drawMap(c,w.toFloat(),h.toFloat(),theme.projectionWindow)
                    val view=ThemedClusterView(RuntimeEnvironment.getApplication(),theme,ClusterConnection.ANDROID_AUTO,
                        preview=true,h7FuelDoorLeft=true,showApertureRecess=recess)
                    view.layout(0,0,w,h)
                    view.setSnapshot(GwmVehicleData.Snapshot(84f,"D",74f,580f,22f,SystemClock.elapsedRealtime()))
                    view.setGuidance(ClusterTurnGuidance(3,0,400,"Pacific Highway",arrivalText="7:54 am"))
                    view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Sonic Horizon",artist="Lunar Eclipse")))
                    view.draw(c)
                }
                val before=render(false)
                val after=render(true)
                val p0=IntArray(w*h); val p1=IntArray(w*h)
                before.getPixels(p0,0,w,0,0,w,h); after.getPixels(p1,0,w,0,0,w,h)
                val scale=w/960
                var changed=0
                for(i in p0.indices){
                    if(p0[i]==p1[i]) continue
                    val x=i%w; val y=i/w
                    val left = index in 1..2 && x in (map.left-35*scale) until map.left
                    val right = x in map.right until (map.right+50*scale)
                    assertTrue("$id $w changed a non-shoulder pixel $x,$y",y in map.top until map.bottom && (left||right))
                    changed++
                }
                if(id in setOf(ClusterThemes.CHAMPAGNE_NOIR,ClusterThemes.CHROMATIC_NOIR,ClusterThemes.NOIR_HORIZON,ClusterThemes.SCARLET_FOIL,ClusterThemes.JADE_CANOPY)) {
                    // Chromatic's original photographed plate now supplies its own
                    // recess. This fallback shader must not modify the live map or artwork.
                    assertEquals("$id does not use the fallback recess",0,changed)
                } else {
                    assertTrue("$id should show a small outside recess",changed>200*scale)
                    val x=map.right
                    val y=145*scale
                    fun luma(c:Int)=(Color.red(c)*3+Color.green(c)*6+Color.blue(c))/10
                    fun jump(b:Bitmap)=abs(luma(b.getPixel(x-1,y))-luma(b.getPixel(x,y)))
                    assertTrue("$id horizontal boundary should soften on the night fixture: ${jump(before)} → ${jump(after)}",
                        jump(after)<jump(before))
                    for ((name,b) in listOf("before" to before,"after" to after)){
                        File(output,"$id-$name-$w.png").outputStream().use{assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,it))}
                    }
                }
                before.recycle();after.recycle()
            }
        }
    }

    @Test fun legacyFallbackChangesOnlyItsOutsideShoulder() {
        val window = com.andrerinas.openheadunit.DiConnectViews.MapWindow(0f,.645f,0f,.728f)
        for(w in listOf(960,1920)) {
            val h=w*3/8
            val scale=w/960
            val map=window.pixels(w,h)
            val before=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            before.eraseColor(Color.BLACK)
            val c=Canvas(before)
            val mapFill=android.graphics.Paint().apply { color=Color.rgb(24,31,37) }
            c.drawRect(map.left.toFloat(),map.top.toFloat(),map.right.toFloat(),map.bottom.toFloat(),mapFill)
            val after=before.copy(Bitmap.Config.ARGB_8888,true)
            MapApertureRecess().draw(Canvas(after),w,h,window,noir=false)
            var changed=0
            for(y in 0 until h) for(x in 0 until w) {
                if(before.getPixel(x,y)==after.getPixel(x,y)) continue
                assertTrue("legacy recess changed a non-shoulder pixel $x,$y",x in map.right until map.right+50*scale && y in map.top until map.bottom)
                changed++
            }
            assertTrue("legacy right edge still softens",changed>200*scale)
            val y=145*scale
            val initialJump=abs(Color.red(before.getPixel(map.right-1,y))-Color.red(before.getPixel(map.right,y)))
            val finalJump=abs(Color.red(after.getPixel(map.right-1,y))-Color.red(after.getPixel(map.right,y)))
            assertTrue("legacy gradient eases the map-to-shoulder join",finalJump<initialJump)
            before.recycle();after.recycle()
        }
    }
}
