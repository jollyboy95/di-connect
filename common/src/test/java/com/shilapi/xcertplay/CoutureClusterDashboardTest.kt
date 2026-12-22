package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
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
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoutureClusterDashboardTest {
    @Test fun approvedLayoutsDrawLiveDataWithoutCoveringProviderAttribution() {
        val app = RuntimeEnvironment.getApplication()
        val baseline = Color.rgb(20,84,131)
        val catalogue = ClusterThemes.availableFor(ClusterConnection.ANDROID_AUTO)
        for (id in listOf(ClusterThemes.SCARLET_FOIL, ClusterThemes.CHAMPAGNE_NOIR)) {
            val theme = requireNotNull(ClusterThemes.byId(id))
            val foil = id == ClusterThemes.SCARLET_FOIL
            assertEquals(ThemeCategory.LUXURY_INSPIRED,theme.category)
            assertTrue(catalogue.any { it.id == id })
            assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
            assertTrue(theme.projectionWindow.valid)
            for (w in listOf(960,1920)) {
                val h = w*3/8
                fun render(live:Boolean, previewMap:Boolean, drawView:Boolean=true, advanceClock:Boolean=false) = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                    val canvas = Canvas(this)
                    canvas.drawColor(baseline)
                    if (previewMap) ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                    if (drawView) {
                        val view = ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=true,
                            luxuryWallClockMillis = { 1_800_000_000_000L + if (advanceClock) 60_000L else 0L })
                        view.layout(0,0,w,h)
                        if (live) {
                            view.setSnapshot(GwmVehicleData.Snapshot(84f,"D",74f,580f,22f,SystemClock.elapsedRealtime()))
                            view.setGuidance(ClusterTurnGuidance(3,0,400,"Pacific Highway",
                                arrivalEpochSeconds=System.currentTimeMillis()/1000+720L))
                            view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Sonic Horizon",artist="Lunar Eclipse")))
                        }
                        view.draw(canvas)
                    }
                }
                val scale = w/960
                val active = render(true,true)
                val idle = render(false,true)
                val mapOnly = render(false,true,false)
                val later = render(true,true,advanceClock=true)
                val neutral = render(true,false)
                val idleNeutral = render(false,false)
                for ((x,y) in listOf(460 to 190,505 to 245)) {
                    assertEquals("$id clear map / gear coordinate $x,$y", mapOnly.getPixel(x*scale,y*scale),active.getPixel(x*scale,y*scale))
                    assertEquals(baseline,neutral.getPixel(x*scale,y*scale))
                }
                // Approved gear bezel is static; leave the centre free of moving labels.
                for (y in 9*scale until 36*scale)
                    for (x in 423*scale until 535*scale)
                        assertEquals("$id moving pixels in gear bezel", idle.getPixel(x,y),active.getPixel(x,y))
                fun differs(a:Bitmap, b:Bitmap, left:Int, top:Int, right:Int, bottom:Int) =
                    (top*scale until bottom*scale).any { y ->
                        (left*scale until right*scale).any { x -> a.getPixel(x,y) != b.getPixel(x,y) }
                    }
                assertTrue("$id clock advances left of gear", differs(active,later,360,10,424,34))
                assertTrue("$id temperature appears right of gear", differs(idle,active,540,10,591,34))
                assertFalse("$id old clock/temperature slot is clear",
                    differs(active,later,29,317,281,357))
                later.recycle()
                if (!foil) {
                    assertFalse("Chanel upper plaque no longer obscures the route",
                        differs(mapOnly,active,331,51,629,97))
                    assertNotEquals("trip has readable rail backing", idle.getPixel(359*scale,310*scale), active.getPixel(359*scale,310*scale))
                    assertEquals("trip rail stops before the route outside its edge", mapOnly.getPixel(391*scale,298*scale), active.getPixel(391*scale,298*scale))
                }
                val provider = if (foil) intArrayOf(859,230,954,261) else intArrayOf(524,231,616,260)
                for (y in provider[1]*scale until provider[3]*scale)
                    for (x in provider[0]*scale until provider[2]*scale)
                        assertEquals("$id provider pixel $x,$y", mapOnly.getPixel(x,y),active.getPixel(x,y))
                val coords = if (foil) listOf(intArrayOf(40,114,186,220),intArrayOf(60,244,205,271),intArrayOf(504,271,772,314))
                    else listOf(intArrayOf(753,114,932,220),intArrayOf(763,244,931,271),intArrayOf(29,280,274,313))
                for (box in coords + listOf(if (foil) intArrayOf(340,51,620,94) else intArrayOf(28,318,326,356))) {
                    assertTrue("$id live pixels change in ${box.toList()}", (box[1]*scale until box[3]*scale).any { y ->
                        (box[0]*scale until box[2]*scale).any { x -> active.getPixel(x,y) != idle.getPixel(x,y) }
                    })
                }
                val out = File("build/reports/gwm-cluster/couture/$id").apply { mkdirs() }
                for ((label,image) in listOf("mock-live" to active, "mock-idle" to idle, "neutral-live" to neutral, "neutral-idle" to idleNeutral)) {
                    File(out,"$label-$w.png").outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it)) }
                    image.recycle()
                }
                mapOnly.recycle()
            }
        }
    }
}
