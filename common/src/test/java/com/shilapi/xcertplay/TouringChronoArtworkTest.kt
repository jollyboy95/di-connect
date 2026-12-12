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
@Config(sdk=[33],manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TouringChronoArtworkTest {
    private val app=RuntimeEnvironment.getApplication()
    private val theme=requireNotNull(ClusterThemes.byId(ClusterThemes.TOURING_CHRONO))

    @Test fun onlyAndroidAutoAndGaugeScaleIsActuallyCalibrated() {
        val a=TouringChronoDashboard
        assertEquals(147f,a.dialAngle(0f),0.001f)
        assertEquals(270f,a.dialAngle(130f),0.001f)
        assertEquals(393f,a.dialAngle(260f),0.001f)
        assertEquals(a.dialAngle(260f),a.dialAngle(272f),0.001f)
        assertEquals(a.dialAngle(20f)-a.dialAngle(0f),a.dialAngle(180f)-a.dialAngle(160f),0.001f)
        assertTrue(theme.projectionWindow.valid)
        assertNotNull(theme.projectionWindow.safeContent)
        assertTrue(theme.projectionWindow.nativePixelViewport)
        assertFalse(ClusterTheme.PANORAMA_GT_WINDOW.nativePixelViewport)
        assertTrue(theme.requiresAttachedMap)
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(R.drawable.gallery_concept_touring_chrono,
            ClusterThemeGalleryArtwork.drawableFor(theme.id,ClusterConnection.ANDROID_AUTO))
        assertNotNull(ResourcesCompat.getFont(app,R.font.touring_chrono_rajdhani))
    }

    @Test fun onlyTheReportedMapLayoutsOptIntoPhysicalPixelFraming() {
        val catalogue=ThemePacks.parse("""
            {"themes":[{"id":"sig-play","name":"Play","layout":"sig_play"},
            {"id":"studio-grand-tourer-centre","name":"Grand Tourer Centre","layout":"centre"},
            {"id":"other-centred-theme","name":"Other","layout":"centre"}]}
        """.trimIndent()).associateBy { it.name }
        val play=requireNotNull(catalogue["Play"]).projectionWindow
        val grand=requireNotNull(catalogue["Grand Tourer Centre"]).projectionWindow
        val other=requireNotNull(catalogue["Other"]).projectionWindow
        assertEquals(DiConnectViews.MapWindow.FULL,play)
        assertEquals(other,grand.copy(nativePixelViewport=false))
        assertNotNull(ClusterTheme.PANORAMA_GT_WINDOW.safeContent)
        assertFalse(ClusterTheme.PANORAMA_GT_WINDOW.nativePixelViewport)
        assertTrue(ClusterTheme.NOCTURNE_GREEN_WINDOW.nativePixelViewport)
        assertTrue(ClusterTheme.SPECTRAL_GLASS_WINDOW.nativePixelViewport)
        assertFalse(ClusterTheme.NOCTURNE_LAVENDER_WINDOW.nativePixelViewport)
        assertEquals(960 to 720,grand.contentSize(1920,720))
        assertTrue(grand.nativePixelViewport)
    }

    @Test fun preservesRoundDialWithoutChangingTheAuthoredOrProviderAspect() {
        val stage=TouringChronoDashboard.STAGE
        assertEquals(1f to 1f,TouringChronoDashboard.dialFit(stage.width,stage.height))
        for ((w,h) in listOf(1920f to 720f,960f to 360f,2048f to 612f,1921f to 721f)) {
            val (sx,sy)=TouringChronoDashboard.dialFit(w,h)
            assertTrue(sx<=1f && sy<=1f)
            assertEquals(w/stage.width*sx,h/stage.height*sy,.0001f)
            val old=stage.transform(w,h)
            val portal=android.graphics.RectF(500f,80f,820f,255f)
            val expected=android.graphics.RectF(portal)
            old.mapRect(portal)
            assertEquals(expected.width()*w/stage.width,portal.width(),.01f)
        }
    }

    @Test fun actualInstrumentSweepsAndReservedRegionsRemainOwnLayer() {
        val base=Color.rgb(38,64,81)
        val mark=Color.rgb(235,166,107)
        val credit=Color.rgb(243,240,230)
        for((w,h) in listOf(1920 to 720,960 to 360)) {
            fun capture(s:Float?,r:Float?,next:ClusterTurnGuidance?,preview:Boolean=true):Bitmap {
                val target=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                target.eraseColor(base)
                target.setPixel((.62f*w).toInt(),(.78f*h).toInt(),mark)
                target.setPixel((.79f*w).toInt(),(.86f*h).toInt(),credit)
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview).apply {
                    layout(0,0,w,h)
                    setMapWindow(if(preview) theme.projectionWindow else DiConnectViews.MapWindow.FULL)
                    setSnapshot(GwmVehicleData.Snapshot(s,"P",null,r,null,SystemClock.elapsedRealtime()))
                    setGuidance(next)
                    draw(Canvas(target))
                }
                return target
            }
            val idle=capture(null,null,null)
            val slow=capture(24f,null,null)
            val active=capture(118f,38f,ClusterTurnGuidance(3,0,1200,"Long Harbour Road"))
            val noDistance=capture(null,null,ClusterTurnGuidance(0,0,-1,"Long Harbour Road"))
            val noRange=capture(118f,null,ClusterTurnGuidance(3,0,1200,"Long Harbour Road"))
            val wrongMap=capture(118f,null,null,preview=false)
            try {
                fun diff(a:Bitmap,b:Bitmap,l:Float,t:Float,r:Float,bt:Float):Int {
                    var c=0
                    for(y in (t*h).toInt() until (bt*h).toInt())
                        for(x in (l*w).toInt() until (r*w).toInt())
                            if(a.getPixel(x,y)!=b.getPixel(x,y)) c++
                    return c
                }
                assertEquals(mark,active.getPixel((.62f*w).toInt(),(.78f*h).toInt()))
                assertEquals(credit,active.getPixel((.79f*w).toInt(),(.86f*h).toInt()))
                assertEquals(0,diff(idle,active,.42f,.12f,.835f,.88f))
                assertEquals(base,wrongMap.getPixel((.203f*w).toInt(),(.52f*h).toInt()))
                assertTrue(diff(slow,active,.107f,.081f,.293f,.39f)>80)
                assertTrue("Range is visible above the EV badge",diff(noRange,active,.018f,.705f,.079f,.763f)>20)
                assertEquals("No app range ink in the lower EV/assist strip",0,
                    diff(noRange,active,0f,.768f,.187f,.906f))
                assertTrue(diff(idle,noDistance,.884f,.415f,.983f,.6f)>40)
                for((l,t,r,b) in listOf(
                    listOf(.081f,.768f,.187f,.906f),listOf(.760f,.066f,.817f,.184f),
                    listOf(.871f,.160f,.929f,.305f),listOf(.927f,.242f,.978f,.383f),
                    listOf(.938f,.749f,.999f,.888f),listOf(.748f,.914f,.797f,1f))) {
                    assertEquals(0,diff(idle,active,l,t,r,b))
                }
                val out=File("build/reports/gwm-cluster/touring-chrono").apply { mkdirs() }
                File(out,"touring-chrono-$w-simulated.png").outputStream().use {
                    assertTrue(active.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally { listOf(idle,slow,active,noDistance,noRange,wrongMap).forEach(Bitmap::recycle) }
        }
    }
}
