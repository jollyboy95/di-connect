package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.View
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

/** Every theme, on both connections, drawn by the real renderer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClusterThemesRenderTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun everyThemeDrawsAndAndroidAutoKeepsGooglesCardClear() {
        val (width, height) = 1920 to 720
        val background = Color.rgb(20, 125, 210)
        val output = File("build/reports/gwm-cluster/themes").apply { mkdirs() }
        val catalogue = sequenceOf(File("../_integration/themes.json"), File("_integration/themes.json"))
            .first { it.isFile }.readText().let(ThemePacks::parse)
        val renderThemes = (ClusterThemes.builtIn + catalogue + retiredWideStage() + retiredSkyline()).distinctBy { it.id }
        for (connection in ClusterConnection.entries) for (theme in renderThemes.filter { it.availableFor(connection) }) {
            if (theme.native != null) continue
            val view = ThemedClusterView(context, theme, connection, preview = true)
            view.setSnapshot(GwmVehicleData.Snapshot(54f, "D", 58f, 523f, 19f, SystemClock.elapsedRealtime(), 34868f, 35f, 1800f))
            view.setGuidance(ClusterTurnGuidance(3, 0, 300, "Pacific Hwy", arrivalEpochSeconds = System.currentTimeMillis() / 1000 + 900))
            view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title = "Joy.", artist = "RAYE",
                durationMillis = 200_000L, elapsedMillis = 90_000L)))
            view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, width, height)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(background)
            view.draw(Canvas(bitmap))
            File(output, "${theme.id}-${connection.name.lowercase()}.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            var drawn = 0
            for (y in 0 until height step 4) for (x in 0 until width / 3 step 4) if (bitmap.getPixel(x, y) != background) drawn++
            if (theme.layout in setOf(ClusterTheme.Layout.RALLY_WORKS, ClusterTheme.Layout.MATERIAL_MOTION, ClusterTheme.Layout.ONE_DRIVE)) {
                assertNotEquals("${theme.id} draws its instrument wing at right", background,
                    bitmap.getPixel((width * .85f).toInt(), (height * .52f).toInt()))
            } else assertTrue("${theme.id} on $connection draws its instruments", drawn > 500)
            // Google's card is hidden with the turn-card flag, so every Android Auto theme draws
            // Di-Connect's own directions somewhere; nothing needs keeping clear for Google.
            val approvedRibbon = theme.id in setOf("ribbon", "neon-ribbon")
            if (theme.id == ClusterThemes.OPAL_TOURER || theme.id == ClusterThemes.FORGED_TOURING ||
                theme.id == ClusterThemes.CO_PILOT || theme.id == ClusterThemes.CO_PILOT_STAGE) {
                assertNotEquals(background, bitmap.getPixel(480 * 2, 83 * 2))
                view.setGuidance(null)
                bitmap.eraseColor(background)
                view.draw(Canvas(bitmap))
                assertEquals(background, bitmap.getPixel(480 * 2, 83 * 2))
            } else if (theme.id == "mono-line") {
                assertNotEquals(background, bitmap.getPixel(630 * 2, 36 * 2))
                assertEquals(background, bitmap.getPixel(801 * 2, 187 * 2))
                view.setGuidance(null)
                bitmap.eraseColor(background)
                view.draw(Canvas(bitmap))
                assertEquals(background, bitmap.getPixel(630 * 2, 36 * 2))
            } else if (theme.layout == ClusterTheme.Layout.TOURING_DIAL) {
                view.setGuidance(null)
                val idle = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                idle.eraseColor(background)
                view.draw(Canvas(idle))
                var changed = 0
                for (y in 175*2 until 240*2) for (x in 765*2 until 960*2) {
                    if (idle.getPixel(x,y) != bitmap.getPixel(x,y)) changed++
                }
                assertTrue("${theme.id} $connection draws live guidance", changed > 100)
                idle.recycle()
            } else if (approvedRibbon) {
                // The two approved Ribbon designs place the live turn information
                // in a split top bar on both connections, rather than covering the
                // old right-hand provider window. Compare against no guidance so
                // static art alone cannot satisfy this assertion.
                view.setGuidance(null)
                val idle = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                idle.eraseColor(background)
                view.draw(Canvas(idle))
                fun changes(left: Int, top: Int, right: Int, bottom: Int): Int {
                    var n = 0
                    for (y in top * 2 until bottom * 2 step 2)
                        for (x in left * 2 until right * 2 step 2)
                            if (bitmap.getPixel(x, y) != idle.getPixel(x, y)) n++
                    return n
                }
                assertTrue("${theme.id} $connection draws the turn and distance", changes(305, 7, 430, 32) > 20)
                assertTrue("${theme.id} $connection draws the street", changes(532, 7, 762, 32) > 20)
                for ((x, y) in listOf(801 to 187, 739 to 162, 480 to 173, 920 to 341)) {
                    assertEquals("${theme.id} $connection preserves the map at $x,$y", background,
                        bitmap.getPixel(x * 2, y * 2))
                    assertEquals("${theme.id} $connection preserves the idle map at $x,$y", background,
                        idle.getPixel(x * 2, y * 2))
                }
                idle.recycle()
            } else if (connection == ClusterConnection.ANDROID_AUTO && theme.layout == ClusterTheme.Layout.WIDE_STAGE) {
                assertNotEquals("Wide Stage draws directions on the upper left", background,
                    bitmap.getPixel((width * .16f).toInt(), (height * .21f).toInt()))
                assertEquals("Wide Stage keeps the right provider area clear", background,
                    bitmap.getPixel((width * .835f).toInt(), (height * .52f).toInt()))
            } else if (connection == ClusterConnection.ANDROID_AUTO && theme.layout == ClusterTheme.Layout.SKYLINE) {
                assertNotEquals("Skyline draws its route information band", background,
                    bitmap.getPixel((width * .50f).toInt(), (height * .08f).toInt()))
                assertEquals("Skyline keeps the right provider area clear", background,
                    bitmap.getPixel((width * .835f).toInt(), (height * .52f).toInt()))
            } else if (connection == ClusterConnection.ANDROID_AUTO && theme.layout == ClusterTheme.Layout.PANORAMIC_HORIZON) {
                // Panoramic Horizon's own turn card is above the left instrument,
                // and the right side of the provider map remains visible.
                assertNotEquals("Panoramic Horizon draws directions on the upper left", background,
                    bitmap.getPixel((width * .10f).toInt(), (height * .18f).toInt()))
                assertEquals("Panoramic Horizon keeps the right provider area clear", background,
                    bitmap.getPixel((width * .835f).toInt(), (height * .52f).toInt()))
            } else if (connection == ClusterConnection.ANDROID_AUTO &&
                (theme.layout == ClusterTheme.Layout.DESIGNER_COLLECTION || theme.layout == ClusterTheme.Layout.OPTICAL_GLASS)) {
                view.setGuidance(null)
                val idle = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                idle.eraseColor(background)
                view.draw(Canvas(idle))
                val scale = width / 960
                // Change the road on the same plaque so its trim alone cannot pass.
                view.setGuidance(ClusterTurnGuidance(3, 0, 300, "Oak Street"))
                val alternate = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                alternate.eraseColor(background)
                view.draw(Canvas(alternate))
                var lettering = 0
                for (y in 53 * scale until 84 * scale) for (x in 362 * scale until 625 * scale) {
                    val pixel = bitmap.getPixel(x, y)
                    val ink = if (theme.id == ClusterThemes.BURBERRY_CHECK)
                        Color.red(pixel) < 95 && Color.green(pixel) < 80 && Color.blue(pixel) < 70
                    else Color.red(pixel) > 200 && Color.green(pixel) > 200 && Color.blue(pixel) > 180
                    if (ink && pixel != idle.getPixel(x, y) && pixel != alternate.getPixel(x, y)) lettering++
                }
                alternate.recycle()
                assertTrue("${theme.id} draws live directions below gear", lettering > 20 * scale * scale)
                for (y in 130 * scale until 245 * scale) for (x in 440 * scale until 520 * scale) {
                    assertEquals("${theme.id} active map at $x,$y", background, bitmap.getPixel(x, y))
                    assertEquals("${theme.id} idle map at $x,$y", background, idle.getPixel(x, y))
                }
                // Guidance must not alter either lower edge. Only the natural plate contour covers the map.
                for ((l, t, r, b) in listOf(listOf(0, 253, 65, 279), listOf(918, 330, 960, 360))) {
                    val uncovered = theme.id == ClusterThemes.CELINE_GOLD_EDGE ||
                        (l == 0 && theme.id == ClusterThemes.BURBERRY_CHECK)
                    for (y in t * scale until b * scale) for (x in l * scale until r * scale) {
                        val pixel = bitmap.getPixel(x, y)
                        assertEquals("${theme.id} stable edge at $x,$y", idle.getPixel(x, y), pixel)
                        if (uncovered) assertEquals(background, pixel)
                    }
                }
                for (y in 0 until 45 * scale) for (x in 420 * scale until 540 * scale) {
                    assertEquals("${theme.id} gear strip at $x,$y", idle.getPixel(x, y), bitmap.getPixel(x, y))
                }
                idle.recycle()
            } else if (connection == ClusterConnection.ANDROID_AUTO && theme.dim == 0 && theme.projectionWindow.full &&
                theme.layout != ClusterTheme.Layout.BAVARIAN && theme.layout != ClusterTheme.Layout.MUSIC_LOUNGE &&
                theme.layout !in conceptLayouts) {
                assertNotEquals("${theme.id} draws directions on the right", background,
                    bitmap.getPixel((width * .835f).toInt(), (height * .52f).toInt()))
            }
            // Touring dials and Pawstudio already compare live versus idle guidance on both connections above.
            if (theme.id != ClusterThemes.CO_PILOT && !approvedRibbon && theme.id != "mono-line" && theme.layout != ClusterTheme.Layout.TOURING_DIAL && connection == ClusterConnection.CARPLAY && theme.layout !in conceptLayouts) {
                assertNotEquals("${theme.id} draws the CarPlay directions card", background,
                    bitmap.getPixel((width * .77f).toInt(), (height * .45f).toInt()))
            }
            bitmap.recycle()
        }
    }

    private val conceptLayouts = setOf(ClusterTheme.Layout.TURBINE_LUXURY, ClusterTheme.Layout.PERFORMANCE_COCKPIT,
        ClusterTheme.Layout.MUSIC_PANORAMA, ClusterTheme.Layout.DAYLIGHT_FUTURE, ClusterTheme.Layout.SMOKED_GLASS,
        ClusterTheme.Layout.AURUM_TOUR, ClusterTheme.Layout.WOODLAND_RETREAT, ClusterTheme.Layout.AURORA_OPEN,
        ClusterTheme.Layout.HORIZON_RIBBON,ClusterTheme.Layout.ORBIT_GLASS,ClusterTheme.Layout.NIGHTFALL_AUDIO,
        ClusterTheme.Layout.AURORA_PLUS, ClusterTheme.Layout.ZEN, ClusterTheme.Layout.SPORT_ARC, ClusterTheme.Layout.HORIZON_BAR,
        ClusterTheme.Layout.FLOAT_CARDS, ClusterTheme.Layout.INDUSTRIAL, ClusterTheme.Layout.VERTICAL_STACK,
        ClusterTheme.Layout.SPLIT_BAR, ClusterTheme.Layout.STEALTH, ClusterTheme.Layout.ECLIPSE, ClusterTheme.Layout.FLOAT_GLASS,
        ClusterTheme.Layout.HORIZON_PLUS, ClusterTheme.Layout.PRISM, ClusterTheme.Layout.OVAL_FRAME, ClusterTheme.Layout.DUAL_DIAL,
        ClusterTheme.Layout.WIDE_HORIZON, ClusterTheme.Layout.ELONGATED,
        ClusterTheme.Layout.SIG_AURORA_EVO, ClusterTheme.Layout.SIG_ONYX, ClusterTheme.Layout.SIG_HORIZON, ClusterTheme.Layout.SIG_NEXUS, ClusterTheme.Layout.SIG_LUXE, ClusterTheme.Layout.SIG_TERRAIN, ClusterTheme.Layout.SIG_METRO, ClusterTheme.Layout.SIG_VELOCITY, ClusterTheme.Layout.SIG_SERENITY, ClusterTheme.Layout.SIG_NEBULA, ClusterTheme.Layout.SIG_CLASSIC, ClusterTheme.Layout.SIG_CRYSTAL, ClusterTheme.Layout.MAP_FOCUS, ClusterTheme.Layout.MAP_PANORAMIC, ClusterTheme.Layout.MAP_GLASS, ClusterTheme.Layout.MAP_TRIPLE_DIAL, ClusterTheme.Layout.MAP_COCKPIT, ClusterTheme.Layout.MAP_AURORA,
        ClusterTheme.Layout.SIG_FLOW, ClusterTheme.Layout.SIG_GALAXY, ClusterTheme.Layout.SIG_OPEN_ROAD, ClusterTheme.Layout.SIG_HYPERDRIVE, ClusterTheme.Layout.SIG_PLAY, ClusterTheme.Layout.SIG_ELITE, ClusterTheme.Layout.SIG_VISION, ClusterTheme.Layout.SIG_AERO, ClusterTheme.Layout.SIG_FACET)

    @Test fun materialPanelsDoNotInheritThePreviousShadowOpacity() {
        val catalogue = sequenceOf(File("../_integration/themes.json"), File("_integration/themes.json"))
            .first { it.isFile }.readText().let(ThemePacks::parse)
        for (layout in listOf(ClusterTheme.Layout.SMOKED_GLASS, ClusterTheme.Layout.DAYLIGHT_FUTURE)) {
            val theme = catalogue.first { it.layout == layout }
            val view = ThemedClusterView(context,theme,ClusterConnection.ANDROID_AUTO,preview=true)
            val w=960;val h=360
            view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
            view.layout(0,0,w,h)
            fun surface(background:Int):Int {
                val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(background);view.draw(Canvas(bitmap))
                val pixel=bitmap.getPixel((w*.10f).toInt(),(h*.13f).toInt());bitmap.recycle();return pixel
            }
            val dark=surface(Color.BLACK);val light=surface(Color.WHITE)
            assertTrue("${theme.name} must retain its material opacity over a bright map",
                kotlin.math.abs(Color.red(dark)-Color.red(light))<30 &&
                kotlin.math.abs(Color.green(dark)-Color.green(light))<30 &&
                kotlin.math.abs(Color.blue(dark)-Color.blue(light))<30)
        }
    }

    @Test fun conceptsRenderGuidanceOverMapAtFullAndCompactSizes() {
        val catalogue = sequenceOf(File("../_integration/themes.json"), File("_integration/themes.json"))
            .first { it.isFile }.readText().let(ThemePacks::parse)
        val concepts = (ClusterThemes.builtIn+catalogue).distinctBy{it.id}.filter { it.layout in conceptLayouts }
        assertEquals(63,concepts.size) // 13 earlier concepts, the nine-tile sheet, the glass set, the cockpit set and the 27 signature themes
        val output=File("build/reports/gwm-cluster/themes").apply{mkdirs()}
        val artwork=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888)
        val cover=Canvas(artwork)
        val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader=android.graphics.LinearGradient(0f,0f,300f,300f,Color.rgb(21,61,75),Color.rgb(215,163,105),android.graphics.Shader.TileMode.CLAMP)
        cover.drawRect(0f,0f,300f,300f,paint);paint.shader=null
        paint.color=Color.argb(140,10,30,40)
        for(i in 0..8) cover.drawRect(i*42f,140f-i*8f,i*42f+25f,300f,paint)
        for(connection in ClusterConnection.entries) for(theme in concepts.filter{it.availableFor(connection)}) for((w,h) in listOf(1920 to 720,960 to 360)) {
            val view=ThemedClusterView(context,theme,connection,preview=true)
            view.setSnapshot(GwmVehicleData.Snapshot(112f,"D",82f,380f,22f,SystemClock.elapsedRealtime(),35350f,-15f,2400f))
            view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Midnight Sun",artist="Ásgeir",
                durationMillis=277000L,elapsedMillis=134000L),artwork))
            view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));view.layout(0,0,w,h)
            fun render(guidance:ClusterTurnGuidance?):Bitmap {
                view.setGuidance(guidance)
                val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                val canvas=Canvas(bitmap)
                canvas.drawColor(Color.rgb(22,48,65))
                // Schematic test map only. Production always uses the phone's video.
                paint.color=Color.rgb(31,64,74)
                for(i in 0..22) for(j in 0..10) {
                    val x=i*w/22f;val y=j*h/10f
                    canvas.drawRect(x+3f,y+3f,x+w/29f,y+h/15f,paint)
                }
                paint.color=Color.rgb(82,112,129);paint.strokeWidth=h*.005f
                for(i in -5..20) canvas.drawLine(i*w/14f,0f,(i+3)*w/14f,h.toFloat(),paint)
                val route=android.graphics.Path().apply{moveTo(.5f*w,h.toFloat());cubicTo(.44f*w,.7f*h,.6f*w,.6f*h,.52f*w,.4f*h);lineTo(.56f*w,0f)}
                paint.style=android.graphics.Paint.Style.STROKE;paint.strokeWidth=h*.014f;paint.color=Color.rgb(71,215,218);canvas.drawPath(route,paint);paint.style=android.graphics.Paint.Style.FILL
                // Distinct map car marker, deliberately behind the theme like the real phone video.
                paint.color=Color.WHITE
                canvas.drawRoundRect(android.graphics.RectF(.51f*w,.70f*h,.535f*w,.765f*h),h*.008f,h*.008f,paint)
                val before=bitmap.copy(Bitmap.Config.ARGB_8888,false)
                view.draw(canvas)
                if(theme.layout in setOf(ClusterTheme.Layout.AURORA_OPEN,ClusterTheme.Layout.HORIZON_RIBBON,
                    ClusterTheme.Layout.ORBIT_GLASS,ClusterTheme.Layout.NIGHTFALL_AUDIO,ClusterTheme.Layout.PERFORMANCE_COCKPIT)) {
                    // A generous central corridor protects both the vehicle and the next stretch of road.
                    for(y in (h*.40f).toInt() until (h*.82f).toInt() step 7)
                        for(x in (w*.43f).toInt() until (w*.65f).toInt() step 7)
                            assertEquals("${theme.name} obscures the map vehicle/route at $x,$y",before.getPixel(x,y),bitmap.getPixel(x,y))
                }
                before.recycle()
                return bitmap
            }
            val empty=render(null)
            val active=render(ClusterTurnGuidance(3,0,1200,"Pacific Hwy",arrivalEpochSeconds=1793239080L,
                remainingSeconds=1680L,remainingMeters=24000L))
            var changed=0
            for(y in 0 until h step 4) for(x in 0 until w step 4) if(empty.getPixel(x,y)!=active.getPixel(x,y)) changed++
            assertTrue("${theme.name} preview hides its guidance",changed>100)
            File(output,"${theme.id}-concept-${w}${if(connection==ClusterConnection.CARPLAY) "-carplay" else ""}.png").outputStream().use{active.compress(Bitmap.CompressFormat.PNG,100,it)}
            empty.recycle();active.recycle()
        }
        artwork.recycle()
    }

    @Test fun choicesArePerConnectionUnlessOneThemeIsUsedForBoth() {
        ClusterThemeStore.setSameForBoth(context, false)
        ClusterThemeStore.select(context, ClusterConnection.ANDROID_AUTO, "rally")
        ClusterThemeStore.select(context, ClusterConnection.CARPLAY, "aviator")
        assertEquals("rally", ClusterThemeStore.selected(context, ClusterConnection.ANDROID_AUTO).id)
        assertEquals("aviator", ClusterThemeStore.selected(context, ClusterConnection.CARPLAY).id)
        ClusterThemeStore.setSameForBoth(context, true)
        assertEquals("rally", ClusterThemeStore.selected(context, ClusterConnection.CARPLAY).id)
        // Modern belongs to Android Auto; with one theme for both, CarPlay keeps its own original.
        ClusterThemeStore.select(context, ClusterConnection.ANDROID_AUTO, ClusterThemes.MODERN)
        assertEquals(ClusterThemes.GLASS, ClusterThemeStore.selected(context, ClusterConnection.CARPLAY).id)
        ClusterThemeStore.setSameForBoth(context, false)
    }

    @Test fun galleryPreviewsRenderForEveryTheme() {
        for (connection in ClusterConnection.entries) for (theme in ClusterThemes.availableFor(connection)) {
            val preview = ClusterThemePreview.render(context, theme, connection, 480, 180)
            assertEquals(480, preview.width)
            preview.recycle()
        }
    }

    @Test fun galleryArtworkExamples() {
        val output = File("build/reports/gwm-cluster/themes/gallery").apply { mkdirs() }
        val cases = listOf(
            ClusterThemes.MODERN to ClusterConnection.ANDROID_AUTO,
            ClusterThemes.GLASS to ClusterConnection.CARPLAY,
            "eucalypt-tour" to ClusterConnection.ANDROID_AUTO,
            "midnight-sapphire" to ClusterConnection.CARPLAY,
            "centre-stage" to ClusterConnection.ANDROID_AUTO,
        )
        cases.forEach { (id, connection) ->
            val theme = requireNotNull(ClusterThemes.byId(id))
            val image = ClusterThemePreview.render(context, theme, connection, 720, 270)
            try {
                for (x in 0 until image.width step 24) for (y in 0 until image.height step 24)
                    assertEquals("Transparent gallery pixel for $id at ($x, $y)", 255, Color.alpha(image.getPixel(x, y)))
                File(output, "$id.png").outputStream().use {
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally {
                image.recycle()
            }
        }
    }

    @Test fun theHudTakesEachThemesColourButStaysReadable() {
        for (theme in ClusterThemes.all) {
            val style = HudThemeStyle.forTheme(theme)
            for (color in listOf(style.arrow, style.text)) {
                val hsv = FloatArray(3)
                Color.colorToHSV(color, hsv)
                assertEquals("${theme.id} must be opaque on the HUD", 255, Color.alpha(color))
                assertTrue("${theme.id} is too dim for the HUD", hsv[2] >= HudThemeStyle.MIN_BRIGHTNESS - 0.01f)
            }
        }
        assertEquals(HudThemeStyle.PLAIN, HudThemeStyle.forTheme(ClusterThemes.byId(ClusterThemes.MODERN)!!))
        val nightOps = HudThemeStyle.forTheme(ClusterThemes.byId("night-ops")!!)
        assertTrue(Color.red(nightOps.arrow) > 200 && Color.green(nightOps.arrow) < 120)
    }

    @Test fun theDriverCanTurnTheHudThemeOff() {
        ClusterThemeStore.select(context, ClusterConnection.ANDROID_AUTO, "ember")
        assertTrue(ClusterThemeStore.hudFollowsTheme(context))
        assertNotEquals(HudThemeStyle.PLAIN, HudThemeStyle.of(context, ClusterConnection.ANDROID_AUTO))
        ClusterThemeStore.setHudFollowsTheme(context, false)
        assertEquals(HudThemeStyle.PLAIN, HudThemeStyle.of(context, ClusterConnection.ANDROID_AUTO))
        ClusterThemeStore.setHudFollowsTheme(context, true)
    }

    @Test fun androidAutosHudArrowIsDrawnInTheThemeColour() {
        ClusterThemeStore.select(context, ClusterConnection.ANDROID_AUTO, "ember")
        val hud = GwmAndroidAutoHeadUpView(context)
        hud.setGuidance(ClusterTurnGuidance(3, 0, 300, "Pacific Hwy"))
        hud.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY))
        hud.layout(0, 0, 480, 240)
        val bitmap = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888)
        hud.draw(Canvas(bitmap))
        var amber = 0
        for (y in 0 until 240) for (x in 0 until 480) {
            val p = bitmap.getPixel(x, y)
            if (Color.red(p) > 200 && Color.green(p) in 60..170 && Color.blue(p) < 70) amber++
        }
        bitmap.recycle()
        assertTrue("Ember's HUD arrow should be amber", amber > 40)
    }

    @Test fun themePacksAddDrawableThemesAndSkipUnknownStyles() {
        val pack = """{"version": 1, "themes": [
            {"id": "Sunset", "name": "Sunset", "category": "everyday", "layout": "orbit", "panel": "frost",
             "accent": "#FF8A3D", "charge": "#40C0FF", "surface": "#A0101018"},
            {"id": "future", "name": "Future", "layout": "hologram"},
            {"id": "", "name": "No id"},
            {"id": "modern", "name": "Not the built-in", "layout": "deck"}
        ]}"""
        val result = ThemePacks.install(context, pack)
        assertEquals(2, result.added)
        val sunset = ClusterThemes.byId("pack-sunset")!!
        assertEquals(ClusterTheme.Layout.ORBIT, sunset.layout)
        assertEquals(Color.rgb(255, 138, 61), sunset.accent)
        assertEquals(Color.argb(160, 16, 16, 24), sunset.surface)
        assertEquals("Modern", ClusterThemes.byId(ClusterThemes.MODERN)!!.name)
        assertTrue(ClusterThemes.byId("pack-modern") != null)
        assertTrue(ClusterThemes.all.none { it.name == "Future" })
        assertEquals(0, ThemePacks.install(context, pack).let { it.added + it.updated })
        // What is saved reads back the same.
        assertEquals(ThemePacks.parse(ThemePacks.serialize(ThemePacks.themes(context))), ThemePacks.themes(context))
        val bitmap = ClusterThemePreview.render(context, sunset, ClusterConnection.ANDROID_AUTO, 480, 180)
        assertEquals(480, bitmap.width)
        bitmap.recycle()
    }

    @Test(expected = IllegalArgumentException::class)
    fun aFileWithoutUsableThemesIsRefused() {
        ThemePacks.install(context, """{"themes": [{"id": "x", "name": "X", "speed": "warp"}]}""")
    }

    @Test fun splitThemesAskForAHalfWidthMapOnAndroidAutoOnly() {
        val split = ClusterThemes.byId("split-test")!!
        assertEquals(.5f to 1f, split.mapWindow)
        assertTrue(split.availableFor(ClusterConnection.ANDROID_AUTO))
        assertTrue(!split.availableFor(ClusterConnection.CARPLAY))
        assertEquals(null, ClusterThemes.byId(ClusterThemes.MODERN)!!.mapWindow)
        // The instruments stay in the left half; the right half is left to the map.
        val (width, height) = 1920 to 720
        val view = ThemedClusterView(context, split, ClusterConnection.ANDROID_AUTO, preview = true)
        view.setSnapshot(GwmVehicleData.Snapshot(54f, "D", 58f, 523f, 19f, SystemClock.elapsedRealtime(), 34868f, 35f, 1800f))
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.MAGENTA)
        view.draw(Canvas(bitmap))
        for (y in 0 until height step 6) for (x in width / 2 + 4 until width step 6)
            assertEquals("split draws over the map at $x,$y", Color.MAGENTA, bitmap.getPixel(x, y))
        assertNotEquals(Color.MAGENTA, bitmap.getPixel(width / 4, height / 2))
        // Draw again, as the car does every frame: the panel must stay solid, not see-through.
        bitmap.eraseColor(Color.MAGENTA)
        view.draw(Canvas(bitmap))
        val panel = bitmap.getPixel((width * .45f).toInt(), (height * .85f).toInt())
        assertTrue("the split panel lets the map show through: ${Integer.toHexString(panel)}", Color.red(panel) < 60)
        bitmap.recycle()
    }

    @Test fun centreStageLeavesTheMiddleToTheMap() {
        // The built-in Atelier now uses FULL. Imported CENTRE layouts retain the original aperture.
        for (theme in listOf(ClusterThemes.byId("centre-stage")!!,
            ClusterThemes.byId(ClusterThemes.CO_PILOT_STAGE)!!.copy(id = "pack-co-pilot-stage"))) {
            val id = theme.id
            assertEquals(.25f to .75f, theme.mapWindow)
            assertTrue(!theme.availableFor(ClusterConnection.CARPLAY))
            val (width, height) = 1920 to 720
            val view = ThemedClusterView(context, theme, ClusterConnection.ANDROID_AUTO, preview = true)
            view.setSnapshot(GwmVehicleData.Snapshot(72f, "D", 58f, 703f, 19f, SystemClock.elapsedRealtime(), 34116f, -40f))
            view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, width, height)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            for (pass in 0 until 2) { bitmap.eraseColor(Color.MAGENTA); view.draw(Canvas(bitmap)) }
            for (y in (height * .15f).toInt() until (height * .85f).toInt() step 6)
                for (x in (width * .3f).toInt() until (width * .7f).toInt() step 6)
                    assertEquals("$id draws over the map at $x,$y", Color.MAGENTA, bitmap.getPixel(x, y))
            assertTrue(Color.red(bitmap.getPixel((width * .02f).toInt(), (height * .2f).toInt())) < 60)
            File("build/reports/gwm-cluster/themes").mkdirs()
            File("build/reports/gwm-cluster/themes/$id-two-frames.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    @Test fun studioWindowsKeepNavigationPixelsClearAtBothPreviewSizes() {
        val file = sequenceOf(File("../_integration/themes.json"), File("_integration/themes.json")).first { it.isFile }
        val themes = ThemePacks.parse(file.readText()).filter { it.layout in setOf(
            ClusterTheme.Layout.HYBRID_SPORT, ClusterTheme.Layout.VAPORWAVE_STEREO,
            ClusterTheme.Layout.MUSIC_LOUNGE) }
        assertEquals(3, themes.size)
        for (theme in themes) for ((w, h) in listOf(1920 to 720, 960 to 360)) {
            val window = theme.mapWindow!!
            assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
            assertTrue(!theme.availableFor(ClusterConnection.CARPLAY))
            val view = ThemedClusterView(context, theme, ClusterConnection.ANDROID_AUTO, preview = true)
            view.setSnapshot(GwmVehicleData.Snapshot(54f, "D", 58f, 523f, 19f,
                SystemClock.elapsedRealtime(), 35096f, -35f, 1800f))
            view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title = "A very long song title that must fit",
                artist = "Fleetwood Mac", durationMillis = 200000L, elapsedMillis = 90000L)))
            view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.MAGENTA)
            view.draw(Canvas(bitmap))
            for (y in (h * .20f).toInt() until (h * .80f).toInt() step 5)
                for (x in (w * (window.first + .01f)).toInt() until (w * (window.second - .01f)).toInt() step 5)
                    assertEquals("${theme.id} overlaps navigation at $x,$y", Color.MAGENTA, bitmap.getPixel(x, y))
            bitmap.recycle()
        }
    }

    @Test fun directionsCardDrawsOnAndroidAutoOnlyWhenSwitchedOn() {
        val (width, height) = 1920 to 720
        fun draw(theme: ClusterTheme): Bitmap {
            val view = ThemedClusterView(context, theme, ClusterConnection.ANDROID_AUTO)
            view.setGuidance(ClusterTurnGuidance(3, 0, 300, "King St"))
            view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, width, height)
            return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.MAGENTA); view.draw(Canvas(it))
            }
        }
        val mono = ClusterThemes.byId("mono-line")!!
        ClusterThemeStore.setDirectionsCard(context, false)
        // Mono Line uses the compact upper-right turn banner on both connections.
        val cardX = 630 * 2
        val cardY = 36 * 2
        draw(mono).let { assertEquals(Color.MAGENTA, it.getPixel(cardX, cardY)); it.recycle() }
        ClusterThemeStore.setDirectionsCard(context, true)
        draw(mono).let { assertNotEquals(Color.MAGENTA, it.getPixel(cardX, cardY)); it.recycle() }
        // A theme with its own map window puts the card at the top of that window.
        draw(ClusterThemes.byId("split-test")!!).let {
            assertNotEquals(Color.MAGENTA, it.getPixel((width * .75f).toInt(), (height * .2f).toInt())); it.recycle()
        }
        ClusterThemeStore.setDirectionsCard(context, false)
    }

    @Test fun thePreviewRunsThroughEveryTurnAndEnds() {
        assertEquals(null, NavDemo.current())
        assertTrue(NavDemo.steps.size >= 10)
        assertTrue(NavDemo.steps.map { it.icon }.toSet().containsAll(listOf(2, 3, 8, 11, 15)))
        NavDemo.start()
        assertEquals(NavDemo.steps.first(), NavDemo.current())
        assertTrue(NavDemo.active)
        NavDemo.stop()
        assertEquals(null, NavDemo.current())
    }
}
