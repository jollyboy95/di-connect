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
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FifthBatchRouteFixtureTest {
    @Test fun rendererProofAtOriginalAndNativePanelAspects() {
        val app = RuntimeEnvironment.getApplication()
        val report = File("build/reports/gwm-cluster/fifth-batch").apply { mkdirs() }
        for ((themeId, authored) in listOf(ClusterThemes.NOCTURNE_GREEN to (1086 to 279),
            ClusterThemes.NOCTURNE_LAVENDER to (1086 to 298),
            ClusterThemes.OPAL_TOURER to (1024 to 331), ClusterThemes.RALLY_WORKS to (1024 to 306))) {
            val theme = requireNotNull(ClusterThemes.byId(themeId))
            for ((w,h) in listOf(authored,1920 to 720,960 to 360)) {
                val image = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                val cover = Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.rgb(85,93,107))
                }
                try {
                    val canvas = Canvas(image)
                    ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                    ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=true).apply {
                        layout(0,0,w,h)
                        setSnapshot(GwmVehicleData.Snapshot(
                            if (themeId == ClusterThemes.RALLY_WORKS) 108f else 64f,
                            "D",67f,410f,23f,SystemClock.elapsedRealtime(),
                            odometerKm=12600f,batteryCurrentA=-14f,engineRpm=2600f))
                        setGuidance(ClusterTurnGuidance(3,0,450,"Harbour Road",remainingSeconds=840L,
                            remainingMeters=8200L,arrivalEpochSeconds=1_800_000_000L))
                        setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Sample track",
                            artist="Sample artist",durationMillis=210_000L,elapsedMillis=90_000L),cover))
                        draw(canvas)
                    }
                    File(report,"$themeId-${w}x$h-route-fixture.png").outputStream().use {
                        assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it))
                    }
                } finally { image.recycle(); cover.recycle() }
            }
        }
    }
}
