package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.SystemClock
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33],manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdditionalVehicleReadoutsParityTest {
    @Test fun telemetryDoesNotMoveIntoMapMusicDirectionsOrFactoryMarkers() {
        val app=RuntimeEnvironment.getApplication()
        val savedMedia=AirPlayPersistence.loadGwmMusicCard(app)
        val savedNav=ClusterThemeStore.directionsCard(app)
        val slots=mapOf(
            ClusterThemes.NIGHT_SHIFT to RectF(.735f,.641f,.927f,.745f),
            ClusterThemes.SILVERGLASS to RectF(.198f,.732f,.335f,.85f),
            ClusterThemes.JUNCTION_LENS to RectF(.036f,.665f,.184f,.765f),
            ClusterThemes.NOCTURNE_GREEN to RectF(.797f,.848f,.937f,.949f),
            ClusterThemes.NOCTURNE_LAVENDER to RectF(.699f,.572f,.937f,.629f),
            ClusterThemes.OPAL_TOURER to RectF(.326f,.868f,.469f,.922f),
            ClusterThemes.RALLY_WORKS to RectF(.204f,.902f,.395f,.962f),
            ClusterThemes.PANORAMA_GT to RectF(.257f,.852f,.414f,.908f),
            ClusterThemes.TOURING_CHRONO to RectF(.160f,.643f,.300f,.764f),
            ClusterThemes.BASALT_ATLAS to RectF(.026f,.595f,.185f,.716f),
            ClusterThemes.MATERIAL_MOTION to RectF(.698f,.832f,.938f,.902f),
            ClusterThemes.HYPER_DRIVE to RectF(.041f,.161f,.182f,.275f),
            ClusterThemes.OBSIDIAN_BLADE to RectF(.802f,.681f,.937f,.855f),
        )
        val media=ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Sample track",artist="Sample artist",playing=true))
        val output=File("build/reports/gwm-cluster/vehicle-parity").apply { mkdirs() }
        try {
            ClusterThemeStore.setDirectionsCard(app,true)
            for ((id,slot) in slots) for ((w,h) in listOf(1920 to 720,960 to 360)) {
                val theme=requireNotNull(ClusterThemes.byId(id))
                val existing = id==ClusterThemes.OPAL_TOURER || id==ClusterThemes.RALLY_WORKS ||
                    id==ClusterThemes.PANORAMA_GT
                val existingRange = existing || id==ClusterThemes.TOURING_CHRONO
                val base=GwmVehicleData.Snapshot(88f,"D",52f.takeIf { existing },
                    364f.takeIf { existingRange },null,SystemClock.elapsedRealtime())
                val readings=base.copy(odometerKm=19_400f,fuelPercent=52f,rangeKm=364f)
                fun frame(a:GwmVehicleData.Snapshot, showMusic:Boolean, next:Int) =
                    Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                        val c=Canvas(this)
                        ClusterThemePreview.drawMap(c,w.toFloat(),h.toFloat(),theme.projectionWindow)
                        AirPlayPersistence.saveGwmMusicCard(app,showMusic)
                        ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO).apply {
                            layout(0,0,w,h)
                            setMapWindow(theme.projectionWindow)
                            setSnapshot(a)
                            setGuidance(ClusterTurnGuidance(3,0,next,"Harbour Road"))
                            if (showMusic) setPreviewMusic(media)
                            draw(c)
                        }
                    }
                for ((showMusic,distance) in listOf(false to 90,true to 420)) {
                    val empty=frame(base,showMusic,distance)
                    val full=frame(readings,showMusic,distance)
                    try {
                        var changed=0
                        val ap=IntArray(w*h); val bp=IntArray(w*h)
                        empty.getPixels(ap,0,w,0,0,w,h); full.getPixels(bp,0,w,0,0,w,h)
                        for (i in ap.indices) if(ap[i]!=bp[i]) {
                            val x=(i%w)/w.toFloat(); val y=(i/w)/h.toFloat()
                            // Silverglass time is dynamic; ignore only its established clock chip.
                            if(id==ClusterThemes.SILVERGLASS && x in .026f.. .159f && y in .076f.. .177f) continue
                            if(id==ClusterThemes.MATERIAL_MOTION && x in .030f.. .129f && y in .08f.. .237f) continue
                            val valid = if(id==ClusterThemes.TOURING_CHRONO) {
                                val stage=TouringChronoDashboard.STAGE
                                val (sx,sy)=TouringChronoDashboard.dialFit(w.toFloat(),h.toFloat())
                                val cx=TouringChronoDashboard.CX/stage.width
                                val cy=TouringChronoDashboard.CY/stage.height
                                slot.contains(cx+(x-cx)/sx,cy+(y-cy)/sy)
                            } else slot.contains(x,y)
                            assertTrue("$id changed non-slot pixel $x,$y",valid)
                            changed++
                        }
                        assertTrue("$id must display reported readings",changed>120)
                        File(output,"$id-$w-music-$showMusic.png").outputStream().use {
                            assertTrue(full.compress(Bitmap.CompressFormat.PNG,100,it))
                        }
                    } finally { empty.recycle(); full.recycle() }
                }
            }
        } finally {
            AirPlayPersistence.saveGwmMusicCard(app,savedMedia)
            ClusterThemeStore.setDirectionsCard(app,savedNav)
        }
    }
}
