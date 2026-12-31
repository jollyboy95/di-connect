package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.andrerinas.openheadunit.DiConnectViews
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
@Config(sdk=[33],manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ApprovedRibbonsTest {
    private val app=RuntimeEnvironment.getApplication()
    private val provider=Color.rgb(18,58,47)
    private val turn=ClusterTurnGuidance(3,0,300,"Pacific Highway towards Newcastle",
        remainingSeconds=660L,remainingMeters=7200L,arrivalText="5:42 pm")
    private fun snapshot(speed:Float?=54f,amps:Float?=0f,odo:Float?=34868f)=
        GwmVehicleData.Snapshot(speed,"D",58f,612f,26f,SystemClock.elapsedRealtime(),odo,amps,1800f)
    private fun render(theme:ClusterTheme,connection:ClusterConnection,width:Int,
        data:GwmVehicleData.Snapshot?,guidance:ClusterTurnGuidance?=null,playing:Boolean=false,
        progress:Boolean=true,background:Int=provider):Bitmap {
        val height=width*3/8
        val view=ThemedClusterView(app,theme,connection,preview=false,h7FuelDoorLeft=true)
        view.layout(0,0,width,height);view.setSnapshot(data);view.setGuidance(guidance)
        if(playing) view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(
            title="A long current song title for the music card",artist="Golden Hour",
            playing=false,durationMillis=if(progress)240000L else null,
            elapsedMillis=if(progress)102000L else null)))
        return Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888).also {
            it.eraseColor(background);view.draw(Canvas(it))
        }
    }
    private fun diff(a:Bitmap,b:Bitmap,x0:Int,y0:Int,x1:Int,y1:Int):Int {
        var n=0; val s=a.width/960
        for (y in y0*s until y1*s) for(x in x0*s until x1*s)
            if(a.getPixel(x,y)!=b.getPixel(x,y)) n++
        return n
    }

    @Test fun neonClockAndTemperatureKeepDarkEdgesOnWhiteMaps() {
        val theme = requireNotNull(ClusterThemes.byId("neon-ribbon"))
        for (connection in ClusterConnection.entries) for (scale in 1..2) {
            val image = render(theme, connection, 960 * scale, snapshot(), background = Color.WHITE)
            for (end in listOf(865, 934)) {
                var dark = 0
                for (x in (end - 36) * scale until end * scale) for (y in 10 * scale until 28 * scale) {
                    val pixel = image.getPixel(x, y)
                    if (maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)) < 120) dark++
                }
                assertTrue("$connection x$scale edge at $end: $dark", dark > 20 * scale * scale)
            }
            image.recycle()
        }
    }

    @Test fun bothBuiltInsRetainRealMapsAndConnectionSpecificGuidance() {
        AirPlayPersistence.saveGwmMusicCard(app,true)
        for(id in listOf("ribbon","neon-ribbon")) for(w in listOf(960,1920)) {
            val theme=requireNotNull(ClusterThemes.byId(id))
            assertEquals(DiConnectViews.MapWindow.FULL,theme.projectionWindow)
            val s=w/960
            for(c in listOf(ClusterConnection.ANDROID_AUTO,ClusterConnection.CARPLAY)) {
                assertTrue(theme.availableFor(c))
                ClusterThemeStore.setDirectionsCard(app,false)
                val off=render(theme,c,w,snapshot(odo=null),turn,true)
                val absent=render(theme,c,w,snapshot(odo=null),null,true)
                val guideChanges=diff(off,absent,305,7,430,32)
                if(c==ClusterConnection.CARPLAY) assertTrue(guideChanges>20)
                else assertEquals(0,guideChanges)
                ClusterThemeStore.setDirectionsCard(app,true)
                val active=render(theme,c,w,snapshot(),turn,true)
                assertTrue(diff(active,absent,305,7,430,32)>20)
                assertTrue(diff(active,off,250,329,420,349)>20)
                val invalid=render(theme,c,w,snapshot(odo=Float.NaN),turn,true)
                assertEquals(0,diff(invalid,off,250,329,420,349))
                for((x,y) in listOf(360 to 140,480 to 173,570 to 240,40 to 266,920 to 341,958 to 358))
                    assertEquals("$id $c map ($x,$y)",provider,active.getPixel(x*s,y*s))
                for ((l, top, r, bottom) in listOf(listOf(0,253,65,279), listOf(850,315,960,360),
                    listOf(900,269,960,320), listOf(440,130,520,245))) {
                    for (y in top*s until bottom*s) for (x in l*s until r*s)
                        if (active.getPixel(x,y) != provider) throw AssertionError("$id $c covered map at $x,$y")
                }
                // Both clearances flow into a curved edge beyond the old square corners.
                for ((x,y) in listOf(8 to 235, 12 to 292, 940 to 300, 900 to 350))
                    assertEquals(provider, active.getPixel(x*s,y*s))
                val noDuration=render(theme,c,w,snapshot(),turn,true,false)
                assertTrue(diff(active,noDuration,715,311,907,320)>20)
                val noTurn=render(theme,c,w,snapshot(),turn.copy(icon=0),true)
                assertEquals(0,diff(noTurn,render(theme,c,w,snapshot(),null,true),305,7,430,32))
                val out=File("build/reports/gwm-cluster/approved-ribbons").apply { mkdirs() }
                val fixtureView=ThemedClusterView(app,theme,c,preview=false,h7FuelDoorLeft=true)
                fixtureView.layout(0,0,w,w*3/8);fixtureView.setSnapshot(snapshot(amps=85f))
                fixtureView.setGuidance(turn)
                fixtureView.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Golden Hour",artist="Lissa",
                    playing=false,durationMillis=240000L,elapsedMillis=102000L)))
                val fixture=Bitmap.createBitmap(w,w*3/8,Bitmap.Config.ARGB_8888)
                val canvas=Canvas(fixture)
                ClusterThemePreview.drawMap(canvas,w.toFloat(),(w*3/8).toFloat(),theme.projectionWindow)
                fixtureView.draw(canvas)
                File(out,"$id-${c.name}-$w-fixture.png").outputStream().use {
                    assertTrue(fixture.compress(Bitmap.CompressFormat.PNG,100,it))
                }
                listOf(off,absent,active,invalid,noDuration,noTurn,fixture).forEach { it.recycle() }
            }
        }
        ClusterThemeStore.setDirectionsCard(app,false)
    }

    @Test fun liveEnergyAndTicksRespondWithoutDecorativeFalseReadings() {
        for(id in listOf("ribbon","neon-ribbon")) for(w in listOf(960,1920)) {
            val theme=requireNotNull(ClusterThemes.byId(id))
            val c=ClusterConnection.ANDROID_AUTO
            val cx=if(id=="ribbon")151 else 156; val cy=if(id=="ribbon")173 else 163
            val zero=render(theme,c,w,snapshot(amps=0f))
            val missing=render(theme,c,w,snapshot(amps=null))
            val positive=render(theme,c,w,snapshot(amps=1000f))
            val negative=render(theme,c,w,snapshot(amps=-1000f))
            // Narrow left-side annuli isolate the four outer and three inner bands.
            assertEquals(0,diff(zero,missing,cx-91,cy-3,cx-68,cy+3))
            assertTrue(diff(zero,positive,cx-91,cy-3,cx-78,cy+3)>0)
            assertEquals(0,diff(zero,negative,cx-91,cy-3,cx-78,cy+3))
            assertTrue(diff(zero,negative,cx-77,cy-3,cx-68,cy+3)>0)
            assertEquals(0,diff(zero,positive,cx-77,cy-3,cx-68,cy+3))
            val fast=render(theme,c,w,snapshot(speed=190f))
            assertTrue(diff(zero,fast,cx-99,cy-92,cx-30,cy-40)>0)
            listOf(zero,missing,positive,negative,fast).forEach { it.recycle() }
        }
    }

    @Test fun existingDownloadedThemesStayOnTheLegacyRenderer() {
        // Actual catalogue blob bea6b171ce0fab5ae9ac89a0a696cc7a339f9e8d.
        val imported=ThemePacks.parse("""{"themes":[{"id":"silver-ribbon","name":"Silver Ribbon","category":"luxury","layout":"ribbons","panel":"frost","face":"serif","text":"#F6F6F8","accent":"#E8E8EE","charge":"#8FA6C8","surface":"#A60E1016"},{"id":"studio-vaporwave","name":"Vaporwave","category":"night","layout":"ribbons","panel":"aurora","speed":"italic","flow":"led","face":"sans","text":"#FFF1FF","secondary":"#DCC2F4","accent":"#FF58D5","charge":"#62F5E2","surface":"#C51B0D31","edge":"#C0E47BFF"}]}""")
        assertEquals(listOf("pack-silver-ribbon","pack-studio-vaporwave"),imported.map{it.id})
        for(theme in imported) for(c in listOf(ClusterConnection.ANDROID_AUTO,ClusterConnection.CARPLAY)) {
            assertEquals(ClusterTheme.Layout.RIBBONS,theme.layout)
            assertEquals(DiConnectViews.MapWindow.FULL,theme.projectionWindow)
            val b=render(theme,c,960,snapshot())
            // The original renderer has no right-side artwork capsule if idle.
            assertEquals(provider,b.getPixel(850,290))
            assertNotEquals(provider,b.getPixel(158,161))
            b.recycle()
        }
    }
}
