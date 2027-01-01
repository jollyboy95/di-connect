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
            Tip(ClusterThemes.PLATINUM_HORIZON,570,574,199),
            Tip(ClusterThemes.NOIR_HORIZON,25,29,245),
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

    @Test fun liveFuelTextHasAnH7OnlyMarkerOutsideTheMapAndStockSymbols() {
        val app = RuntimeEnvironment.getApplication()
        for (id in listOf("panorama-gt", "rally-works", "opal-tourer")) for (s in 1..2) {
            val theme = requireNotNull(ClusterThemes.byId(id))
            val w = 960*s
            val h = 360*s
            val map = theme.projectionWindow.pixels(w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            fun render(left: Boolean, fuel: Float?): IntArray {
                bmp.eraseColor(android.graphics.Color.WHITE)
                val v = ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO,
                    preview = true, h7FuelDoorLeft = left)
                v.setMapWindow(theme.projectionWindow)
                v.layout(0, 0, w, h)
                v.setSnapshot(GwmVehicleData.Snapshot(68f, "D", fuel, 456f, 22f,
                    SystemClock.elapsedRealtime(), 1987654f))
                v.draw(Canvas(bmp))
                return IntArray(w*h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
            }
            for (fuel in listOf(null, Float.NaN, 0f, 100f)) {
                val known = render(true, fuel)
                val other = render(false, fuel)
                var changed = 0
                for (i in known.indices) if (known[i] != other[i]) {
                    val x = i % w
                    val y = i / w
                    if (id != "opal-tourer") assertFalse("$id map", x in map.left until map.right && y in map.top until map.bottom)
                    assertFalse("$id right symbol", x >= 900*s && y/s in 269..320)
                    assertTrue("$id fuel row", when (id) {
                        "panorama-gt" -> x/s in 700..899 && y/s in 277..295
                        "rally-works" -> x/s in 660..899 && y/s in 300..316
                        "opal-tourer" -> x/s in 893..909 && y/s in 44..70
                        else -> error(id)
                    })
                    changed++
                }
                if (fuel == null || !fuel.isFinite()) assertEquals(0, changed)
                else assertTrue("$id $fuel at $w", changed in 12*s*s..160*s*s)
            }
            bmp.recycle()
        }
    }

    @Test fun legacyFuelMarkersRequireRecognisedVehicleAndValidPercentage() {
        val app = RuntimeEnvironment.getApplication()
        val maker = android.os.Build.MANUFACTURER
        val model = android.os.Build.MODEL
        try {
            for (id in listOf("mono-line", "tower", "command", "split-test", "forged-touring", "modern")) {
                val theme = requireNotNull(ClusterThemes.byId(id))
                val bmp = Bitmap.createBitmap(960, 360, Bitmap.Config.ARGB_8888)
                fun pixels(h7: Boolean, level: Float?): IntArray {
                    org.robolectric.shadows.ShadowBuild.setManufacturer(if (h7) "Haval" else "Other")
                    org.robolectric.shadows.ShadowBuild.setModel(if (h7) "H7" else "Unknown")
                    val snap = GwmVehicleData.Snapshot(68f, "D", level, 456f, 22f,
                        SystemClock.elapsedRealtime(), 1987654f)
                    val view = if (id == "modern") GwmAndroidAutoClusterView(app).apply { setSnapshot(snap) }
                        else ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO, preview = true)
                            .apply { setSnapshot(snap); setMapWindow(theme.projectionWindow) }
                    bmp.eraseColor(android.graphics.Color.BLACK)
                    view.layout(0, 0, 960, 360)
                    view.draw(Canvas(bmp))
                    return IntArray(960*360).also { bmp.getPixels(it, 0, 960, 0, 0, 960, 360) }
                }
                for (level in listOf(null, Float.NaN, -1f, 101f, 0f, 100f)) {
                    val known = pixels(true, level)
                    val other = pixels(false, level)
                    // Only compare the fuel row, excluding the live clock.
                    val rows = when (id) {
                        "modern" -> 330..345
                        "mono-line" -> 273..287
                        "forged-touring" -> 250..264
                        "split-test" -> 171..195
                        else -> 196..214
                    }
                    var changes = 0
                    for (y in rows) for (x in 0 until 960) {
                        if (known[y*960+x] != other[y*960+x]) changes++
                    }
                    if (level == null || level !in 0f..100f) assertEquals(id, 0, changes)
                    else assertTrue("$id $level", changes in 5..150)
                }
                bmp.recycle()
            }
        } finally {
            org.robolectric.shadows.ShadowBuild.setManufacturer(maker)
            org.robolectric.shadows.ShadowBuild.setModel(model)
        }
    }
}
