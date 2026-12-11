package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.andrerinas.openheadunit.DiConnectViews
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class NightShiftArtworkTest {
    private val app = RuntimeEnvironment.getApplication()
    private val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.NIGHT_SHIFT))
    private val provider = Color.rgb(49, 96, 134)

    @Test fun reservesTheLiveProviderAndNeverDimsItOrChangesCarPlay() {
        assertTrue(theme.projectionWindow.valid)
        assertFalse(theme.projectionWindow.full)
        assertNotNull(theme.projectionWindow.safeContent)
        assertTrue(theme.requiresAttachedMap)
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(0,theme.dim)
        assertEquals(R.drawable.gallery_concept_night_shift,
            ClusterThemeGalleryArtwork.drawableFor(theme.id, ClusterConnection.ANDROID_AUTO))
        assertNotNull(ResourcesCompat.getFont(app,R.font.night_shift_sora))
    }

    @Test fun normalStreetNameFitsAndLongStreetStaysBounded() {
        val text = TextPaint().apply {
            typeface = ResourcesCompat.getFont(app, R.font.night_shift_sora)
            setFontVariationSettings("'wght' 400")
            textSize = 22f
        }
        assertEquals("Harbour Road", NightShiftDashboard.fittedNightShiftString("Harbour Road",text,148f,22f))
        text.textSize = 22f
        val long = "Harbour Reserve Scenic Drive and Lookout"
        val shortened = NightShiftDashboard.fittedNightShiftString(long,text,148f,22f)
        assertTrue(shortened.endsWith("…"))
        assertTrue(text.measureText(shortened) <= 148f)
    }

    @Test fun onlyRealMusicDrawsAndStaysClearOfTheMapAndFactoryMarkers() {
        for ((w,h) in listOf(1920 to 720, 960 to 360)) {
            fun frame(media: NightShiftDashboard.Media?) = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                .apply {
                    eraseColor(provider)
                    NightShiftDashboard(app).draw(Canvas(this),w.toFloat(),h.toFloat(),
                        "64","300 m","Harbour Road",hasArrow=false,media=media) { }
                }
            val base = frame(null)
            val blank = frame(NightShiftDashboard.Media("   ",null,null))
            val actual = frame(NightShiftDashboard.Media("Sample track","Sample artist",null))
            try {
                assertTrue(base.sameAs(blank))
                fun same(left: Float, top: Float, right: Float, bottom: Float) {
                    for (y in (top*h).toInt() until (bottom*h).toInt())
                        for (x in (left*w).toInt() until (right*w).toInt())
                            assertEquals(base.getPixel(x,y),actual.getPixel(x,y))
                }
                same(.22f,.16f,.65f,.94f)
                same(.938f,.749f,.999f,.888f) // fixed right-side circular telltale
                same(.748f,.914f,.797f,.995f) // lower state indicator
                same(.70f,.35f,.98f,.71f) // next turn
                assertTrue(!base.sameAs(actual))
            } finally { base.recycle(); blank.recycle(); actual.recycle() }
        }
    }

    @Test fun gatesActualMusicAtTheClusterViewAndCapturesBothStates() {
        val saved = AirPlayPersistence.loadGwmMusicCard(app)
        val savedDirections = ClusterThemeStore.directionsCard(app)
        try {
            ClusterThemeStore.setDirectionsCard(app,true)
            for ((w,h) in listOf(1920 to 720, 960 to 360)) {
                val cover = Bitmap.createBitmap(30,30,Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.rgb(50,87,109))
                }
                val received = ClusterMusicState.Snapshot(
                    CarPlayNowPlaying(title="Sample track", artist="Sample artist", playing=true), cover)
                fun frame(enabled: Boolean, media: ClusterMusicState.Snapshot): Bitmap {
                    AirPlayPersistence.saveGwmMusicCard(app,enabled)
                    return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                        val canvas = Canvas(this)
                        ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                        ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO).apply {
                            layout(0,0,w,h)
                            setMapWindow(theme.projectionWindow)
                            setSnapshot(GwmVehicleData.Snapshot(64f,"D",null,null,null,SystemClock.elapsedRealtime()))
                            setGuidance(ClusterTurnGuidance(3,0,300,"Harbour Road"))
                            setPreviewMusic(media) // Inject the same snapshot consumed from the attached media observer.
                            draw(canvas)
                        }
                    }
                }
                val inactive = frame(true,ClusterMusicState.Snapshot())
                val disabled = frame(false,received)
                val active = frame(true,received)
                try {
                    assertTrue(inactive.sameAs(disabled))
                    assertFalse(inactive.sameAs(active))
                    var changes = 0
                    for (y in 0 until h) for (x in 0 until w) if (inactive.getPixel(x,y)!=active.getPixel(x,y)) {
                        assertTrue(x>=w*.73f && x<w*.93f && y>=h*.75f && y<h*.89f)
                        changes++
                    }
                    assertTrue(changes>100)
                    val dir = File("build/reports/gwm-cluster/night-shift").apply { mkdirs() }
                    listOf("no-track" to inactive,"with-track" to active).forEach { (key,image) ->
                        File(dir,"night-shift-$w-$key.png").outputStream().use {
                            assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it))
                        }
                    }
                } finally { inactive.recycle(); disabled.recycle(); active.recycle(); cover.recycle() }
            }
        } finally {
            AirPlayPersistence.saveGwmMusicCard(app,saved)
            ClusterThemeStore.setDirectionsCard(app,savedDirections)
        }
    }

    @Test fun authoredAspectAndNativeMapFixtureAreCaptured() {
        for ((w,h) in listOf(1086 to 276, 1920 to 720, 960 to 360)) {
            val image = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(image)
                ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=true).apply {
                    layout(0,0,w,h)
                    setSnapshot(GwmVehicleData.Snapshot(64f,"D",null,null,null,SystemClock.elapsedRealtime()))
                    setGuidance(ClusterTurnGuidance(3,0,300,"Harbour Road"))
                    draw(canvas)
                }
                val output = File("build/reports/gwm-cluster/night-shift").apply { mkdirs() }
                File(output,"night-shift-$w-route-fixture.png").outputStream().use {
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally {
                image.recycle()
            }
        }
    }

    @Test fun realRendererKeepsMapAndStockRegionsAndDrawsIndependentLiveFields() {
        for ((w,h) in listOf(1920 to 720, 960 to 360)) {
            fun render(speed: Float?, guidance: ClusterTurnGuidance?,
                attached: DiConnectViews.MapWindow = theme.projectionWindow): Bitmap =
                Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                    eraseColor(provider)
                    val v = ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO).apply {
                        layout(0,0,w,h)
                        setMapWindow(attached)
                        speed?.let { setSnapshot(GwmVehicleData.Snapshot(it,"P",null,null,null,
                            SystemClock.elapsedRealtime())) }
                        setGuidance(guidance)
                    }
                    v.draw(Canvas(this))
                }
            val saved = ClusterThemeStore.directionsCard(app)
            ClusterThemeStore.setDirectionsCard(app,true)
            try {
                val idle = render(null,null)
                val speedOnly = render(188f,null)
                val full = render(188f, ClusterTurnGuidance(3,0,300,"Harbour Road"))
                val roadOnly = render(188f,ClusterTurnGuidance(0,0,-1,"Harbour Road"))
                val changedRoad = render(188f,ClusterTurnGuidance(0,0,-1,"Station Road"))
                val wrongMap = render(188f,null,DiConnectViews.MapWindow.FULL)
                try {
                    fun region(first: Bitmap, second: Bitmap, l: Float, t: Float, r: Float, b: Float): Int {
                        var changes = 0
                        for (y in (t*h).toInt() until (b*h).toInt())
                            for (x in (l*w).toInt() until (r*w).toInt())
                                if (first.getPixel(x,y) != second.getPixel(x,y)) changes++
                        return changes
                    }
                    for (y in (h*.15f).toInt() until (h*.88f).toInt()) {
                        for (x in (w*.24f).toInt() until (w*.65f).toInt())
                            assertEquals(provider,full.getPixel(x,y))
                    }
                    assertTrue(region(idle,speedOnly,.025f,.35f,.17f,.74f)>100)
                    assertTrue(region(speedOnly,full,.75f,.365f,.98f,.66f)>100)
                    assertTrue(region(roadOnly,changedRoad,.80f,.40f,.98f,.60f)>25)
                    // Photographed H7 lower-left speed-limit/assistance and upper-right status bands:
                    // conservatively compare app pixels in these bands with all of its data toggled.
                    assertEquals(0,region(idle,full,.071f,.79f,.193f,.96f))
                    assertEquals(0,region(idle,full,.875f,.16f,.995f,.36f))
                    assertEquals(provider,wrongMap.getPixel((w*.08f).toInt(),(h*.48f).toInt()))
                    val out = File("build/reports/gwm-cluster/night-shift").apply { mkdirs() }
                    File(out,"night-shift-$w-simulated.png").outputStream().use {
                        assertTrue(full.compress(Bitmap.CompressFormat.PNG,100,it))
                    }
                } finally {
                    listOf(idle,speedOnly,full,roadOnly,changedRoad,wrongMap).forEach { it.recycle() }
                }
            } finally {
                ClusterThemeStore.setDirectionsCard(app,saved)
            }
        }
    }
}
