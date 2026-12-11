package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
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
class DarkMaterialArtworkTest {
    private val app = RuntimeEnvironment.getApplication()
    private val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.MATERIAL_MOTION))
    private val provider = Color.rgb(48,78,105)
    private val marker = Color.rgb(23,247,235)
    private val credit = Color.rgb(243,246,234)
    private val cover = Color.rgb(154,99,130)

    @Test fun staysTheExistingDarkGalleryEntryWithACustomProviderWindow() {
        assertEquals("material-motion",theme.id)
        assertEquals(R.drawable.gallery_concept_material_motion,
            ClusterThemeGalleryArtwork.drawableFor(theme.id,ClusterConnection.ANDROID_AUTO))
        assertTrue(theme.projectionWindow.valid)
        assertTrue(theme.projectionWindow.width>.74f)
        assertNotNull(theme.projectionWindow.safeContent)
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(0,theme.dim)
        assertNotNull(ResourcesCompat.getFont(app,R.font.dark_material_figtree))
    }

    @Test fun nativeRendererKeepsRouteMarkerCreditAndPhotoBasedStockSlotsStable() {
        for ((w,h) in listOf(1920 to 720,960 to 360)) {
            val coverImage = Bitmap.createBitmap(34,77,Bitmap.Config.ARGB_8888).apply { eraseColor(cover) }
            val sampleMusic = ClusterMusicState.Snapshot(CarPlayNowPlaying(
                title="Fixture title",artist="Fixture artist",durationMillis=120_000L,elapsedMillis=64_000L),
                coverImage)
            fun frame(speed: Float?, route: ClusterTurnGuidance?, music: Boolean = false,
                preview: Boolean = true): Bitmap = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                eraseColor(provider)
                val target = this
                setPixel((w*.45f).toInt(),(h*.805f).toInt(),marker)
                setPixel((w*.55f).toInt(),(h*.87f).toInt(),credit)
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=preview).apply {
                    layout(0,0,w,h)
                    setMapWindow(if (preview) theme.projectionWindow else DiConnectViews.MapWindow.FULL)
                    speed?.let { setSnapshot(GwmVehicleData.Snapshot(it,"P",null,null,null,
                        SystemClock.elapsedRealtime())) }
                    setGuidance(route)
                    if (music) setPreviewMusic(sampleMusic)
                    draw(Canvas(target))
                }
            }
            val idle = frame(null,null)
            val full = frame(188f,ClusterTurnGuidance(3,0,400,"Lakeside Drive",remainingSeconds=840L,
                remainingMeters=8200L,arrivalText="10:38"),music=true)
            val etaOnly = frame(null,ClusterTurnGuidance(0,0,-1,"",arrivalText="10:38"))
            val mismatched = frame(188f,null,preview=false)
            try {
                fun different(a: Bitmap,b: Bitmap,l: Float,t: Float,r: Float,bottom: Float): Int {
                    var different = 0
                    for (y in (t*h).toInt() until (bottom*h).toInt())
                        for (x in (l*w).toInt() until (r*w).toInt())
                            if (a.getPixel(x,y) != b.getPixel(x,y)) different++
                    return different
                }
                assertEquals(marker,full.getPixel((w*.45f).toInt(),(h*.805f).toInt()))
                assertEquals(credit,full.getPixel((w*.55f).toInt(),(h*.87f).toInt()))
                assertEquals(cover,full.getPixel((w*.064f).toInt(),(h*.63f).toInt()))
                assertEquals(provider,mismatched.getPixel((w*.85f).toInt(),(h*.53f).toInt()))
                assertTrue(different(idle,full,.78f,.19f,.857f,.40f)>50)
                assertTrue(different(idle,full,.71f,.48f,.957f,.68f)>80)
                assertTrue(different(idle,etaOnly,.72f,.764f,.813f,.853f)>25)
                assertTrue(different(idle,full,.839f,.760f,.93f,.85f)>25)
                // Model the measured parked photo regions conservatively; not a device result.
                for ((l,t,r,b) in listOf(
                    listOf(.081f,.768f,.187f,.906f), listOf(.760f,.066f,.817f,.184f),
                    listOf(.871f,.160f,.929f,.305f), listOf(.927f,.242f,.978f,.383f),
                    listOf(.938f,.749f,.999f,.888f), listOf(.748f,.914f,.797f,1f))) {
                    assertEquals("Unsafe changing pixels inside [$l,$t,$r,$b]",0,
                        different(idle,full,l,t,r,b))
                }
                val out = File("build/reports/gwm-cluster/material-motion-artwork").apply { mkdirs() }
                File(out,"material-motion-$w-simulated.png").outputStream().use {
                    assertTrue(full.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally {
                listOf(idle,full,etaOnly,mismatched,coverImage).forEach { it.recycle() }
            }
        }
    }
}
