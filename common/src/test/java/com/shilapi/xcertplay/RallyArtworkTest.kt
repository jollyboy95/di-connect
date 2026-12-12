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
class RallyArtworkTest {
    @Test fun rallyWorksRendersItsOwnLiveDataAndLeavesProviderAndWarningsClear() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.RALLY_WORKS))
        assertEquals(ClusterTheme.Layout.RALLY_WORKS,theme.layout)
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertTrue(theme.projectionWindow.safeContent?.valid == true)
        assertEquals(R.drawable.gallery_concept_rally_works,
            ClusterThemeGalleryArtwork.drawableFor(theme.id,ClusterConnection.ANDROID_AUTO))

        val stage = RallyArtworkDashboard.STAGE
        val roadOnly = ClusterTurnGuidance(0,0,-1,"Harbour Road")
        val route = roadOnly.copy(icon=3,distanceMeters=400)
        val cover = Bitmap.createBitmap(36,36,Bitmap.Config.ARGB_8888)
            .apply { eraseColor(0xffc26846.toInt()) }
        val music = ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Coastal Drive",artist="Juniper",
            durationMillis=268_000L,elapsedMillis=156_000L,playing=true),cover)
        val boxes = listOf(
            RectF(.081f,.768f,.135f,.901f), RectF(.135f,.771f,.187f,.906f),
            RectF(.760f,.066f,.817f,.184f), RectF(.871f,.160f,.929f,.305f),
            RectF(.927f,.242f,.978f,.383f), RectF(.938f,.749f,.999f,.888f),
            RectF(.748f,.914f,.797f,1f), RectF(.478f,.003f,.522f,.115f),
            RectF(.619f,.010f,.671f,.14f), RectF(.448f,.891f,.578f,.97f)
        )
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        for ((w,h) in listOf(1920 to 720,960 to 360,1024 to 306)) {
            val matrix = stage.transform(w.toFloat(),h.toFloat())
            val source = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val marker = RectF(286f,185f,300f,200f).also { matrix.mapRect(it) }
            val credit = RectF(456f,216f,499f,224f).also { matrix.mapRect(it) }
            Canvas(source).apply {
                ClusterThemePreview.drawMap(this,w.toFloat(),h.toFloat(),theme.projectionWindow)
                val target = Paint().apply { color = Color.YELLOW }
                drawRect(marker,target)
                drawRect(credit,target)
            }
            val sample = GwmVehicleData.Snapshot(64f,null,72f,640f,null,SystemClock.elapsedRealtime(),
                batteryCurrentA=-144f)
            fun frame(g: ClusterTurnGuidance?, populated: Boolean = false, preview: Boolean = true,
                speed: Float = 64f): Bitmap = source.copy(Bitmap.Config.ARGB_8888,true).apply {
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=preview).let {
                    it.layout(0,0,w,h)
                    if (populated) {
                        it.setSnapshot(sample.copy(speedKph=speed))
                        it.setPreviewMusic(music)
                    }
                    it.setGuidance(g)
                    it.draw(Canvas(this))
                }
            }
            val live = frame(route,true)
            val empty = frame(null)
            val partial = frame(roadOnly)
            val mismatch = frame(route,true,preview=false)
            val over = frame(route,true,speed=188f)
            val mask = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val opening = RallyArtworkDashboard.opening().apply { transform(matrix) }
            Canvas(mask).apply {
                val save = save()
                clipPath(opening)
                drawColor(Color.WHITE)
                restoreToCount(save)
                drawPath(opening,Paint().apply {
                    color = Color.BLACK
                    style = Paint.Style.STROKE
                    strokeWidth = 5f
                })
            }
            val size = w*h
            val original = IntArray(size).also { source.getPixels(it,0,w,0,0,w,h) }
            val finished = IntArray(size).also { live.getPixels(it,0,w,0,0,w,h) }
            val keep = IntArray(size).also { mask.getPixels(it,0,w,0,0,w,h) }
            assertNull("Provider stays intact inside the slanted outline",
                keep.indices.firstOrNull { keep[it] == Color.WHITE && original[it] != finished[it] })
            mismatch.getPixels(finished,0,w,0,0,w,h)
            assertTrue("Mismatched provider is not covered",original.contentEquals(finished))
            assertEquals(Color.YELLOW,live.getPixel(marker.centerX().toInt(),marker.centerY().toInt()))
            assertEquals(Color.YELLOW,live.getPixel(credit.centerX().toInt(),credit.centerY().toInt()))

            fun changed(a: Bitmap,b: Bitmap,rect: RectF): Boolean {
                matrix.mapRect(rect)
                return rect.top.toInt().coerceIn(0,h).until(rect.bottom.toInt().coerceIn(0,h)).any { y ->
                    rect.left.toInt().coerceIn(0,w).until(rect.right.toInt().coerceIn(0,w)).any { x ->
                        a.getPixel(x,y) != b.getPixel(x,y)
                    }
                }
            }
            assertTrue("An available road name does not need fake icon or distance",
                changed(partial,empty,RectF(55f,12f,314f,37f)))
            assertTrue("Real fuel and range stay visible",changed(live,empty,RectF(205f,265f,447f,287f)))
            assertTrue("Speed accepts three-digit readings",changed(live,over,RectF(717f,75f,890f,167f)))
            assertTrue("Real signed battery current lights the horizontal power bar",
                changed(live,empty,RectF(770f,220f,937f,237f)))
            assertEquals(0xffc26846.toInt(),live.getPixel((w*842f/1024f).toInt(),(h*275f/306f).toInt()))
            for (b in boxes) {
                val reference = RectF(b.left*stage.width,b.top*stage.height,b.right*stage.width,b.bottom*stage.height)
                assertFalse("Dynamic Rally ink enters padded stock box $b at ${w}x${h}",
                    changed(over,empty,reference))
            }
            File(output,"rally-artwork-${w}x${h}.png").outputStream().use {
                assertTrue(live.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            listOf(source,mask,live,empty,partial,mismatch,over).forEach(Bitmap::recycle)
        }
        cover.recycle()
    }
}
