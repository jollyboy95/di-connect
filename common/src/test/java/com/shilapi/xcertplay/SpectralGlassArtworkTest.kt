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
class SpectralGlassArtworkTest {
    @Test fun spectralGlassIsSeparateAndPreservesProviderAndWarnings() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.SPECTRAL_GLASS))
        assertEquals(ClusterTheme.Layout.SPECTRAL_GLASS,theme.layout)
        assertTrue(theme.requiresAttachedMap && theme.projectionWindow.safeContent?.valid == true)
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(R.drawable.gallery_concept_spectral_glass,
            ClusterThemeGalleryArtwork.drawableFor(theme.id,ClusterConnection.ANDROID_AUTO))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(theme.id,ClusterConnection.CARPLAY))

        val stage = SpectralGlassDashboard.STAGE
        val sample = ClusterTurnGuidance(3,0,600,"Harbour Road")
        val cover = Bitmap.createBitmap(72,72,Bitmap.Config.ARGB_8888).apply { eraseColor(0xff813fd2.toInt()) }
        val music = ClusterMusicState.Snapshot(CarPlayNowPlaying(title = "Weightless",artist = "Åvale",
            durationMillis = 213_000L,elapsedMillis = 88_000L,playing = true),cover)
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        val factory = listOf(
            RectF(.081f,.768f,.135f,.901f), RectF(.135f,.771f,.187f,.906f),
            RectF(.760f,.066f,.817f,.184f), RectF(.871f,.160f,.929f,.305f),
            RectF(.927f,.242f,.978f,.383f), RectF(.938f,.749f,.999f,.888f),
            RectF(.748f,.914f,.797f,1f), RectF(.478f,.003f,.522f,.115f),
            RectF(.619f,.010f,.671f,.14f)
        )
        for ((w,h) in listOf(1920 to 720,960 to 360,1024 to 300)) {
            val matrix = stage.transform(w.toFloat(),h.toFloat())
            val source = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val position = RectF(528f,174f,546f,187f).also { matrix.mapRect(it) }
            val attribution = RectF(660f,236f,704f,244f).also { matrix.mapRect(it) }
            Canvas(source).apply {
                ClusterThemePreview.drawMap(this,w.toFloat(),h.toFloat(),theme.projectionWindow)
                val marker = Paint().apply { color = Color.YELLOW }
                drawRect(position,marker)
                drawRect(attribution,marker)
            }
            val snapshot = GwmVehicleData.Snapshot(102f,null,null,null,null,SystemClock.elapsedRealtime())
            fun frame(g: ClusterTurnGuidance?, present: Boolean = false, preview: Boolean = true,
                speed: Float = 102f, telemetry: Boolean = false): Bitmap = source.copy(Bitmap.Config.ARGB_8888,true).apply {
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=preview).let {
                    it.layout(0,0,w,h)
                    if (present) {
                        it.setSnapshot(snapshot.copy(speedKph=speed, odometerKm=12_600f.takeIf { telemetry },
                            fuelPercent=67f.takeIf { telemetry },rangeKm=410f.takeIf { telemetry }))
                        it.setPreviewMusic(music)
                    }
                    it.setGuidance(g)
                    it.draw(Canvas(this))
                }
            }
            val active = frame(sample,true)
            val withReadouts = frame(sample,true,telemetry=true)
            val partial = frame(sample.copy(icon=0,distanceMeters=-1))
            val empty = frame(null)
            val unmatched = frame(sample,true,preview=false)
            val zero = frame(sample,true,speed=0f)
            val mask = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val opening = SpectralGlassDashboard.opening().apply { transform(matrix) }
            Canvas(mask).apply {
                val save = save()
                clipPath(opening)
                drawColor(Color.WHITE)
                restoreToCount(save)
                drawPath(opening,Paint().apply {
                    color = Color.BLACK
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                })
            }
            val n = w*h
            val baseline = IntArray(n).also { source.getPixels(it,0,w,0,0,w,h) }
            val pixels = IntArray(n).also { active.getPixels(it,0,w,0,0,w,h) }
            val keep = IntArray(n).also { mask.getPixels(it,0,w,0,0,w,h) }
            val collision = keep.indices.firstOrNull { keep[it] == Color.WHITE && baseline[it] != pixels[it] }
            assertNull("App decor/data cannot modify interior provider pixel " +
                collision?.let { "${it % w},${it / w}" },collision)
            unmatched.getPixels(pixels,0,w,0,0,w,h)
            assertTrue("A mismatched map is left untouched",baseline.contentEquals(pixels))
            assertEquals(Color.YELLOW,active.getPixel(position.centerX().toInt(),position.centerY().toInt()))
            assertEquals(Color.YELLOW,active.getPixel(attribution.centerX().toInt(),attribution.centerY().toInt()))

            fun changed(a: Bitmap,b: Bitmap,box: RectF): Boolean {
                matrix.mapRect(box)
                return box.top.toInt().coerceIn(0,h).until(box.bottom.toInt().coerceIn(0,h)).any { y ->
                    box.left.toInt().coerceIn(0,w).until(box.right.toInt().coerceIn(0,w)).any { x ->
                        a.getPixel(x,y) != b.getPixel(x,y)
                    }
                }
            }
            assertTrue("A road name alone remains visible",changed(partial,empty,RectF(861f,145f,1000f,181f)))
            assertTrue("Zero and three digits both render",changed(active,zero,RectF(83f,80f,243f,171f)))
            assertTrue("Odometer uses the first line",changed(active,withReadouts,RectF(76f,202f,243f,216f)))
            assertTrue("Fuel and range each have independent room",changed(active,withReadouts,RectF(75f,216f,150f,230f)) &&
                changed(active,withReadouts,RectF(151f,216f,244f,230f)))
            assertFalse("Vehicle readouts don't change the map, navigation or music",
                changed(active,withReadouts,RectF(303f,14f,1021f,289f)))
            for (zone in factory) {
                fun box() = RectF(zone.left*stage.width,zone.top*stage.height,
                    zone.right*stage.width,zone.bottom*stage.height)
                assertFalse("Dynamic ink enters padded OEM box $zone at ${w}x${h}",
                    changed(active,empty,box()) || changed(zero,empty,box()) || changed(active,withReadouts,box()))
            }
            assertEquals(0xff813fd2.toInt(),active.getPixel((w*865f/1024f).toInt(),(h*216f/300f).toInt()))
            File(output,"spectral-glass-artwork-${w}x${h}.png").outputStream().use {
                assertTrue(withReadouts.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            listOf(source,mask,active,withReadouts,partial,empty,unmatched,zero).forEach(Bitmap::recycle)
        }
        cover.recycle()
    }
}
