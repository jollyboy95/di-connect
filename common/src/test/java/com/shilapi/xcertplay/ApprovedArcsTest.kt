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
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ApprovedArcsTest {
    private val app = RuntimeEnvironment.getApplication()
    private val turn = ClusterTurnGuidance(3,0,300,
        "Pacific Highway towards Newcastle and the Central Coast",
        remainingSeconds=660L,remainingMeters=7_200L,arrivalText="5:42 pm")
    private val fakeProvider = Color.rgb(18,58,47)

    @Test fun approvedArcsKeepRealMapAndConnectionSpecificDirections() {
        for (id in listOf("vector","solar")) for (width in listOf(960,1920)) {
            val theme = requireNotNull(ClusterThemes.byId(id))
            assertEquals(DiConnectViews.MapWindow.FULL,theme.projectionWindow)
            val h = width * 3 / 8
            val s = width / 960
            for (connection in listOf(ClusterConnection.ANDROID_AUTO,ClusterConnection.CARPLAY)) {
                assertTrue(theme.availableFor(connection))
                val view = ThemedClusterView(app,theme,connection,preview=false,h7FuelDoorLeft=true)
                view.layout(0,0,width,h)
                fun frame(): Bitmap = Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888).also { b ->
                    b.eraseColor(fakeProvider)
                    view.draw(Canvas(b))
                    // Provider-owned route centre and both plausible credit corners, outside our plates.
                    for ((x,y) in listOf(360 to 140,480 to 173,570 to 240,40 to 266,920 to 341,958 to 358))
                        assertEquals("$id $connection ($x,$y)",fakeProvider,b.getPixel(x*s,y*s))
                }
                ClusterThemeStore.setDirectionsCard(app,false)
                AirPlayPersistence.saveGwmMusicCard(app,true)
                view.setSnapshot(null)
                val missing=frame()
                assertNotEquals(fakeProvider,missing.getPixel(113*s,109*s))
                assertEquals(fakeProvider,missing.getPixel(760*s,157*s))
                missing.recycle()
                view.setSnapshot(GwmVehicleData.Snapshot(54f,"D",58f,523f,19f,
                    SystemClock.elapsedRealtime(),null,35f,1800f))
                view.setGuidance(turn)
                val off = frame()
                val turnPixel=off.getPixel(760*s,157*s)
                if (connection==ClusterConnection.CARPLAY) assertNotEquals(fakeProvider,turnPixel)
                else assertEquals(fakeProvider,turnPixel)
                off.recycle()
                ClusterThemeStore.setDirectionsCard(app,true)
                view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(
                    title="A long current song title for clipped layout",artist="Coastline",playing=false,
                    durationMillis=240_000L,elapsedMillis=102_000L)))
                val noOdo=frame()
                view.setSnapshot(GwmVehicleData.Snapshot(54f,"D",58f,523f,19f,
                    SystemClock.elapsedRealtime(),1234567f,35f,1800f))
                val present=frame()
                assertNotEquals(fakeProvider,present.getPixel(760*s,157*s))
                assertNotEquals(fakeProvider,present.getPixel(740*s,65*s))
                view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(
                    title="A long current song title for clipped layout",artist="Coastline",playing=false)))
                val noDuration=frame()
                var waveChanges=0
                for (y in 108*s..115*s) for (x in 763*s..815*s)
                    if (noDuration.getPixel(x,y)!=present.getPixel(x,y)) waveChanges++
                assertTrue("$id $connection missing actual progress waveform",waveChanges>24)
                noDuration.recycle()
                view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(
                    title="A long current song title for clipped layout",artist="Coastline",playing=false,
                    durationMillis=240_000L,elapsedMillis=102_000L)))

                var odoChanges=0
                for (y in 309*s..323*s) for (x in 241*s..381*s)
                    if (noOdo.getPixel(x,y)!=present.getPixel(x,y)) odoChanges++
                assertTrue("$id $connection odometer absent",odoChanges>24)
                // WideWindowStudyTest's conservative lower-left stock sign area.
                for (y in 277*s..345*s) for (x in 14*s..233*s)
                    assertEquals(noOdo.getPixel(x,y),present.getPixel(x,y))
                val out=File("build/reports/gwm-cluster/approved-arcs").apply { mkdirs() }
                val fixture=Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888)
                val canvas=Canvas(fixture)
                ClusterThemePreview.drawMap(canvas,width.toFloat(),h.toFloat(),theme.projectionWindow)
                view.draw(canvas)
                File(out,"$id-${connection.name}-$width-fixture.png").outputStream().use {
                    assertTrue(fixture.compress(Bitmap.CompressFormat.PNG,100,it))
                }
                fixture.recycle()
                noOdo.recycle();present.recycle()
                view.setGuidance(turn.copy(icon=0))
                val noTurn=frame()
                assertEquals(fakeProvider,noTurn.getPixel(760*s,157*s))
                noTurn.recycle()
                ClusterThemeStore.setDirectionsCard(app,false)
            }
        }
    }

    @Test fun downloadableArcsRemainOutsideTheBuiltInRefresh() {
        // Exact published records from theme catalogue blob bea6b171ce0fab5ae9ac89a0a696cc7a339f9e8d.
        val imported=ThemePacks.parse("""{"themes":[{"id":"glacier","name":"Glacier","category":"tech","layout":"arcs","panel":"frost","text":"#F0FBFF","accent":"#9BE7FF","charge":"#B4FFE6","surface":"#AA0A1620"},{"id":"studio-orbital","name":"Orbital","category":"tech","layout":"arcs","panel":"bracket","speed":"condensed","flow":"ladder","face":"mono","text":"#EEFCFF","secondary":"#B9D6E6","accent":"#62DFFF","charge":"#A9F5B5","surface":"#DC071927","edge":"#B062DFFF"}]}""")
        assertEquals(listOf("pack-glacier","pack-studio-orbital"),imported.map { it.id })
        imported.forEach { theme ->
            assertEquals(ClusterTheme.Layout.ARCS,theme.layout)
            assertEquals(DiConnectViews.MapWindow.FULL,theme.projectionWindow)
            for (connection in listOf(ClusterConnection.ANDROID_AUTO,ClusterConnection.CARPLAY)) {
                val b=Bitmap.createBitmap(960,360,Bitmap.Config.ARGB_8888)
                b.eraseColor(fakeProvider)
                val v=ThemedClusterView(app,theme,connection,preview=false)
                v.layout(0,0,960,360)
                v.setSnapshot(GwmVehicleData.Snapshot(54f,"D",58f,523f,19f,
                    SystemClock.elapsedRealtime(),34_868f,35f,1_800f))
                v.draw(Canvas(b))
                // Legacy ARCS paints its broad left shade and no concept media/route panel without data.
                assertNotEquals(fakeProvider,b.getPixel(5,340))
                assertEquals(fakeProvider,b.getPixel(780,180))
                b.recycle()
            }
        }
    }
}
