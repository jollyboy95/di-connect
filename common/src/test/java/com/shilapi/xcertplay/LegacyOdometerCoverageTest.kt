package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.SystemClock
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LegacyOdometerCoverageTest {
    @Test fun sixLegacySlotsUseLiveTotalAndLeaveEveryOtherPixelUnchanged() {
        val app = RuntimeEnvironment.getApplication()
        val roadbook = requireNotNull(ClusterThemes.byId(ClusterThemes.ROADBOOK))
        val imported = ThemePacks.parse("""{"themes":[
            {"id":"test-zen","name":"Zen","layout":"ZEN"},
            {"id":"test-sport","name":"Sport Arc","layout":"SPORT_ARC"},
            {"id":"test-industrial","name":"Industrial","layout":"INDUSTRIAL"},
            {"id":"test-wide","name":"Wide Stage","layout":"WIDE_STAGE"},
            {"id":"test-skyline","name":"Skyline","layout":"SKYLINE"}
        ]}""")
        assertEquals(5, imported.size)
        val slots = mapOf(
            ClusterTheme.Layout.ROADBOOK to RectF(.745f,.872f,.880f,.920f),
            ClusterTheme.Layout.ZEN to RectF(.636f,.882f,.788f,.925f),
            ClusterTheme.Layout.SPORT_ARC to RectF(.302f,.845f,.433f,.889f),
            ClusterTheme.Layout.INDUSTRIAL to RectF(.286f,.882f,.432f,.925f),
            ClusterTheme.Layout.WIDE_STAGE to RectF(.240f,.853f,.387f,.896f),
            ClusterTheme.Layout.SKYLINE to RectF(.217f,.853f,.369f,.896f),
        )
        val report = File("build/reports/gwm-cluster/legacy-odometer").apply { mkdirs() }
        for (theme in listOf(roadbook) + imported) {
            val both = theme.layout in setOf(ClusterTheme.Layout.ZEN,
                ClusterTheme.Layout.SPORT_ARC, ClusterTheme.Layout.INDUSTRIAL)
            assertEquals(both, theme.availableFor(ClusterConnection.CARPLAY))
            val slot = requireNotNull(slots[theme.layout])
            for (connection in ClusterConnection.entries.filter(theme::availableFor)) {
                for (w in listOf(960,1920)) {
                    val h = w*3/8
                    val view = ThemedClusterView(app,theme,connection,preview=true)
                    view.layout(0,0,w,h)
                    fun render(odo:Float?) = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                        val canvas = Canvas(this)
                        canvas.drawColor(Color.rgb(27,47,60))
                        ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                        view.setSnapshot(GwmVehicleData.Snapshot(72f,"D",51f,462f,23f,
                            SystemClock.elapsedRealtime(),odo))
                        view.draw(canvas)
                    }
                    val missing = render(null)
                    val invalid = render(Float.NaN)
                    val one = render(34567f)
                    val two = render(45678f)
                    assertTrue("${theme.id} treats invalid as unavailable",missing.sameAs(invalid))
                    assertFalse("${theme.id} new mileage changes actual pixels",one.sameAs(two))
                    val a=IntArray(w*h); val b=IntArray(w*h)
                    missing.getPixels(a,0,w,0,0,w,h); one.getPixels(b,0,w,0,0,w,h)
                    var diff = 0
                    for(i in a.indices){
                        if(a[i]==b[i]) continue
                        val x=(i%w).toFloat()/w
                        val y=(i/w).toFloat()/h
                        assertTrue("${theme.id} $connection w=$w outside ODO slot $x,$y",slot.contains(x,y))
                        diff++
                    }
                    assertTrue("${theme.id} writes mileage",diff>30)
                    File(report,"${theme.id}-$connection-$w.png").outputStream().use {
                        one.compress(Bitmap.CompressFormat.PNG,100,it)
                    }
                    listOf(missing,invalid,one,two).forEach(Bitmap::recycle)
                }
            }
        }
    }
}
