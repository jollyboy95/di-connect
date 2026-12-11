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
class HyperDriveArtworkTest {
    @Test fun approvedHyperDriveKeepsOwnGalleryAndWindow() {
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.HYPER_DRIVE))
        assertEquals(ClusterTheme.Layout.HYPER_DRIVE, theme.layout)
        assertNotEquals(ClusterTheme.Layout.SIG_HYPERDRIVE, theme.layout)
        assertTrue(theme.requiresAttachedMap && theme.projectionWindow.safeContent?.valid == true)
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(R.drawable.gallery_concept_hyper_drive,
            ClusterThemeGalleryArtwork.drawableFor(theme.id, ClusterConnection.ANDROID_AUTO))
        assertEquals(null, ClusterThemeGalleryArtwork.drawableFor(theme.id, ClusterConnection.CARPLAY))
    }

    @Test fun nativeHyperDriveUsesRealDataAndPreservesMapAndConservativeFactoryClearance() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.HYPER_DRIVE))
        val stage = HyperDriveDashboard.STAGE
        val guide = ClusterTurnGuidance(0, 0, -1, "Harbour Road", arrivalText = "11:22 pm")
        val completeGuide = guide.copy(icon = 3, distanceMeters = 420, remainingSeconds = 840L,
            remainingMeters = 8200L)
        val cover = Bitmap.createBitmap(80,80,Bitmap.Config.ARGB_8888).apply { eraseColor(0xffce5c54.toInt()) }
        val media = ClusterMusicState.Snapshot(CarPlayNowPlaying(title = "Night Drive", artist = "Coastline",
            durationMillis = 222_000L, elapsedMillis = 88_000L, playing = true), cover)
        val out = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        for ((w,h) in listOf(1920 to 720, 960 to 360, 1086 to 299)) {
            val matrix = stage.transform(w.toFloat(),h.toFloat())
            val map = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val position = RectF(500f, 168f, 524f, 186f).also { matrix.mapRect(it) }
            val credit = RectF(776f, 245f, 836f, 253f).also { matrix.mapRect(it) }
            Canvas(map).apply {
                ClusterThemePreview.drawMap(this,w.toFloat(),h.toFloat(),theme.projectionWindow)
                val paint = Paint().apply { color = Color.YELLOW }
                drawRect(position,paint) // fixture visibility targets, not labels in the live app
                drawRect(credit,paint)
            }
            val initial = GwmVehicleData.Snapshot(64f,null,null,null,23f,SystemClock.elapsedRealtime())
            fun frame(g: ClusterTurnGuidance?, active: Boolean = false, preview: Boolean = true,
                speed: Float = 64f): Bitmap = map.copy(Bitmap.Config.ARGB_8888,true).apply {
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview = preview).let {
                    it.layout(0,0,w,h)
                    if (active) {
                        it.setSnapshot(initial.copy(speedKph = speed))
                        it.setPreviewMusic(media)
                    }
                    it.setGuidance(g)
                    it.draw(Canvas(this))
                }
            }
            val full = frame(completeGuide,true)
            val partial = frame(guide)
            val etaOnly = frame(guide.copy(road = ""))
            val empty = frame(null)
            val mismatch = frame(completeGuide,true,false)
            val threeDigits = frame(completeGuide,true,speed = 188f)
            val mask = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val outline = HyperDriveDashboard.opening().apply { transform(matrix) }
            Canvas(mask).apply {
                val save = save()
                clipPath(outline)
                drawColor(Color.WHITE)
                restoreToCount(save)
                drawPath(outline, Paint().apply {
                    color = Color.BLACK
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                })
            }
            val allowed = IntArray(w*h).also { mask.getPixels(it,0,w,0,0,w,h) }
            val original = IntArray(w*h).also { map.getPixels(it,0,w,0,0,w,h) }
            val rendered = IntArray(w*h).also { full.getPixels(it,0,w,0,0,w,h) }
            val invalid = allowed.indices.firstOrNull { allowed[it] == Color.WHITE && original[it] != rendered[it] }
            assertEquals("Only the optical map edge may blend with the foreground: " +
                invalid?.let { "${it % w},${it / w}" }, null, invalid)
            mismatch.getPixels(rendered,0,w,0,0,w,h)
            assertTrue("Mismatch leaves the attached provider undisturbed",original.contentEquals(rendered))
            assertEquals(Color.YELLOW,full.getPixel(position.centerX().toInt(),position.centerY().toInt()))
            assertEquals(Color.YELLOW,full.getPixel(credit.centerX().toInt(),credit.centerY().toInt()))

            fun changed(a: Bitmap, b: Bitmap, rect: RectF): Boolean {
                matrix.mapRect(rect)
                return rect.top.toInt().coerceIn(0,h).until(rect.bottom.toInt().coerceIn(0,h)).any { y ->
                    rect.left.toInt().coerceIn(0,w).until(rect.right.toInt().coerceIn(0,w)).any { x ->
                        a.getPixel(x,y) != b.getPixel(x,y)
                    }
                }
            }
            assertTrue("Road alone remains available without inventing an arrow or distance",
                changed(partial,etaOnly,RectF(913f,150f,1055f,181f)))
            assertTrue("Phone arrival alone remains available without inventing a duration or distance",
                changed(etaOnly,empty,RectF(916f,191f,1058f,221f)))
            assertTrue("Complete 3-digit speed fits the real indicated field",
                changed(full,threeDigits,RectF(67f,83f,184f,160f)))
            // Normalized conservative boxes from the private parked reference. No image or
            // route details are embedded, and synthetic clearance is not a hardware claim.
            val oemZones = listOf(
                RectF(.081f,.768f,.135f,.901f), RectF(.135f,.771f,.187f,.906f),
                RectF(.760f,.066f,.817f,.184f), RectF(.871f,.160f,.929f,.305f),
                RectF(.927f,.242f,.978f,.383f), RectF(.938f,.749f,.999f,.888f),
                RectF(.748f,.914f,.797f,1f), RectF(.478f,.003f,.522f,.115f),
                RectF(.619f,.010f,.671f,.14f)
            )
            for (box in oemZones) {
                val ref = RectF(box.left*stage.width,box.top*stage.height,
                    box.right*stage.width,box.bottom*stage.height)
                assertFalse("Dynamic ink overlaps protected area $box at ${w}x${h}",
                    changed(threeDigits,empty,ref))
            }
            assertEquals(0xffce5c54.toInt(),full.getPixel((w*50f/1086f).toInt(),(h*208f/299f).toInt()))
            File(out,"hyper-drive-artwork-${w}x${h}.png").outputStream().use {
                assertTrue(full.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            listOf(map,mask,full,partial,etaOnly,empty,mismatch,threeDigits).forEach(Bitmap::recycle)
        }
        cover.recycle()
    }
}
