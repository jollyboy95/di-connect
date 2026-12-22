package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.andrerinas.openheadunit.DiConnectViews
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33],qualifiers="en-w1000dp-h700dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LuxuryInspiredSmokeTest {
    private val aa=ClusterConnection.ANDROID_AUTO
    private val app get()=RuntimeEnvironment.getApplication()
    private val styles=listOf(
        Triple(ClusterThemes.SADDLE_HORIZON,875,247),
        Triple(ClusterThemes.SCARLET_FOIL,910,245),
        Triple(ClusterThemes.CHAMPAGNE_NOIR,566,245),
        Triple(ClusterThemes.PLATINUM_HORIZON,486,331),
        Triple(ClusterThemes.NOIR_HORIZON,608,299),
        Triple(ClusterThemes.CHROMATIC_NOIR,608,299)
    )

    @Test fun fixtureMapProbesAndLiveSignalsAtBothSizes() {
        val path=File("build/reports/gwm-cluster/luxury-recovery").apply{mkdirs()}
        for ((id,x,y) in styles) {
            val theme=requireNotNull(ClusterThemes.byId(id))
            assertEquals(ThemeCategory.LUXURY_INSPIRED,theme.category)
            assertTrue(theme.projectionWindow.valid && theme.availableFor(aa))
            assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
            for (w in listOf(960,1920)) {
                val h=w*3/8; val s=w/960
                val base=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                ClusterThemePreview.drawMap(Canvas(base),w.toFloat(),h.toFloat(),theme.projectionWindow)
                val art=Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.CYAN)}
                fun render(active:Boolean)=base.copy(Bitmap.Config.ARGB_8888,true).apply{
                    val v=ThemedClusterView(app,theme,aa,preview=true)
                    v.layout(0,0,w,h)
                    if(active){
                        v.setSnapshot(GwmVehicleData.Snapshot(84f,"D",74f,580f,22f,SystemClock.elapsedRealtime()))
                        v.setGuidance(ClusterTurnGuidance(3,0,400,"Pacific Highway",arrivalEpochSeconds=System.currentTimeMillis()/1000+720))
                        v.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Sonic Horizon",artist="Lunar Eclipse"),art))
                    }
                    v.draw(Canvas(this))
                }
                val live=render(true); val idle=render(false)
                for(dy in -2..2)for(dx in -2..2)assertEquals(base.getPixel((x+dx)*s,(y+dy)*s),live.getPixel((x+dx)*s,(y+dy)*s))
                assertFalse(live.sameAs(idle))
                val slots=when(id){
                    ClusterThemes.PLATINUM_HORIZON -> with(PlatinumHorizonLayout){listOf(speed,fuel,turn,arrival,mediaArt,mediaText)}
                    ClusterThemes.NOIR_HORIZON -> with(NoirHorizonLayout){listOf(speed,fuel,nextTurn,arrival,artwork,media)}
                    ClusterThemes.CHROMATIC_NOIR -> with(NoirHorizonLayout) {
                        listOf(speed,fuel,artwork,media,
                            PlatinumHorizonLayout.Box(302f,13f,411f,39f),
                            PlatinumHorizonLayout.Box(549f,13f,781f,39f),
                            PlatinumHorizonLayout.Box(666f,195f,681f,212f))
                    }
                    else -> emptyList()
                }
                for(b in slots)assertTrue("$id live slot $b", (b.top.toInt()*s until b.bottom.toInt()*s).any{yy->
                    (b.left.toInt()*s until b.right.toInt()*s).any{xx->live.getPixel(xx,yy)!=idle.getPixel(xx,yy)}
                })
                File(path,"$id-active-$w.png").outputStream().use{assertTrue(live.compress(Bitmap.CompressFormat.PNG,100,it))}
                File(path,"$id-idle-$w.png").outputStream().use{assertTrue(idle.compress(Bitmap.CompressFormat.PNG,100,it))}
                listOf(base,live,idle,art).forEach(Bitmap::recycle)
            }
        }
    }

    @Test fun oneDesignerTileRoutesThreeRealNamedChoices() {
        val controller=Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity=controller.get()
        try {
            ClusterThemeStore.setSameForBoth(activity,false)
            ClusterThemeStore.select(activity,aa,ClusterThemes.PLATINUM_HORIZON)
            ReflectionHelpers.setField(activity,"page","themes")
            ReflectionHelpers.setField(activity,"themesCategory",ThemeCategory.LUXURY_INSPIRED)
            ReflectionHelpers.callInstanceMethod<Unit>(activity,"render")
            fun walk(v:View):Sequence<View> = sequence {
                yield(v)
                if(v is ViewGroup)for(i in 0 until v.childCount)yieldAll(walk(v.getChildAt(i)))
            }
            fun gallery()=walk(activity.findViewById<ViewGroup>(android.R.id.content))
            fun tile()=gallery().filterIsInstance<LinearLayout>().single{
                it.isFocusable && it.contentDescription?.toString()?.startsWith("Louis Vuitton · ")==true
            }
            fun choose(name:String,id:String){
                walk(tile()).filterIsInstance<TextView>().single{it.isClickable && it.text.toString()==name}.performClick()
                assertEquals(id,ClusterThemeStore.selected(activity,aa).id)
                assertEquals("Louis Vuitton · $name",tile().contentDescription)
            }
            choose("Noir Horizon",ClusterThemes.NOIR_HORIZON)
            choose("Chromatic Noir",ClusterThemes.CHROMATIC_NOIR)
            choose("Horizon Aluminium",ClusterThemes.PLATINUM_HORIZON)
            val original=requireNotNull(ClusterThemes.byId(ClusterThemes.NOIR_HORIZON))
            val chromatic=requireNotNull(ClusterThemes.byId(ClusterThemes.CHROMATIC_NOIR))
            assertEquals(original.layout,chromatic.layout)
            // Test the real selected-theme callback that supplies the Android Auto
            // session, not just the bitmap geometry. All three Vuitton designs are separate overlays.
            DiConnectPlayViews.install(activity.applicationContext)
            val requested = requireNotNull(DiConnectViews.clusterMapWindow)
            ClusterThemeStore.select(activity,aa,ClusterThemes.PANORAMIC_HORIZON)
            val panoramic = requested(activity)
            ClusterThemeStore.select(activity,aa,ClusterThemes.CHROMATIC_NOIR)
            assertSame(DiConnectViews.MapWindow.FULL,panoramic)
            assertSame(panoramic,requested(activity))
            assertSame(panoramic,chromatic.projectionWindow)
            assertNull(panoramic.safeContent)
            assertSame(panoramic,original.projectionWindow)
            ClusterThemeStore.select(activity,aa,ClusterThemes.NOIR_HORIZON)
            assertSame(panoramic,requested(activity))
            ClusterThemeStore.select(activity,aa,ClusterThemes.PLATINUM_HORIZON)
            assertSame(panoramic,requested(activity))
            assertNotEquals(original.id,chromatic.id)
            val luxury = ClusterThemes.availableFor(aa).filter { it.category == ThemeCategory.LUXURY_INSPIRED }
            assertEquals(setOf(ClusterDesigner.PRADA, ClusterDesigner.CHANEL, ClusterDesigner.HERMES,
                ClusterDesigner.LOUIS_VUITTON, ClusterDesigner.BOTTEGA_VENETA, ClusterDesigner.BURBERRY,
                ClusterDesigner.CELINE, ClusterDesigner.LOEWE), luxury.mapNotNull { it.designer }.toSet())
            assertEquals(8, luxury.groupBy(ClusterThemeFamilies::key).size)
            assertEquals(setOf(ClusterThemes.LOEWE_COGNAC, ClusterThemes.LOEWE_OBSIDIAN),
                luxury.filter { it.designer == ClusterDesigner.LOEWE }.map { it.id }.toSet())
        } finally {controller.pause().stop().destroy()}
    }
}
