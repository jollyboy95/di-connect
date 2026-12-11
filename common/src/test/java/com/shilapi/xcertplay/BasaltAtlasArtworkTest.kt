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
class BasaltAtlasArtworkTest {
    private val app = RuntimeEnvironment.getApplication()
    private val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.BASALT_ATLAS))
    private val provider = Color.rgb(47, 87, 111)
    private val fixtureMarker = Color.rgb(224,251,160)
    private val fixtureCredit = Color.rgb(243,244,232)
    private val fixtureCover = Color.rgb(123,132,86)

    @Test fun usesTheWideProviderBehindTheTrimAndKeepsSeparateApprovedGalleryArt() {
        assertTrue(theme.projectionWindow.valid)
        assertTrue(theme.projectionWindow.width>.65f)
        assertNotNull(theme.projectionWindow.safeContent)
        assertTrue(theme.requiresAttachedMap)
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(0,theme.dim)
        assertEquals(R.drawable.gallery_concept_basalt_atlas,
            ClusterThemeGalleryArtwork.drawableFor(theme.id, ClusterConnection.ANDROID_AUTO))
        assertNotNull(ResourcesCompat.getFont(app,R.font.basalt_atlas_dm_sans))
    }

    @Test fun actualRendererPreservesMapReadingsAndReservedVehicleRegions() {
        for ((w,h) in listOf(1920 to 720, 960 to 360)) {
            val cover = Bitmap.createBitmap(35,81,Bitmap.Config.ARGB_8888).apply {
                eraseColor(fixtureCover)
            }
            val media = ClusterMusicState.Snapshot(
                CarPlayNowPlaying(title="Fixture title",artist="Fixture artist",
                    durationMillis=120_000L,elapsedMillis=60_000L),cover)
            fun render(speed: Float?, guidance: ClusterTurnGuidance?,
                playing: ClusterMusicState.Snapshot? = null, preview: Boolean = true): Bitmap =
                Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                    eraseColor(provider)
                    setPixel((w*.51f).toInt(),(h*.78f).toInt(),fixtureMarker)
                    setPixel((w*.74f).toInt(),(h*.81f).toInt(),fixtureCredit)
                    val v = ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview).apply {
                        layout(0,0,w,h)
                        setMapWindow(if (preview) theme.projectionWindow else DiConnectViews.MapWindow.FULL)
                        speed?.let { setSnapshot(GwmVehicleData.Snapshot(it,"P",null,null,null,
                            SystemClock.elapsedRealtime())) }
                        setGuidance(guidance)
                        playing?.let { setPreviewMusic(it) }
                    }
                    v.draw(Canvas(this))
                }
            val idle=render(null,null)
            val moving=render(188f,null)
            val nav=render(188f,ClusterTurnGuidance(3,0,450,"Euston Road"),media)
            val roadOnly=render(188f,ClusterTurnGuidance(0,0,-1,"Euston Road"))
            val wrongMap=render(188f,null,preview=false)
            try {
                fun changes(a: Bitmap,b: Bitmap,l: Float,t: Float,r: Float,bottom: Float): Int {
                    var changes=0
                    for (y in (h*t).toInt() until (h*bottom).toInt())
                        for (x in (w*l).toInt() until (w*r).toInt())
                            if (a.getPixel(x,y)!=b.getPixel(x,y)) changes++
                    return changes
                }
                assertEquals(fixtureMarker,nav.getPixel((w*.51f).toInt(),(h*.78f).toInt()))
                assertEquals(fixtureCredit,nav.getPixel((w*.74f).toInt(),(h*.81f).toInt()))
                assertEquals(fixtureCover,nav.getPixel((w*.885f).toInt(),(h*.55f).toInt()))
                assertTrue(changes(idle,moving,.03f,.25f,.16f,.57f)>100)
                assertTrue(changes(moving,roadOnly,.89f,.18f,.96f,.33f)>20)
                assertTrue(changes(moving,nav,.84f,.13f,.96f,.34f)>100)
                assertTrue(changes(moving,nav,.84f,.70f,.94f,.89f)>70)
                // Independently drawn stock lower-left and upper/bottom right regions stay
                // free of our changing speed, guide and media pixels. These are software masks.
                assertEquals(0,changes(idle,nav,.06f,.75f,.19f,.97f))
                assertEquals(0,changes(idle,nav,.962f,.255f,.995f,.39f))
                assertEquals(0,changes(idle,nav,.945f,.77f,.995f,.96f))
                assertEquals(provider,wrongMap.getPixel((w*.08f).toInt(),(h*.48f).toInt()))
                val out=File("build/reports/gwm-cluster/basalt-atlas").apply { mkdirs() }
                File(out,"basalt-atlas-$w-simulated.png").outputStream().use {
                    assertTrue(nav.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally {
                listOf(idle,moving,nav,roadOnly,wrongMap,cover).forEach { it.recycle() }
            }
        }
    }
}
