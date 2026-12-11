package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class OneDriveArtworkTest {
    @Test fun realVehicleReadoutsSurviveWithoutMusicAndDoNotCoverOtherLayers() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.ONE_DRIVE))
        val out = File("build/reports/gwm-cluster/one-drive-vehicle").apply { mkdirs() }
        val blank = GwmVehicleData.Snapshot(64f, "D", null, null, 23f, SystemClock.elapsedRealtime())
        val known = blank.copy(odometerKm = 12_600f, fuelPercent = 67f, rangeKm = 410f)
        val invalid = blank.copy(odometerKm = Float.NaN, fuelPercent = 101f, rangeKm = -1f)
        val music = ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Sample track",artist="Sample artist",playing=true))
        val saved = AirPlayPersistence.loadGwmMusicCard(app)
        val savedDirections = ClusterThemeStore.directionsCard(app)
        try {
            ClusterThemeStore.setDirectionsCard(app,true)
            for ((w,h) in listOf(1920 to 720,960 to 360)) {
                val matrix=OneDriveDashboard.STAGE.transform(w.toFloat(),h.toFloat())
                val stage=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                    ClusterThemePreview.drawMap(Canvas(this),w.toFloat(),h.toFloat(),theme.projectionWindow)
                }
                fun frame(readings: GwmVehicleData.Snapshot, track: Boolean = false, enabled: Boolean = true) =
                    stage.copy(Bitmap.Config.ARGB_8888,true).apply {
                        AirPlayPersistence.saveGwmMusicCard(app,enabled)
                        val canvas = Canvas(this)
                        ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO).apply {
                            layout(0,0,w,h)
                            setMapWindow(theme.projectionWindow)
                            setSnapshot(readings)
                            setGuidance(ClusterTurnGuidance(3,0,400,"Harbour Road",remainingSeconds=840L,remainingMeters=8200L))
                            if (track) setPreviewMusic(music)
                            draw(canvas)
                        }
                    }
                val none=frame(blank)
                val actual=frame(known)
                val rejected=frame(invalid)
                val withMusic=frame(known,true)
                val musicOff=frame(known,true,false)
                val zero=frame(blank.copy(fuelPercent=0f))
                try {
                    fun identical(a:Bitmap,b:Bitmap,l:Float,t:Float,r:Float,bottom:Float):Boolean {
                        val box=RectF(l,t,r,bottom); matrix.mapRect(box)
                        return (box.top.toInt() until box.bottom.toInt()).all { y ->
                            (box.left.toInt() until box.right.toInt()).all { x -> a.getPixel(x,y)==b.getPixel(x,y) }
                        }
                    }
                    assertFalse(identical(none,actual,742f,197f,862f,216f))
                    assertFalse(identical(none,actual,865f,197f,937f,216f))
                    assertFalse(identical(none,actual,946f,197f,1052f,216f))
                    assertFalse(identical(none,zero,865f,197f,937f,216f))
                    assertTrue(identical(none,rejected,735f,197f,1053f,216f))
                    assertTrue(identical(actual,withMusic,735f,197f,1053f,216f))
                    assertTrue(identical(actual,musicOff,735f,197f,1053f,216f))
                    assertTrue(identical(none,actual,152f,20f,690f,293f))
                    assertTrue(identical(none,actual,697f,25f,1071f,190f))
                    assertTrue(identical(none,actual,710f,218f,1070f,307f))
                    assertFalse(identical(actual,withMusic,813f,220f,991f,279f))
                    for ((name,image) in listOf("no-track" to actual,"with-track" to withMusic,"no-data" to none)) {
                        File(out,"one-drive-$w-$name.png").outputStream().use {
                            assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it))
                        }
                    }
                } finally {
                    listOf(stage,none,actual,rejected,withMusic,musicOff,zero).forEach(Bitmap::recycle)
                }
            }
        } finally {
            AirPlayPersistence.saveGwmMusicCard(app,saved)
            ClusterThemeStore.setDirectionsCard(app,savedDirections)
        }
    }

    @Test fun oneDriveUsesOriginalBaysIndependentLiveContentAndProtectedMap() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.ONE_DRIVE))
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertTrue(theme.projectionWindow.safeContent?.valid == true)
        val stage = OneDriveDashboard.STAGE
        val guide = ClusterTurnGuidance(0, 0, -1, "Harbour Road", arrivalText = "11:22 pm")
        val cover = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply { eraseColor(0xffd98251.toInt()) }
        val media = ClusterMusicState.Snapshot(CarPlayNowPlaying(
            title = "City Lights", artist = "Coastline", durationMillis = 204_000L,
            elapsedMillis = 88_000L, playing = true), cover)
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        for ((w,h) in listOf(1920 to 720, 960 to 360, 1086 to 313)) {
            val matrix = stage.transform(w.toFloat(),h.toFloat())
            val source = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            ClusterThemePreview.drawMap(Canvas(source), w.toFloat(), h.toFloat(), theme.projectionWindow)
            val opening = OneDriveDashboard.opening().apply { transform(matrix) }
            val mask = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            Canvas(mask).apply {
                val saved = save()
                clipPath(opening)
                drawColor(Color.WHITE)
                restoreToCount(saved)
                val opaque = Paint().apply { color = Color.BLACK }
                val clock = OneDriveDashboard.clockChip()
                matrix.mapRect(clock)
                clock.inset(-3f,-3f)
                drawRect(clock,opaque)
                opaque.style = Paint.Style.STROKE
                opaque.strokeWidth = 4f
                drawPath(opening, opaque)
            }
            val telemetry = GwmVehicleData.Snapshot(64f, null, null, null, 23f, SystemClock.elapsedRealtime())
            fun frame(g: ClusterTurnGuidance?, active: Boolean = false, preview: Boolean = true,
                speed: Float = 64f): Bitmap = source.copy(Bitmap.Config.ARGB_8888,true).apply {
                    ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview = preview).let {
                        it.layout(0,0,w,h)
                        if (active) {
                            it.setSnapshot(telemetry.copy(speedKph = speed))
                            it.setPreviewMusic(media)
                        }
                        it.setGuidance(g)
                        it.draw(Canvas(this))
                    }
                }
            val finished = frame(guide,true)
            val etaOnly = frame(guide.copy(road = ""))
            val empty = frame(null)
            val mismatch = frame(guide,true,false)
            val complete = frame(guide.copy(icon = 3, distanceMeters = 400,
                remainingSeconds = 840L, remainingMeters = 8200L), true)
            val threeDigits = frame(guide,true,speed = 188f)
            val provider = IntArray(w*h)
            source.getPixels(provider,0,w,0,0,w,h)
            val allowed = IntArray(provider.size)
            mask.getPixels(allowed,0,w,0,0,w,h)
            val framed = IntArray(provider.size)
            finished.getPixels(framed,0,w,0,0,w,h)
            val corruption = allowed.indices.firstOrNull { i -> allowed[i] == Color.WHITE && provider[i] != framed[i] }
            assertEquals("One Drive changed a live map pixel at " +
                corruption?.let { "${it % w},${it / w}" }, null, corruption)
            mismatch.getPixels(framed,0,w,0,0,w,h)
            assertTrue("A mismatched provider must not be covered", provider.contentEquals(framed))

            fun changed(a: Bitmap, b: Bitmap, rect: RectF): Boolean {
                matrix.mapRect(rect)
                return rect.top.toInt().until(rect.bottom.toInt()).any { y ->
                    rect.left.toInt().until(rect.right.toInt()).any { x -> a.getPixel(x,y) != b.getPixel(x,y) }
                }
            }
            assertTrue("Road survives absent turn icon and distance",
                changed(finished, etaOnly, RectF(552f,132f,681f,175f)))
            assertTrue("Provider ETA survives absent duration/distance",
                changed(etaOnly, empty, RectF(521f,207f,661f,255f)))
            assertFalse("Dynamic information must not enter the lower centred telltale slot",
                changed(finished, empty, RectF(485f,279f,627f,307f)))
            assertFalse("Dynamic information must leave the right warning row alone",
                changed(threeDigits, empty, RectF(998f,57f,1070f,138f)))
            assertTrue("Real speed changes are rendered in the violet bay",
                changed(threeDigits, finished, RectF(796f,65f,975f,147f)))
            assertEquals(0xffd98251.toInt(), finished.getPixel((w*780f/1086f).toInt(),(h*248f/313f).toInt()))
            File(output,"one-drive-artwork-${w}x${h}.png").outputStream().use {
                assertTrue(complete.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            listOf(source,mask,finished,etaOnly,empty,mismatch,complete,threeDigits).forEach(Bitmap::recycle)
        }
        cover.recycle()
    }
}
