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
import org.junit.Assert.assertNotEquals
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
class NocturneGtArtworkTest {
    private val app=RuntimeEnvironment.getApplication()
    private val green=requireNotNull(ClusterThemes.byId(ClusterThemes.NOCTURNE_GREEN))
    private val lavender=requireNotNull(ClusterThemes.byId(ClusterThemes.NOCTURNE_LAVENDER))

    @Test fun bothFinishesShareOneExistingFamilyButKeepDistinctArtAndMapWindows() {
        val gallery=ClusterThemes.availableFor(ClusterConnection.ANDROID_AUTO)
            .groupBy { ClusterThemeFamilies.key(it) }
        assertEquals("nocturne-gt",ClusterThemeFamilies.key(green))
        assertEquals(listOf(green.id,lavender.id),gallery["nocturne-gt"]?.map { it.id })
        assertNotEquals(green.projectionWindow,lavender.projectionWindow)
        for(theme in listOf(green,lavender)) {
            assertTrue(theme.projectionWindow.valid)
            assertTrue(theme.requiresAttachedMap)
            assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        }
        assertEquals(R.drawable.gallery_concept_nocturne_racing_green,
            ClusterThemeGalleryArtwork.drawableFor(green.id,ClusterConnection.ANDROID_AUTO))
        assertEquals(R.drawable.gallery_concept_nocturne_smoked_lavender,
            ClusterThemeGalleryArtwork.drawableFor(lavender.id,ClusterConnection.ANDROID_AUTO))
        assertNotNull(ResourcesCompat.getFont(app,R.font.nocturne_chakra_regular))
        assertNotNull(ResourcesCompat.getFont(app,R.font.nocturne_chakra_medium_italic))
    }

    @Test fun eachNativeFinishShowsOnlyItsLiveReferencesAndKeepsReservedStockRegions() {
        val map=Color.rgb(45,72,101)
        val marker=Color.rgb(191,252,229)
        val credit=Color.rgb(247,243,235)
        val cover=Color.rgb(169,120,180)
        for((w,h) in listOf(1920 to 720,960 to 360)) {
            val sleeve=Bitmap.createBitmap(40,66,Bitmap.Config.ARGB_8888).apply { eraseColor(cover) }
            try {
                for(theme in listOf(green,lavender)) {
                    val isGreen=theme==green
                    fun capture(active:Boolean,preview:Boolean=true):Bitmap {
                        val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                        b.eraseColor(map)
                        b.setPixel((w*.38f).toInt(),(h*.71f).toInt(),marker)
                        b.setPixel((w*.49f).toInt(),(h*.84f).toInt(),credit)
                        ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview).apply {
                            layout(0,0,w,h)
                            setMapWindow(if(preview) theme.projectionWindow else DiConnectViews.MapWindow.FULL)
                            if(active) {
                                setSnapshot(GwmVehicleData.Snapshot(188f,"P",null,null,null,
                                    SystemClock.elapsedRealtime(),batteryCurrentA = 95f))
                                setGuidance(ClusterTurnGuidance(3,0,450,"Harbour Road"))
                                setPreviewMusic(ClusterMusicState.Snapshot(
                                    CarPlayNowPlaying(title="Fixture title",artist="Fixture artist",
                                        durationMillis=120_000L,elapsedMillis=60_000L),sleeve))
                            }
                            draw(Canvas(b))
                        }
                        return b
                    }
                    val off=capture(false)
                    val on=capture(true)
                    val mismatch=capture(true,preview=false)
                    try {
                        fun changed(l:Float,t:Float,r:Float,b:Float):Int {
                            var n=0
                            for(y in (h*t).toInt() until (h*b).toInt())
                                for(x in (w*l).toInt() until (w*r).toInt()) if(off.getPixel(x,y)!=on.getPixel(x,y)) n++
                            return n
                        }
                        assertEquals(marker,on.getPixel((w*.38f).toInt(),(h*.71f).toInt()))
                        assertEquals(credit,on.getPixel((w*.49f).toInt(),(h*.84f).toInt()))
                        assertEquals(map,mismatch.getPixel((w*.92f).toInt(),(h*.54f).toInt()))
                        assertTrue(changed(.83f,.394f,.963f,.57f)>55)
                        if(isGreen) {
                            assertTrue(changed(.68f,.32f,.807f,.58f)>50)
                            assertTrue(changed(.79f,.801f,.933f,.858f)>40)
                            assertNotEquals(cover,on.getPixel((w*.727f).toInt(),(h*.731f).toInt()))
                        } else {
                            assertTrue(changed(.047f,.16f,.216f,.41f)>50)
                            assertEquals(cover,on.getPixel((w*.727f).toInt(),(h*.731f).toInt()))
                        }
                        for((l,t,r,b) in listOf(
                            listOf(.081f,.768f,.187f,.906f),listOf(.760f,.066f,.817f,.184f),
                            listOf(.871f,.160f,.929f,.305f),listOf(.927f,.242f,.978f,.383f),
                            listOf(.938f,.749f,.999f,.888f),listOf(.748f,.914f,.797f,1f))) {
                            assertEquals(0,changed(l,t,r,b))
                        }
                        val out=File("build/reports/gwm-cluster/nocturne-gt").apply { mkdirs() }
                        File(out,"${theme.id}-$w-simulated.png").outputStream().use {
                            assertTrue(on.compress(Bitmap.CompressFormat.PNG,100,it))
                        }
                    } finally { listOf(off,on,mismatch).forEach(Bitmap::recycle) }
                }
            } finally { sleeve.recycle() }
        }
    }
}
