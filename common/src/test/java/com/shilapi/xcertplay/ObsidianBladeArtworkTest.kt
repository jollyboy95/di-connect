package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import androidx.core.content.res.ResourcesCompat
import com.andrerinas.openheadunit.DiConnectViews
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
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
class ObsidianBladeArtworkTest {
    private val app = RuntimeEnvironment.getApplication()
    private val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.OBSIDIAN_BLADE))
    private val backdrop = Color.rgb(45,66,91)
    private val marker = Color.rgb(239,174,169)
    private val credit = Color.rgb(241,238,228)

    @Test fun originalGalleryAndObsidianOnlyMapAreRegistered() {
        assertEquals("obsidian-blade",theme.id)
        assertTrue(theme.projectionWindow.valid)
        assertTrue(theme.projectionWindow.width>.79f)
        assertNotNull(theme.projectionWindow.safeContent)
        assertTrue(theme.requiresAttachedMap)
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(0,theme.dim)
        assertEquals(R.drawable.gallery_concept_obsidian_blade,
            ClusterThemeGalleryArtwork.drawableFor(theme.id,ClusterConnection.ANDROID_AUTO))
        assertNotNull(ResourcesCompat.getFont(app,R.font.obsidian_barlow_medium_italic))
        assertNotNull(ResourcesCompat.getFont(app,R.font.obsidian_barlow_regular))
    }

    @Test fun nativeAndCompactPreserveProviderAndFillOnlyLiveStockSafeRegions() {
        for ((w,h) in listOf(1920 to 720,960 to 360)) {
            fun frame(speed: Float?, turn: ClusterTurnGuidance?, preview: Boolean = true): Bitmap {
                val bitmap = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(backdrop)
                bitmap.setPixel((w*.39f).toInt(),(h*.77f).toInt(),marker)
                bitmap.setPixel((w*.52f).toInt(),(h*.84f).toInt(),credit)
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview).apply {
                    layout(0,0,w,h)
                    setMapWindow(if (preview) theme.projectionWindow else DiConnectViews.MapWindow.FULL)
                    speed?.let {
                        setSnapshot(GwmVehicleData.Snapshot(it,"P",null,null,null,SystemClock.elapsedRealtime()))
                    }
                    setGuidance(turn)
                    draw(Canvas(bitmap))
                }
                return bitmap
            }
            val idle = frame(null,null)
            val speedOnly = frame(188f,null)
            val active = frame(188f,ClusterTurnGuidance(3,0,700,"Aoyama Road"))
            val roadOnly = frame(188f,ClusterTurnGuidance(0,0,-1,"Aoyama Road"))
            val wrongMap = frame(188f,null,preview=false)
            try {
                fun changes(a: Bitmap,b: Bitmap,l: Float,t: Float,r: Float,bt: Float): Int {
                    var changed = 0
                    for (y in (t*h).toInt() until (bt*h).toInt())
                        for (x in (l*w).toInt() until (r*w).toInt())
                            if (a.getPixel(x,y) != b.getPixel(x,y)) changed++
                    return changed
                }
                assertEquals(backdrop,wrongMap.getPixel((w*.86f).toInt(),(h*.63f).toInt()))
                assertEquals(marker,active.getPixel((w*.39f).toInt(),(h*.77f).toInt()))
                assertEquals(credit,active.getPixel((w*.52f).toInt(),(h*.84f).toInt()))
                assertEquals(0,changes(idle,active,.11f,.26f,.55f,.88f))
                assertTrue(changes(idle,speedOnly,.795f,.395f,.976f,.591f)>75)
                assertTrue(changes(speedOnly,active,.052f,.094f,.35f,.207f)>100)
                assertTrue(changes(speedOnly,roadOnly,.101f,.104f,.32f,.19f)>50)
                for ((l,t,r,b) in listOf(
                    listOf(.081f,.768f,.187f,.906f),listOf(.760f,.066f,.817f,.184f),
                    listOf(.871f,.160f,.929f,.305f),listOf(.927f,.242f,.978f,.383f),
                    listOf(.938f,.749f,.999f,.888f),listOf(.748f,.914f,.797f,1f))) {
                    assertEquals(0,changes(idle,active,l,t,r,b))
                }
                val out=File("build/reports/gwm-cluster/obsidian-blade").apply { mkdirs() }
                File(out,"obsidian-blade-$w-simulated.png").outputStream().use {
                    assertTrue(active.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally {
                listOf(idle,speedOnly,active,roadOnly,wrongMap).forEach { it.recycle() }
            }
        }
    }
}
