package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.andrerinas.openheadunit.DiConnectViews
import android.graphics.Path
import android.os.SystemClock
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SilverglassArtworkTest {
    @Test fun silverglassPreservesIndependentPhoneFieldsAndDoesNotPaintAcrossRoute() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.SILVERGLASS))
        val sizes = listOf(1920 to 720, 960 to 360, 1086 to 315)
        val guide = ClusterTurnGuidance(icon = 0, roundaboutExit = 0, distanceMeters = -1,
            road = "Harbour Road", arrivalText = "11:22 pm")
        for ((w,h) in sizes) {
            val map = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply { eraseColor(0xff193858.toInt()) }
            fun frame(g: ClusterTurnGuidance?): Bitmap = map.copy(Bitmap.Config.ARGB_8888, true).apply {
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview = true).let {
                    it.layout(0,0,w,h)
                    it.setGuidance(g)
                    it.draw(Canvas(this))
                }
            }
            val empty = frame(null)
            val partial = frame(guide)
            val etaOnly = frame(guide.copy(road = ""))
            val stage = SilverglassDashboard.STAGE
            val matrix = stage.transform(w.toFloat(), h.toFloat())
            fun changes(a: Bitmap, b: Bitmap, rect: android.graphics.RectF): Boolean {
                matrix.mapRect(rect)
                return rect.top.toInt().until(rect.bottom.toInt()).any { y ->
                    rect.left.toInt().until(rect.right.toInt()).any { x -> a.getPixel(x,y) != b.getPixel(x,y) }
                }
            }
            assertTrue("The known road does not require a fabricated distance or turn icon.",
                changes(partial, etaOnly, SilverglassDashboard.turnCard()))
            assertTrue("The provider's existing formatted arrival works without duration/distance.",
                changes(etaOnly, empty, SilverglassDashboard.tripCard()))
            val exposedRoute = android.graphics.RectF(580f,145f,890f,223f)
            assertTrue("Neither guidance nor the glass can paint across the exposed route.",
                !changes(partial, map, exposedRoute))
            listOf(map, empty, partial, etaOnly).forEach(Bitmap::recycle)
        }
    }

    @Test fun playbackNeverDrawsAcrossEitherPhotoBasedLeftIndicatorBox() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.SILVERGLASS))
        for ((w,h) in listOf(1920 to 720, 960 to 360)) {
            fun render(music: Boolean): Bitmap = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply bitmap@{
                eraseColor(0xff193858.toInt())
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview = true).apply {
                    layout(0,0,w,h)
                    if (music) setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Golden Hour",
                        artist="Luna Vale",durationMillis=200_000L,elapsedMillis=95_000L),null))
                    draw(Canvas(this@bitmap))
                }
            }
            val absent = render(false)
            val playing = render(true)
            try {
                for (y in (.768f*h).toInt() until (.906f*h).toInt())
                    for (x in (.081f*w).toInt() until (.187f*w).toInt())
                        assertEquals(absent.getPixel(x,y), playing.getPixel(x,y))
            } finally { absent.recycle(); playing.recycle() }
        }
    }

    @Test fun actualSilverglassRendererAtArtworkAndNativeRatios() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.SILVERGLASS))
        val out = File("build/reports/gwm-cluster/silverglass").apply { mkdirs() }
        for ((w,h) in listOf(1086 to 315, 1920 to 720, 960 to 360)) {
            val picture = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val cover = Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(103,91,146)) }
            try {
                val canvas = Canvas(picture)
                ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO, preview = true).apply {
                    layout(0,0,w,h)
                    setSnapshot(GwmVehicleData.Snapshot(64f,"D",null,null,23f,SystemClock.elapsedRealtime()))
                    setGuidance(ClusterTurnGuidance(3,0,400,"Harbour Road", remainingSeconds=840L,
                         remainingMeters=8200L, arrivalEpochSeconds=1_800_000_000L))
                    setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Sample track", artist="Sample artist",
                        durationMillis=200_000L,elapsedMillis=95_000L),cover))
                    draw(canvas)
                }
                File(out,"silverglass-$w-route-fixture.png").outputStream().use {
                    assertTrue(picture.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally { cover.recycle(); picture.recycle() }
        }
    }
}
