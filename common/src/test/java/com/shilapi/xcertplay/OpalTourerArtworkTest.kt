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
@Config(sdk=[33],manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OpalTourerArtworkTest {
    private val app=RuntimeEnvironment.getApplication()
    private val theme=requireNotNull(ClusterThemes.byId(ClusterThemes.OPAL_TOURER))

    @Test fun originalThemeAnd180KmhCalibrationAreNotRenamedOrReplaced() {
        assertEquals("opal-tourer",theme.id)
        assertEquals("Opal Tourer",theme.name)
        assertTrue(theme.projectionWindow.valid)
        assertNotNull(theme.projectionWindow.safeContent)
        assertTrue(theme.requiresAttachedMap)
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(R.drawable.gallery_concept_opal_tourer,
            ClusterThemeGalleryArtwork.drawableFor(theme.id,ClusterConnection.ANDROID_AUTO))
        assertNotNull(ResourcesCompat.getFont(app,R.font.opal_fraunces_italic))
        assertEquals(149f,OpalTourerDashboard.dialAngle(0f),0.001f)
        assertEquals(270f,OpalTourerDashboard.dialAngle(90f),0.001f)
        assertEquals(391f,OpalTourerDashboard.dialAngle(180f),0.001f)
        assertEquals(OpalTourerDashboard.dialAngle(180f),OpalTourerDashboard.dialAngle(205f),0.001f)
    }

    @Test fun liveGaugePreservesMarkerCreditsAndAllReservedStockRegionsAtNativeAndCompactWidths() {
        val provider=Color.rgb(56,92,103)
        val marker=Color.rgb(208,242,229)
        val credit=Color.rgb(242,240,227)
        val album=Color.rgb(165,129,100)
        for((w,h) in listOf(1920 to 720,960 to 360)) {
            val sleeve=Bitmap.createBitmap(31,51,Bitmap.Config.ARGB_8888).apply { eraseColor(album) }
            fun render(s:Float?,fuel:Float?,range:Float?,nav:ClusterTurnGuidance?,media:Boolean=false,
                preview:Boolean=true):Bitmap {
                val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                b.eraseColor(provider)
                b.setPixel((w*.50f).toInt(),(h*.62f).toInt(),marker)
                b.setPixel((w*.70f).toInt(),(h*.75f).toInt(),credit)
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview).apply {
                    layout(0,0,w,h)
                    setMapWindow(if(preview) theme.projectionWindow else DiConnectViews.MapWindow.FULL)
                    setSnapshot(GwmVehicleData.Snapshot(s,"P",fuel,range,null,SystemClock.elapsedRealtime()))
                    setGuidance(nav)
                    if(media) setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(
                        title="Fixture tune",artist="Fixture artist",durationMillis=120_000L,elapsedMillis=60_000L),sleeve))
                    draw(Canvas(b))
                }
                return b
            }
            val off=render(null,null,null,null)
            val slow=render(0f,null,null,null)
            val speed=render(175f,null,null,null)
            val fuelOnly=render(null,43f,null,null)
            val rangeOnly=render(null,null,575f,null)
            val all=render(175f,43f,575f,ClusterTurnGuidance(3,0,725,"Harbour Road"),media=true)
            val alternateRoad=render(175f,43f,575f,ClusterTurnGuidance(3,0,725,"Bridge Street"),media=true)
            val alternateDistance=render(175f,43f,575f,ClusterTurnGuidance(3,0,80,"Harbour Road"),media=true)
            val wrongMap=render(175f,43f,575f,null,preview=false)
            try {
                fun changes(a:Bitmap,b:Bitmap,l:Float,t:Float,r:Float,bt:Float):Int {
                    var n=0
                    for(y in (h*t).toInt() until (h*bt).toInt())
                        for(x in (w*l).toInt() until (w*r).toInt()) if(a.getPixel(x,y)!=b.getPixel(x,y)) n++
                    return n
                }
                assertEquals(marker,all.getPixel((w*.50f).toInt(),(h*.62f).toInt()))
                assertEquals(credit,all.getPixel((w*.70f).toInt(),(h*.75f).toInt()))
                assertEquals(album,all.getPixel((w*.818f).toInt(),(h*.778f).toInt()))
                assertEquals(provider,wrongMap.getPixel((w*.18f).toInt(),(h*.54f).toInt()))
                assertTrue(changes(slow,speed,.047f,.43f,.278f,.73f)>80)
                assertTrue(changes(off,fuelOnly,.800f,.325f,.927f,.515f)>65)
                assertEquals(0,changes(off,fuelOnly,.822f,.621f,.935f,.705f))
                assertTrue(changes(off,rangeOnly,.822f,.621f,.935f,.705f)>60)
                assertEquals(0,changes(off,rangeOnly,.800f,.325f,.927f,.515f))
                assertTrue("A different street uses its own line",
                    changes(all,alternateRoad,.821f,.588f,.925f,.625f)>15)
                assertEquals(0,changes(all,alternateRoad,.824f,.528f,.925f,.577f))
                assertTrue("A different turn distance uses its own line",
                    changes(all,alternateDistance,.845f,.528f,.925f,.577f)>15)
                assertEquals(0,changes(all,alternateDistance,.821f,.588f,.925f,.625f))
                for((l,t,r,b) in listOf(
                    listOf(.081f,.768f,.135f,.901f), listOf(.135f,.771f,.187f,.906f),
                    listOf(.760f,.066f,.817f,.184f), listOf(.871f,.160f,.929f,.305f),
                    listOf(.927f,.242f,.978f,.383f), listOf(.938f,.749f,.999f,.888f),
                    listOf(.748f,.914f,.797f,1f), listOf(.478f,.003f,.522f,.115f),
                    listOf(.619f,.010f,.671f,.14f), listOf(.448f,.885f,.577f,.96f))) {
                    assertEquals(0,changes(off,all,l,t,r,b))
                }
                val out=File("build/reports/gwm-cluster/opal-tourer-artwork").apply { mkdirs() }
                File(out,"opal-tourer-$w-simulated.png").outputStream().use {
                    assertTrue(all.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally { listOf(off,slow,speed,fuelOnly,rangeOnly,all,alternateRoad,alternateDistance,wrongMap,sleeve).forEach(Bitmap::recycle) }
        }
    }
}
