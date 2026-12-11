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
class PanoramaGtArtworkTest {
    private val app=RuntimeEnvironment.getApplication()
    private val theme=requireNotNull(ClusterThemes.byId(ClusterThemes.PANORAMA_GT))

    @Test fun keepsExistingGalleryEntryAndASeparateWideMap() {
        assertEquals("panorama-gt",theme.id)
        assertEquals("Panorama GT",theme.name)
        assertTrue(theme.projectionWindow.valid)
        assertTrue(theme.projectionWindow.width>.97f)
        assertNotNull(theme.projectionWindow.safeContent)
        assertTrue(theme.requiresAttachedMap)
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(R.drawable.gallery_concept_panorama_gt,
            ClusterThemeGalleryArtwork.drawableFor(theme.id,ClusterConnection.ANDROID_AUTO))
        assertNotNull(ResourcesCompat.getFont(app,R.font.panorama_rubik_italic))
    }

    @Test fun keepsNinePhotoStockRegionsInactiveAndPreservesLiveFieldsAndMap() {
        val map=Color.rgb(27,86,109)
        val marker=Color.rgb(173,235,250)
        val credit=Color.rgb(236,246,242)
        val cover=Color.rgb(157,130,88)
        for((w,h) in listOf(1920 to 720,960 to 360)) {
            val sleeve=Bitmap.createBitmap(40,66,Bitmap.Config.ARGB_8888).apply { eraseColor(cover) }
            fun capture(s:Float?,fuel:Float?,range:Float?,turn:ClusterTurnGuidance?,withMedia:Boolean=false,
                preview:Boolean=true):Bitmap {
                val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                b.eraseColor(map)
                b.setPixel((w*.52f).toInt(),(h*.44f).toInt(),marker)
                b.setPixel((w*.805f).toInt(),(h*.56f).toInt(),credit)
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview).apply {
                    layout(0,0,w,h)
                    setMapWindow(if(preview) theme.projectionWindow else DiConnectViews.MapWindow.FULL)
                    setSnapshot(GwmVehicleData.Snapshot(s,"P",fuel,range,null,SystemClock.elapsedRealtime()))
                    setGuidance(turn)
                    if(withMedia) setPreviewMusic(ClusterMusicState.Snapshot(
                        CarPlayNowPlaying(title="Fixture title",artist="Fixture artist",
                            durationMillis=120_000L,elapsedMillis=60_000L),sleeve))
                    draw(Canvas(b))
                }
                return b
            }
            val absent=capture(null,null,null,null)
            val fuelOnly=capture(null,43f,null,null)
            val rangeOnly=capture(null,null,640f,null)
            val navOnly=capture(null,null,null,ClusterTurnGuidance(0,0,-1,"Harbour Road"))
            val active=capture(188f,43f,640f,ClusterTurnGuidance(3,0,450,"Harbour Road"),withMedia=true)
            val mismatch=capture(188f,43f,640f,null,preview=false)
            try {
                fun changed(a:Bitmap,b:Bitmap,l:Float,t:Float,r:Float,bm:Float):Int {
                    var n=0
                    for(y in (h*t).toInt() until (h*bm).toInt())
                        for(x in (w*l).toInt() until (w*r).toInt()) if(a.getPixel(x,y)!=b.getPixel(x,y)) n++
                    return n
                }
                assertEquals(marker,active.getPixel((w*.52f).toInt(),(h*.44f).toInt()))
                assertEquals(credit,active.getPixel((w*.805f).toInt(),(h*.56f).toInt()))
                assertEquals(cover,active.getPixel((w*.220f).toInt(),(h*.750f).toInt()))
                assertEquals(map,mismatch.getPixel((w*.5f).toInt(),(h*.83f).toInt()))
                assertTrue(changed(absent,active,.43f,.66f,.57f,.88f)>65)
                assertTrue(changed(absent,navOnly,.705f,.643f,.924f,.708f)>60)
                assertTrue(changed(absent,fuelOnly,.68f,.734f,.782f,.865f)>60)
                assertEquals(0,changed(absent,fuelOnly,.795f,.72f,.935f,.878f))
                assertTrue(changed(absent,rangeOnly,.795f,.71f,.935f,.878f)>60)
                assertEquals(0,changed(absent,rangeOnly,.68f,.728f,.782f,.876f))
                for((l,t,r,b) in listOf(
                    listOf(.081f,.768f,.135f,.901f),listOf(.135f,.771f,.187f,.906f),
                    listOf(.760f,.066f,.817f,.184f),listOf(.871f,.160f,.929f,.305f),
                    listOf(.927f,.242f,.978f,.383f),listOf(.938f,.749f,.999f,.888f),
                    listOf(.748f,.914f,.797f,1f),listOf(.478f,.003f,.522f,.115f),
                    listOf(.619f,.010f,.671f,.14f),listOf(.448f,.885f,.577f,.96f))) {
                    assertEquals("Changing app pixels in a protected region",0,changed(absent,active,l,t,r,b))
                }
                val out=File("build/reports/gwm-cluster/panorama-gt-artwork").apply { mkdirs() }
                File(out,"panorama-gt-$w-simulated.png").outputStream().use {
                    assertTrue(active.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally { listOf(absent,fuelOnly,rangeOnly,navOnly,active,mismatch,sleeve).forEach(Bitmap::recycle) }
        }
    }
}
