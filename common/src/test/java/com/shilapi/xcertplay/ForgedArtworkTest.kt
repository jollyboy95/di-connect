package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class ForgedArtworkTest {
    @Test fun approvedForgedKeepsExistingGalleryAndDrawsDataWithoutOverlappingStockBounds() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.FORGED_TOURING))
        assertEquals(ClusterTheme.Layout.FORGED_TOURING,theme.layout)
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertTrue(theme.projectionWindow.safeContent?.valid == true)
        assertTrue(theme.projectionWindow.nativePixelViewport)
        assertEquals(R.drawable.gallery_concept_forged_touring,
            ClusterThemeGalleryArtwork.drawableFor(theme.id,ClusterConnection.ANDROID_AUTO))

        val stage = ForgedArtworkDashboard.STAGE
        val roadOnly = ClusterTurnGuidance(0,0,-1,"Harbour Road")
        val cue = roadOnly.copy(icon = 3,distanceMeters = 400)
        val cover = Bitmap.createBitmap(36,36,Bitmap.Config.ARGB_8888)
            .apply { eraseColor(0xffcf9c5a.toInt()) }
        val music = ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Coastal Drive",artist="Juniper",
            durationMillis=268_000L,elapsedMillis=156_000L,playing=true),cover)
        val factory = listOf(
            RectF(.081f,.768f,.135f,.901f), RectF(.135f,.771f,.187f,.906f),
            RectF(.760f,.066f,.817f,.184f), RectF(.871f,.160f,.929f,.305f),
            RectF(.927f,.242f,.978f,.383f), RectF(.938f,.749f,.999f,.888f),
            RectF(.748f,.914f,.797f,1f), RectF(.478f,.003f,.522f,.115f),
            RectF(.619f,.010f,.671f,.14f), RectF(.448f,.891f,.578f,.97f)
        )
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        for ((w,h) in listOf(1920 to 720,960 to 360,1024 to 342)) {
            val matrix = stage.transform(w.toFloat(),h.toFloat())
            val source = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val marker = RectF(512f,192f,530f,213f).also { matrix.mapRect(it) }
            val credit = RectF(612f,242f,650f,250f).also { matrix.mapRect(it) }
            Canvas(source).apply {
                ClusterThemePreview.drawMap(this,w.toFloat(),h.toFloat(),theme.projectionWindow)
                val target = Paint().apply { color = Color.YELLOW }
                drawRect(marker,target)
                drawRect(credit,target)
            }
            val sample = GwmVehicleData.Snapshot(64f,null,72f,640f,null,
                SystemClock.elapsedRealtime(),odometerKm=35500f,batteryCurrentA=-20f)
            fun frame(g: ClusterTurnGuidance?, present: Boolean = false, preview: Boolean = true,
                speed: Float = 64f, current: Float? = -20f): Bitmap = source.copy(Bitmap.Config.ARGB_8888,true).apply {
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=preview).let {
                    it.layout(0,0,w,h)
                    if (present) {
                        it.setSnapshot(sample.copy(speedKph=speed,batteryCurrentA=current))
                        it.setPreviewMusic(music)
                    }
                    it.setGuidance(g)
                    it.draw(Canvas(this))
                }
            }
            val full = frame(cue,true)
            val withoutPower = frame(cue,true,current=null)
            val withTripSummary = frame(cue.copy(remainingSeconds=1920,remainingMeters=49320),true)
            val empty = frame(null)
            val routeOnly = frame(roadOnly)
            val beforeReconnect = frame(cue,true,preview=false)
            val over = frame(cue,true,speed=188f)
            val mask = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val opening = ForgedArtworkDashboard.opening().apply { transform(matrix) }
            Canvas(mask).apply {
                val save = save()
                clipPath(opening)
                drawColor(Color.WHITE)
                restoreToCount(save)
                drawPath(opening,Paint().apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 4f })
            }
            val n = w*h
            val original = IntArray(n).also { source.getPixels(it,0,w,0,0,w,h) }
            val rendered = IntArray(n).also { full.getPixels(it,0,w,0,0,w,h) }
            val keep = IntArray(n).also { mask.getPixels(it,0,w,0,0,w,h) }
            assertNull("Provider remains intact under the entire clear opening",
                keep.indices.firstOrNull { keep[it] == Color.WHITE && original[it] != rendered[it] })
            beforeReconnect.getPixels(rendered,0,w,0,0,w,h)
            assertTrue("Mismatched window preserves the legacy left-only fallback",
                original.indices.none { it % w >= (.25f*w).toInt() && original[it] != rendered[it] })
            assertEquals(Color.YELLOW,full.getPixel(marker.centerX().toInt(),marker.centerY().toInt()))
            assertEquals(Color.YELLOW,full.getPixel(credit.centerX().toInt(),credit.centerY().toInt()))

            fun changed(a: Bitmap,b: Bitmap,box: RectF): Boolean {
                matrix.mapRect(box)
                return box.top.toInt().coerceIn(0,h).until(box.bottom.toInt().coerceIn(0,h)).any { y ->
                    box.left.toInt().coerceIn(0,w).until(box.right.toInt().coerceIn(0,w)).any { x ->
                        a.getPixel(x,y) != b.getPixel(x,y)
                    }
                }
            }
            assertTrue("Road name does not require invented icon or distance",
                changed(routeOnly,empty,RectF(247f,284f,600f,302f)))
            assertFalse("Battery power no longer adds footer text",
                changed(full,withoutPower,RectF(200f,306f,688f,332f)))
            assertFalse("Trip time and distance do not crowd an existing turn instruction",
                changed(full,withTripSummary,RectF(205f,279f,682f,303f)))
            assertTrue("Real fuel and range go in the approved footer",
                changed(full,empty,RectF(308f,303f,458f,326f)))
            assertTrue("A live speed changes both the number and ascending scale",
                changed(over,full,RectF(27f,60f,37f,248f)) &&
                    changed(over,full,RectF(89f,91f,209f,201f)))
            for (r in factory) {
                val box = RectF(r.left*stage.width,r.top*stage.height,r.right*stage.width,r.bottom*stage.height)
                assertFalse("Rendered ink enters padded stock box $r at ${w}x${h}",changed(over,empty,box))
            }
            assertEquals(0xffcf9c5a.toInt(),full.getPixel((w*729f/1024f).toInt(),(h*288f/342f).toInt()))
            File(output,"forged-artwork-${w}x${h}.png").outputStream().use {
                assertTrue(full.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            listOf(source,mask,full,empty,routeOnly,beforeReconnect,over,withoutPower,withTripSummary).forEach(Bitmap::recycle)
        }
        cover.recycle()
    }
}
