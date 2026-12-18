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
class JadeCanopyDashboardTest {
    @Test fun fittedArtPreservesProviderPixelsAndKeepsLiveSlotsIndependent() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.JADE_CANOPY))
        assertEquals(ThemeCategory.CONCEPT, theme.category)
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertTrue(theme.projectionWindow.valid)
        assertEquals(132f/960f, theme.projectionWindow.left, 0f)
        assertEquals(758f/960f, theme.projectionWindow.right, 0f)
        val baseline = Color.rgb(20,84,131)
        for (w in listOf(960, 1920)) {
            val h = w*3/8
            fun render(live: Boolean, mock: Boolean, drawView: Boolean = true) =
                Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                    val canvas = Canvas(this)
                    canvas.drawColor(baseline)
                    if (mock) ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                    if (drawView) {
                        val view = ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=true)
                        view.layout(0,0,w,h)
                        if(live) {
                            view.setSnapshot(GwmVehicleData.Snapshot(84f,"D",74f,580f,22f,SystemClock.elapsedRealtime()))
                            view.setGuidance(ClusterTurnGuidance(3,0,400,"Pacific Hwy",
                                arrivalEpochSeconds=System.currentTimeMillis()/1000+720L))
                            val cover = Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888).apply {
                                eraseColor(Color.rgb(50,86,111))
                            }
                            view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(
                                title="Sonic Horizon",artist="Lunar Eclipse",
                                durationMillis=302000L, elapsedMillis=194000L), artwork=cover))
                        }
                        view.draw(canvas)
                    }
                }
            val scale = w/960
            val plate = android.graphics.BitmapFactory.decodeResource(app.resources,
                com.shilapi.xcertplay.host.R.drawable.cluster_jade_canopy)
            val edge = theme.projectionWindow.pixels(1920,720)
            for (x in edge.left..edge.right) {
                assertEquals("top texture edge",255,Color.alpha(plate.getPixel(x,edge.top)))
                assertEquals("bottom texture edge",255,Color.alpha(plate.getPixel(x,edge.bottom-1)))
            }
            for (y in edge.top..edge.bottom) {
                assertEquals("left texture edge",255,Color.alpha(plate.getPixel(edge.left,y)))
                assertEquals("right texture edge",255,Color.alpha(plate.getPixel(edge.right-1,y)))
            }
            assertEquals("no detached opening below the media pane",255,Color.alpha(plate.getPixel(1750,598)))
            plate.recycle()
            val active = render(true,true)
            val idle = render(false,true)
            val mapOnly = render(false,true,false)
            val neutral = render(true,false)
            val idleNeutral = render(false,false)
            for (box in listOf(intArrayOf(330,123,676,269),intArrayOf(641,269,705,290))) {
                for (y in box[1]*scale until box[3]*scale)
                    for (x in box[0]*scale until box[2]*scale)
                        assertEquals("Provider pixel $x,$y @ $w", mapOnly.getPixel(x,y),active.getPixel(x,y))
            }
            for (box in listOf(intArrayOf(60,121,205,219),intArrayOf(72,241,228,274),
                intArrayOf(349,56,608,90),intArrayOf(730,96,938,277),intArrayOf(335,302,624,331))) {
                assertTrue("Live pixels change in ${box.toList()} @ $w", (box[1]*scale until box[3]*scale).any { y ->
                    (box[0]*scale until box[2]*scale).any { x -> active.getPixel(x,y) != idle.getPixel(x,y) }
                })
            }
            assertEquals("Gear zone receives no moving elements", active.getPixel(480*scale,18*scale),
                idle.getPixel(480*scale,18*scale))
            val out = File("build/reports/gwm-cluster/jade-canopy").apply { mkdirs() }
            for ((label, image) in listOf("mock-live" to active,"mock-idle" to idle,
                "neutral-live" to neutral,"neutral-idle" to idleNeutral)) {
                File(out,"$label-$w.png").outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it)) }
                image.recycle()
            }
            mapOnly.recycle()
        }
    }
}
