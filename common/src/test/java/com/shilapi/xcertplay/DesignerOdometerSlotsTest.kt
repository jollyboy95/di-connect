package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33], manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignerOdometerSlotsTest {
    @Test fun exactDesignerAndJadeReadoutsStayInTheirOwnSlots() {
        val app=RuntimeEnvironment.getApplication()
        val boxes=mapOf(
            ClusterThemes.SCARLET_FOIL to intArrayOf(53,272,221,292),
            ClusterThemes.CHAMPAGNE_NOIR to intArrayOf(756,283,937,309),
            ClusterThemes.SADDLE_HORIZON to intArrayOf(487,315,640,334),
            ClusterThemes.JADE_CANOPY to intArrayOf(98,267,201,288),
        )
        for ((id,bounds) in boxes) for (scale in 1..2) {
            val theme=requireNotNull(ClusterThemes.byId(id))
            val w=960*scale
            val h=360*scale
            val view=ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=true)
            view.setMapWindow(theme.projectionWindow)
            view.layout(0,0,w,h)
            view.setGuidance(ClusterTurnGuidance(3,0,400,"Pacific Highway",arrivalText="10:31 AM"))
            val cover=Bitmap.createBitmap(24,24,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
            view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(
                title="Sample track",artist="Sample artist",durationMillis=200000L,elapsedMillis=84000L),cover))
            fun render(km:Float?)=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                view.setSnapshot(GwmVehicleData.Snapshot(54f,"D",78f,590f,22f,SystemClock.elapsedRealtime(),odometerKm=km))
                val c=Canvas(this)
                c.drawColor(Color.rgb(31,69,101))
                view.draw(c)
            }
            val none=render(null)
            val invalid=render(Float.NaN)
            val zero=render(0f)
            val live=render(123456f)
            try {
                assertTrue("$id NaN is not a displayed mileage",none.sameAs(invalid))
                assertTrue("$id updates mileage",!zero.sameAs(live))
                val a=IntArray(w*h)
                val b=IntArray(w*h)
                none.getPixels(a,0,w,0,0,w,h)
                for (image in listOf(zero,live)) {
                    image.getPixels(b,0,w,0,0,w,h)
                    var changed=0
                    for (i in a.indices) if (a[i]!=b[i]) {
                        changed++
                        val x=i%w
                        val y=i/w
                        assertTrue("$id @ $w changed outside its slot at $x,$y",
                            x in bounds[0]*scale until bounds[2]*scale &&
                            y in bounds[1]*scale until bounds[3]*scale)
                    }
                    assertTrue("$id @ $w draws ODO",changed>30*scale*scale)
                }
                val out=File("build/reports/gwm-cluster/odometer-slots").apply { mkdirs() }
                File(out,"$id-$w.png").outputStream().use { assertTrue(live.compress(Bitmap.CompressFormat.PNG,100,it)) }
            } finally {
                listOf(none,invalid,zero,live,cover).forEach(Bitmap::recycle)
            }
        }
    }
}
