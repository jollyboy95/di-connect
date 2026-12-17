package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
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
class H7FuelDoorThemeIntegrationTest {
    private data class Tip(val id:String,val left:Int,val right:Int,val y:Int)
    @Test fun allSevenStylesDrawLiveMarkerOnlyWhenH7AndFuelAreKnown() {
        val app=RuntimeEnvironment.getApplication()
        val tips=listOf(
            Tip(ClusterThemes.SADDLE_HORIZON,270,275,297),
            Tip(ClusterThemes.SCARLET_FOIL,40,45,258),
            Tip(ClusterThemes.CHAMPAGNE_NOIR,755,760,258),
            Tip(ClusterThemes.PLATINUM_HORIZON,557,561,201),
            Tip(ClusterThemes.NOIR_HORIZON,25,29,236),
            Tip(ClusterThemes.CHROMATIC_NOIR,25,29,245),
            Tip(ClusterThemes.JADE_CANOPY,51,56,256)
        )
        val out=File("build/reports/gwm-cluster/h7-fuel-door").apply{mkdirs()}
        for((id,l,r,y0) in tips){
            val theme=requireNotNull(ClusterThemes.byId(id))
            for(w in listOf(960,1920)){
                val h=w*3/8; val scale=w/960
                fun render(h7:Boolean,fuel:Boolean):Bitmap {
                    val bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                    val c=Canvas(bmp)
                    ClusterThemePreview.drawMap(c,w.toFloat(),h.toFloat(),theme.projectionWindow)
                    val v=ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=true,h7FuelDoorLeft=h7)
                    v.layout(0,0,w,h)
                    if(fuel)v.setSnapshot(GwmVehicleData.Snapshot(84f,"D",74f,580f,22f,SystemClock.elapsedRealtime()))
                    v.draw(c)
                    return bmp
                }
                val present=render(true,true)
                val unknownCar=render(false,true)
                val unknownFuel=render(true,false)
                val neither=render(false,false)
                fun region(b:Bitmap):IntArray = (y0-4 until y0+4).flatMap{y->
                    (l-1 until r+1).map{x->b.getPixel(x*scale,y*scale)}
                }.toIntArray()
                assertFalse("$id needs marker on H7 at $w",region(present).contentEquals(region(unknownCar)))
                assertArrayEquals("$id must not draw marker for absent fuel",region(unknownFuel),region(neither))
                File(out,"$id-$w.png").outputStream().use{assertTrue(present.compress(Bitmap.CompressFormat.PNG,100,it))}
                listOf(present,unknownCar,unknownFuel,neither).forEach(Bitmap::recycle)
            }
        }
    }
}
