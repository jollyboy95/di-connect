package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.andrerinas.openheadunit.DiConnectViews
import android.graphics.Path
import android.os.SystemClock
import com.shilapi.xcertplay.host.R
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WideWindowStudyTest {
    @Test fun roadbookNativeCaptureAtApprovedCaseAspect() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.ROADBOOK))
        // The approved artwork's case is 1086x288 excluding its title and margins.
        // Give the real renderer enough outer space for the 1086x288 case, then
        // export only that case without stretching or drawing over a screenshot.
        val w = 1109
        val h = 304
        val panel = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val cover = Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(54,82,104))
        }
        val canvas = Canvas(panel)
        try {
            ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
            ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=true).apply {
                layout(0,0,w,h)
                setSnapshot(GwmVehicleData.Snapshot(72f,"D",null,null,null,SystemClock.elapsedRealtime()))
                setGuidance(ClusterTurnGuidance(3,0,350,"Harbour Road",
                    remainingSeconds=2520L,remainingMeters=38000L,arrivalEpochSeconds=1_800_012_000L))
                setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Demo Track",
                    artist="Sample Artist", durationMillis=260_000L,elapsedMillis=156_000L),cover))
                draw(canvas)
            }
            val shell = Bitmap.createBitmap(panel,11,4,1086,288)
            val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
            try {
                File(output,"roadbook-native-approved-aspect-simulated.png").outputStream().use {
                    assertTrue(shell.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            } finally {
                shell.recycle()
            }
        } finally {
            panel.recycle()
            cover.recycle()
        }
    }

    @Test fun roadbookNativeWithReferenceStyleMapFixtureKeepsSimulatedPositionAndCreditVisible() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.ROADBOOK))
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        for ((w,h) in listOf(1920 to 720,960 to 360)) {
            val provider = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(provider)
                // Test fixture only. Use the same sample backdrop as the gallery-sized app capture,
                // then add obvious synthetic visibility targets without reading vehicle or map data.
                ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                val point = (.47f * w).toInt() to (.78f * h).toInt()
                val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(203,241,255) }
                canvas.drawPath(Path().apply {
                    moveTo(point.first.toFloat(),point.second - .016f*h)
                    lineTo(point.first + .012f*w,point.second + .018f*h)
                    lineTo(point.first.toFloat(),point.second + .011f*h)
                    lineTo(point.first - .012f*w,point.second + .018f*h)
                    close()
                },mark)
                mark.textSize = .021f*h
                mark.textAlign = Paint.Align.RIGHT
                canvas.drawText("Sample map",.580f*w,.800f*h,mark)
                val rendered = provider.copy(Bitmap.Config.ARGB_8888,true)
                val withoutDirections = provider.copy(Bitmap.Config.ARGB_8888,true)
                val priorDirections = ClusterThemeStore.directionsCard(app)
                try {
                    ClusterThemeStore.setDirectionsCard(app,false)
                    val view = ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO).apply {
                        layout(0,0,w,h)
                        setMapWindow(theme.projectionWindow)
                        setSnapshot(GwmVehicleData.Snapshot(72f,"D",null,null,null,SystemClock.elapsedRealtime()))
                        setGuidance(ClusterTurnGuidance(3,0,350,"Harbour Road",
                            remainingSeconds=2520L,remainingMeters=38000L,arrivalEpochSeconds=1_800_012_000L))
                        setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Demo Track",
                            artist="Sample Artist",durationMillis=260_000L,elapsedMillis=156_000L),null))
                        draw(Canvas(withoutDirections))
                    }
                    ClusterThemeStore.setDirectionsCard(app,true)
                    view.draw(Canvas(rendered))
                    val changedEtaPixels = ((.105f*h).toInt()
                        until (.323f*h).toInt()).sumOf { y ->
                        ((.747f*w).toInt() until (.967f*w).toInt()).count { x ->
                            withoutDirections.getPixel(x,y) != rendered.getPixel(x,y)
                        }
                    }
                    assertTrue("The native screenshot must exercise enabled live guidance", changedEtaPixels > 40)
                    for ((left,top,right,bottom) in listOf(
                        floatArrayOf(.456f,.760f,.484f,.802f),floatArrayOf(.505f,.779f,.586f,.806f)
                    )) {
                        for (y in (h*top).toInt() until (h*bottom).toInt())
                            for (x in (w*left).toInt() until (w*right).toInt())
                                assertEquals("Fixture marker or credit changed at $x,$y",
                                    provider.getPixel(x,y),rendered.getPixel(x,y))
                    }
                    File(output,"roadbook-native-reference-map-fixture-$w.png").outputStream().use {
                        assertTrue(rendered.compress(Bitmap.CompressFormat.PNG,100,it))
                    }
                } finally {
                    ClusterThemeStore.setDirectionsCard(app,priorDirections)
                    withoutDirections.recycle()
                    rendered.recycle()
                }
            } finally {
                provider.recycle()
            }
        }
    }

    @Test fun roadbookPreservesProviderArrivalAndIndependentTurnDetails() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.ROADBOOK))
        val w = 960
        val h = 360
        val view = ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO).apply {
            layout(0,0,w,h)
            setMapWindow(theme.projectionWindow)
        }
        val arrow = Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.MAGENTA)
        }
        val before = ClusterThemeStore.directionsCard(app)
        val blank = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val roadOnly = blank.copy(Bitmap.Config.ARGB_8888,true)
        val provided = blank.copy(Bitmap.Config.ARGB_8888,true)
        val disabled = blank.copy(Bitmap.Config.ARGB_8888,true)
        try {
            ClusterThemeStore.setDirectionsCard(app,true)
            view.draw(Canvas(blank))
            // Rendering a partial update must not invent a distance or a direction.
            view.setGuidance(ClusterTurnGuidance(0,0,-1,"Harbour Road"))
            view.draw(Canvas(roadOnly))
            assertTrue((729..905).any { x ->
                (179..198).any { y -> blank.getPixel(x,y) != roadOnly.getPixel(x,y) }
            })
            assertEquals(blank.getPixel(724,185),roadOnly.getPixel(724,185))

            val guidance = DiConnectPlayViews.guidance(DiConnectViews.Guidance(
                3,0,350,"Harbour Road",remainingMeters=-1,remainingSeconds=-1,arrivalText="16:52"))
            assertEquals("16:52",guidance?.arrivalText)
            assertTrue(guidance?.remainingSeconds == null)
            view.setGuidance(guidance)
            view.setTurnImage(arrow)
            view.draw(Canvas(provided))
            assertEquals(Color.MAGENTA,provided.getPixel(724,185))
            assertTrue((725..900).any { x ->
                (65..113).any { y -> blank.getPixel(x,y) != provided.getPixel(x,y) }
            })

            ClusterThemeStore.setDirectionsCard(app,false)
            view.draw(Canvas(disabled))
            assertTrue("Roadbook must honour the disabled Navigation Card",blank.sameAs(disabled))
        } finally {
            ClusterThemeStore.setDirectionsCard(app,before)
            view.setTurnImage(null)
            for (bitmap in listOf(arrow,blank,roadOnly,provided,disabled)) bitmap.recycle()
        }
    }

    @Test fun roadbookRouteTextKeepsTheReferenceIndicatorAreaClear() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.ROADBOOK))
        val previous = ClusterThemeStore.directionsCard(app)
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        try {
            ClusterThemeStore.setDirectionsCard(app,true)
            for ((w,h) in listOf(1920 to 720,960 to 360)) {
                fun capture(details: Boolean, street: String = "Harbour Reserve Scenic Drive and Lookout"): Bitmap {
                    val panel = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(panel)
                    ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                    ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO).apply {
                        layout(0,0,w,h)
                        setMapWindow(theme.projectionWindow)
                        setGuidance(if (details) ClusterTurnGuidance(3,0,350,
                            street,
                            remainingSeconds=7020L,remainingMeters=38000L,arrivalText="16:52")
                        else ClusterTurnGuidance(0,0,-1,"",arrivalText="16:52"))
                        draw(canvas)
                    }
                    return panel
                }
                val route = capture(true)
                val eta = capture(false)
                val ordinary = capture(true,"Harbour Road")
                val alternate = capture(true,"Harbour Rock")
                try {
                    fun delta(l: Float,t: Float,r: Float,b: Float) =
                        ((t*h).toInt() until (b*h).toInt()).sumOf { y ->
                            ((l*w).toInt() until (r*w).toInt()).count { x ->
                                route.getPixel(x,y) != eta.getPixel(x,y)
                            }
                        }
                    // Screen-space from the prior photograph, with padding. This is not an OEM test.
                    assertEquals("App route text in the right indicator band",0,
                        delta(.893f,.377f,.934f,.548f))
                    assertTrue("Keep real duration readable above the reserved area",
                        delta(.885f,.341f,.972f,.374f)>24)
                    // Near the right edge, only the separator belongs in this narrow space
                    // between headline and metrics. It must not run through the metric glyphs.
                    assertTrue("Keep the ETA separator in the gap above journey metrics",
                        delta(.936f,.314f,.970f,.321f)>10)
                    assertEquals("No decorative line across the values at the edge",0,
                        delta(.833f,.329f,.854f,.342f))
                    assertTrue("Retain turn detail to the left of the reserved area",
                        delta(.779f,.507f,.889f,.548f)>24)
                    // If the text were still ellipsised after "Harbour Ro", these would look identical.
                    assertTrue("Ordinary street name must retain its distinguishing suffix",
                        ((.505f*h).toInt() until (.550f*h).toInt()).any { y ->
                            ((.78f*w).toInt() until (.892f*w).toInt()).any { x ->
                                ordinary.getPixel(x,y) != alternate.getPixel(x,y)
                            }
                        })
                    File(output,"roadbook-native-long-turn-$w.png").outputStream().use {
                        assertTrue(route.compress(Bitmap.CompressFormat.PNG,100,it))
                    }
                } finally {
                    route.recycle()
                    eta.recycle()
                    ordinary.recycle()
                    alternate.recycle()
                }
            }
        } finally {
            ClusterThemeStore.setDirectionsCard(app,previous)
        }
    }

    @Test fun roadbookNativeThreeDigitSpeedForFactoryClearanceReview() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.ROADBOOK))
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        for ((w,h) in listOf(1920 to 720,960 to 360)) {
            fun capture(speed: Float?): Bitmap {
                val panel = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                val canvas = Canvas(panel)
                ClusterThemePreview.drawMap(canvas,w.toFloat(),h.toFloat(),theme.projectionWindow)
                ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO).apply {
                    layout(0,0,w,h)
                    setMapWindow(theme.projectionWindow)
                    if (speed != null) setSnapshot(GwmVehicleData.Snapshot(
                        speed,"D",null,null,null,SystemClock.elapsedRealtime()))
                    draw(canvas)
                }
                return panel
            }
            // Synthetic stress case only. The H7 photograph is not part of this test or archive.
            val populated = capture(188f)
            val missing = capture(null)
            val difference = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            try {
                var changed = 0
                var firstY = h
                var lastY = 0
                for (y in 0 until h) for (x in 0 until (.20f*w).toInt()) {
                    if (populated.getPixel(x,y) != missing.getPixel(x,y)) {
                        // Opaque highlight identifies the measured app speed footprint for review.
                        difference.setPixel(x,y,Color.MAGENTA)
                        firstY = minOf(firstY,y)
                        lastY = maxOf(lastY,y)
                        changed++
                    }
                }
                assertTrue("Three-digit render must change real speed-glyph pixels",changed > 100)
                assertTrue("Speed painted above the new lower-recess band: $firstY",
                    firstY >= (.823f*h).toInt())
                assertTrue("Speed painted into the bottom trim: $lastY",lastY < (.938f*h).toInt())
                for ((name,bitmap) in listOf("synthetic-188" to populated,"speed-glyph-delta" to difference)) {
                    File(output,"roadbook-native-$name-$w.png").outputStream().use {
                        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
                    }
                }
            } finally {
                for (bitmap in listOf(populated,missing,difference)) bitmap.recycle()
            }
        }
    }

    @Test fun roadbookLayersRemainIndependentAtNativePanelSize() {
        val app = RuntimeEnvironment.getApplication()
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.ROADBOOK))
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        for ((w, h) in listOf(1920 to 720, 960 to 360)) {
            val window = theme.projectionWindow
            val bounds = window.pixels(w,h)
            assertTrue(window.valid && !window.full)
            assertTrue(bounds.right in (.74f*w).toInt()..(.76f*w).toInt())
            val safe = requireNotNull(window.safeContent)
            assertTrue(safe.valid)
            val rect = android.graphics.RectF(
                bounds.left + bounds.width * safe.left / 100f,
                bounds.top + bounds.height * safe.top / 100f,
                bounds.right - bounds.width * safe.right / 100f,
                bounds.bottom - bounds.height * safe.bottom / 100f)
            val opening = android.graphics.Region().apply {
                setPath(RoadbookDashboard.openingOnDisplay(w.toFloat(),h.toFloat()),
                    android.graphics.Region(0,0,w,h))
            }
            for (y in rect.top.toInt() until rect.bottom.toInt()) {
                assertTrue("Safe map content must fit under the sweep",
                    opening.contains(rect.left.toInt(),y) && opening.contains(rect.right.toInt(),y))
            }
            val mapLayer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val chromeLayer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val fitted = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            try {
                // A uniform test layer, not an imitation of the real provider map.
                val providerPixel = Color.rgb(25, 76, 105)
                // Draw just the requested rectangular map, with no simulated signal beyond its bounds.
                Canvas(mapLayer).drawRect(android.graphics.Rect(bounds.left,bounds.top,bounds.right,bounds.bottom),
                    Paint().apply { color = providerPixel })
                ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO).apply {
                    layout(0, 0, w, h)
                    setMapWindow(theme.projectionWindow)
                    draw(Canvas(chromeLayer))
                }
                Canvas(fitted).apply {
                    drawBitmap(mapLayer, 0f, 0f, null)
                    drawBitmap(chromeLayer, 0f, 0f, null)
                }
                fun at(bitmap: Bitmap, x: Float, y: Float) =
                    bitmap.getPixel((x * w).toInt(), (y * h).toInt())
                for ((x, y) in listOf(.42f to .48f, .60f to .85f, .33f to .070f, .56f to .800f)) {
                    assertEquals(providerPixel, at(mapLayer, x, y))
                    assertEquals(Color.TRANSPARENT, at(chromeLayer, x, y))
                    assertEquals(providerPixel, at(fitted, x, y))
                }
                // Neither the top nor the bottom should reveal a horizontal strip of map.
                for ((x,y) in listOf(.42f to .006f,.42f to .985f,.08f to .985f,.82f to .985f,.95f to .985f)) {
                    assertEquals(255, Color.alpha(at(chromeLayer,x,y)))
                    assertNotEquals(providerPixel,at(fitted,x,y))
                }
                val shelfX = .058f
                val shelfY = .843f
                assertEquals(providerPixel, at(mapLayer, shelfX, shelfY))
                assertEquals(Color.TRANSPARENT, at(mapLayer, .88f, .50f))
                assertEquals(255, Color.alpha(at(chromeLayer, .88f, .50f)))
                assertEquals(255, Color.alpha(at(chromeLayer, shelfX, shelfY)))
                assertEquals(at(chromeLayer, shelfX, shelfY), at(fitted, shelfX, shelfY))
                for ((name, bitmap) in listOf("provider-window" to mapLayer,
                    "chrome-transparent" to chromeLayer, "combined" to fitted)) {
                    File(output, "roadbook-layer-$name-$w.png").outputStream().use {
                        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                }
            } finally {
                mapLayer.recycle()
                chromeLayer.recycle()
                fitted.recycle()
            }
        }
    }

    @Test fun roadbookTypefaceIsPackagedAndDrawsCoreLiveLabels() {
        val app = RuntimeEnvironment.getApplication()
        val face = requireNotNull(androidx.core.content.res.ResourcesCompat.getFont(
            app,R.font.roadbook_inter_display_regular))
        val type = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face
            textSize = 44f
            fontFeatureSettings = "'tnum'"
        }
        assertTrue(type.measureText("10:42 pm") > 0f)
        assertEquals(type.measureText("111"),type.measureText("888"),.05f)
        assertTrue(type.measureText("38 km left") > 0f)
    }

    @Test fun roadbookApprovedTrimAssetContainsOnlyStationaryDetails() {
        val resources = RuntimeEnvironment.getApplication().resources
        val inset = android.graphics.BitmapFactory.Options().apply { inScaled = false }
        val trim = requireNotNull(android.graphics.BitmapFactory.decodeResource(
            resources,R.drawable.roadbook_reference_trim,inset))
        try {
            assertEquals(1086,trim.width)
            assertEquals(288,trim.height)
            val pixels = IntArray(trim.width*trim.height)
            trim.getPixels(pixels,0,trim.width,0,0,trim.width,trim.height)
            val ink = pixels.count { Color.alpha(it) > 0 }
            assertTrue("A decorative trim must never carry the whole concept bitmap",
                ink in 1..(pixels.size / 10))
            val protected = listOf(Rect(44,206,190,265),Rect(300,24,650,264),
                Rect(804,28,1060,156),Rect(744,174,1063,263))
            for (box in protected)
                for (y in box.top until box.bottom)
                    for (x in box.left until box.right)
                        assertEquals("Source speed, map, trip and media must be absent at $x,$y",
                            Color.TRANSPARENT,pixels[y*trim.width+x])
        } finally {
            trim.recycle()
        }
    }

    @Test fun roadbookArtboardStretchesWithoutReflowingItsContour() {
        val w = RoadbookDashboard.DESIGN_WIDTH
        val h = RoadbookDashboard.DESIGN_HEIGHT
        val reference = RoadbookDashboard.openingOnDisplay(w,h)
        fun bounds(path: Path) = android.graphics.RectF().also { path.computeBounds(it,true) }
        val ref = bounds(reference)
        for ((pw,ph) in listOf(1920f to 720f,960f to 360f,1440f to 720f)) {
            val actual = bounds(RoadbookDashboard.openingOnDisplay(pw,ph))
            assertEquals(ref.left/w, actual.left/pw,.0001f)
            assertEquals(ref.right/w, actual.right/pw,.0001f)
            assertEquals(ref.top/h, actual.top/ph,.0001f)
            assertEquals(ref.bottom/h, actual.bottom/ph,.0001f)
        }
    }

    @Test fun wideWindowUsesRealMediaAndPreservesMapAndFactoryRegions() {
        val app = RuntimeEnvironment.getApplication()
        val deck = ClusterThemes.builtIn.single { it.id == "horizon" }
        val pano = sequenceOf(File("../_integration/themes.json"), File("_integration/themes.json"))
            .first { it.isFile }.readText().let(ThemePacks::parse)
            .single { it.id == ThemePacks.ID_PREFIX + "map-panoramic" }
        val output = File("build/reports/gwm-cluster/wide-map-study").apply { mkdirs() }
        val now = SystemClock.elapsedRealtime()
        val snapshot = GwmVehicleData.Snapshot(64f, "D", 72f, 480f, 22f, now, 35500f, -6f, 2500f)
        val turn = ClusterTurnGuidance(3, 0, 350, "Harbour Road")
        val cover = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val coverColour = Color.rgb(134, 74, 141)
        Canvas(cover).apply {
            drawColor(coverColour)
            drawCircle(70f, 23f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(246, 212, 148) })
            drawRect(0f, 64f, 96f, 96f, Paint().apply { color = Color.rgb(57, 128, 139) })
        }
        val media = CarPlayNowPlaying(title = "Night Drive", artist = "Coastline",
            durationMillis = 200_000L, elapsedMillis = 104_000L)
        for ((w,h) in listOf(1920 to 720, 960 to 360)) for (dark in listOf(true, false)) {
            val base = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            Canvas(base).apply {
                drawColor(if (dark) Color.rgb(22,43,65) else Color.rgb(220,233,235))
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (dark) Color.rgb(58,86,110) else Color.rgb(153,179,192)
                    strokeWidth = .005f*h
                }
                for (i in -3..14) {
                    val x = .08f * i
                    drawLine(x*w, 0f, (x-.20f)*w, h.toFloat(), paint)
                    drawLine(0f, x*h, w.toFloat(), (x+.22f)*h, paint)
                }
            }
            val route = base.copy(Bitmap.Config.ARGB_8888, true)
            Canvas(route).drawPath(Path().apply {
                moveTo(.53f*w,.08f*h); lineTo(.53f*w,.28f*h)
                quadTo(.53f*w,.34f*h,.49f*w,.42f*h)
                quadTo(.46f*w,.45f*h,.48f*w,.56f*h); lineTo(.51f*w,.78f*h)
            }, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(28,183,233); style = Paint.Style.STROKE; strokeWidth = .012f*h
                strokeCap = Paint.Cap.ROUND
            })
            fun draw(theme: ClusterTheme = deck, comparison: Boolean = false, active: Boolean = true,
                     widgets: Boolean = true, info: CarPlayNowPlaying = media, artwork: Bitmap? = cover): Bitmap {
                val bitmap = (if (active) route else base).copy(Bitmap.Config.ARGB_8888, true)
                val view = ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO, preview = true)
                view.layout(0,0,w,h)
                if (active) {
                    view.setSnapshot(snapshot)
                    view.setGuidance(turn)
                    view.setPreviewMusic(ClusterMusicState.Snapshot(info, artwork))
                }
                val canvas = Canvas(bitmap)
                if (comparison) view.draw(canvas) else view.drawWideStage(canvas, widgets, widgets)
                return bitmap
            }
            val actual = retiredWideStage()
            val proposed = draw(theme = actual, comparison = true)
            val off = draw(widgets = false)
            val idle = draw(active = false)
            val placeholder = draw(info = media.copy(durationMillis = null, elapsedMillis = null), artwork = null)
            val horizon = draw(comparison = true)
            val panorama = draw(theme = pano, comparison = true)
            fun pixel(b: Bitmap,x: Float,y: Float) = b.getPixel((x*w).toInt(), (y*h).toInt())
            fun unchanged(front: Bitmap, back: Bitmap, x0: Float,y0: Float,x1: Float,y1: Float) {
                for (y in (y0*h).toInt() until (y1*h).toInt() step 2)
                    for (x in (x0*w).toInt() until (x1*w).toInt() step 2)
                        assertEquals("Overlay entered reserved area at $x,$y", back.getPixel(x,y), front.getPixel(x,y))
            }
            for ((front,back) in listOf(proposed to route, off to route, idle to base, placeholder to route)) {
                unchanged(front,back,.35f,.07f,.72f,.805f)
                unchanged(front,back,.05f,.802f,.198f,.99f)
                unchanged(front,back,.445f,.923f,.58f,.99f)
                unchanged(front,back,.755f,.404f,.99f,.745f)
                unchanged(front,back,.75f,.923f,.835f,.99f)
                unchanged(front,back,.895f,.174f,.99f,.396f)
            }
            for ((front,back) in listOf(off to route,idle to base)) {
                unchanged(front,back,.04f,.49f,.33f,.765f)
                unchanged(front,back,.08f,.14f,.31f,.29f)
            }
            assertEquals(coverColour,pixel(proposed,.075f,.546f))
            assertNotEquals(coverColour,pixel(placeholder,.075f,.546f))
            assertEquals(Color.rgb(117,219,240),pixel(proposed,.12f,.732f))
            assertEquals(Color.rgb(24,39,58),pixel(placeholder,.12f,.732f))
            fun save(name: String, vararg frames: Bitmap) {
                val sheet = Bitmap.createBitmap(w,h*frames.size,Bitmap.Config.ARGB_8888)
                Canvas(sheet).apply {
                    frames.forEachIndexed { i,frame -> drawBitmap(frame,0f,i*h.toFloat(),null) }
                }
                val mode = if (dark) "dark" else "light"
                File(output,"wide-map-$name-$w-$mode.png").outputStream().use {
                    assertTrue(sheet.compress(Bitmap.CompressFormat.PNG,100,it))
                }
                sheet.recycle()
            }
            // Four independent directions, only reachable from this native test.
            fun sibling(index: Int, withData: Boolean): Bitmap {
                val reference = (if (withData) route else base).copy(Bitmap.Config.ARGB_8888, true)
                if (index == 0) {
                    // Fixture only: model the separate physical screen area; don't negotiate it.
                    Canvas(reference).drawRect(0f,0f,.305f*w,h.toFloat(),
                        Paint().apply { color = Color.rgb(7,14,23) })
                }
                val bitmap = reference.copy(Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(bitmap)
                val ui = if (withData) ClusterMusicState.Snapshot(media, cover) else ClusterMusicState.Snapshot()
                val speed = if (withData) 64f else null
                val range = if (withData) 480f else null
                val kw = if (withData) -23f else null
                val instruction = if (withData) turn.copy(arrivalEpochSeconds = 1_800_012_000L) else null
                when (index) {
                    0 -> ThemedClusterView(app, deck, ClusterConnection.ANDROID_AUTO, preview = true).apply {
                        layout(0,0,w,h)
                        if (withData) {
                            setSnapshot(snapshot)
                            setGuidance(turn)
                            setPreviewMusic(ui)
                        }
                        drawMediaWingStudy(canvas, withData, withData)
                    }
                    1 -> GenesisTourStudy.draw(canvas,w.toFloat(),h.toFloat(),speed,range,kw,ui,instruction)
                    2 -> {
                        RetroSportStudy.draw(canvas,w.toFloat(),h.toFloat(),speed,range,kw,ui,instruction)
                        unchanged(bitmap,reference,.34f,.10f,.75f,.91f)
                        assertNotEquals(pixel(reference,.10f,.23f),pixel(bitmap,.10f,.23f))
                        if (!withData) {
                            unchanged(bitmap,reference,.045f,.405f,.328f,.513f) // no fake route
                            unchanged(bitmap,reference,.045f,.659f,.328f,.775f) // no idle media
                        }
                    }
                    3 -> ThemedClusterView(app, retiredSkyline(),
                        ClusterConnection.ANDROID_AUTO, preview = true).apply {
                        layout(0,0,w,h)
                        if (withData) {
                            setSnapshot(snapshot)
                            setGuidance(instruction)
                            setPreviewMusic(ui)
                        }
                        draw(canvas)
                        unchanged(bitmap,reference,.36f,.17f,.73f,.91f)
                    }
                    4 -> {
                        ForgedTouringInstrument.draw(canvas, w, h, speed, range, kw)
                        unchanged(bitmap,reference,0f,0f,1f,.195f) // upper OEM telltales and gear
                        unchanged(bitmap,reference,0f,.763f,1f,1f) // lower OEM signs and READY
                        unchanged(bitmap,reference,.26f,.19f,1f,.77f) // map and provider rail
                        assertNotEquals(pixel(reference,.14f,.45f), pixel(bitmap,.14f,.45f))
                    }
                }
                unchanged(bitmap,reference,.755f,.404f,.99f,.745f) // provider card
                unchanged(bitmap,reference,.895f,.174f,.99f,.396f) // stock warnings
                unchanged(bitmap,reference,.05f,.802f,.198f,.99f) // EV, sign and lanes
                unchanged(bitmap,reference,.445f,.923f,.58f,.99f) // READY and gear
                unchanged(bitmap,reference,.75f,.923f,.835f,.99f) // drive mode
                if (index == 0) unchanged(bitmap,reference,.305f,0f,.999f,.999f) // map separate from wing
                reference.recycle()
                return bitmap
            }
            val skyline = retiredSkyline()
            val noWidgets = route.copy(Bitmap.Config.ARGB_8888, true)
            val normalSkyline = ThemedClusterView(app, skyline, ClusterConnection.ANDROID_AUTO, preview = true)
            normalSkyline.layout(0,0,w,h)
            normalSkyline.setSnapshot(snapshot)
            normalSkyline.setGuidance(turn)
            normalSkyline.setPreviewMusic(ClusterMusicState.Snapshot(media, cover))
            normalSkyline.drawSkyline(Canvas(noWidgets), musicEnabled = false, guidanceEnabled = false)
            unchanged(noWidgets,route,.04f,.577f,.324f,.763f)
            assertEquals(Color.rgb(8,17,27), pixel(noWidgets,.34f,.09f)) // no turn separator or arrow
            noWidgets.recycle()
            val siblings = List(4) { sibling(it, true) }
            val missing = List(4) { sibling(it, false) }
            save("concepts", *siblings.toTypedArray())
            save("concepts-unavailable", *missing.toTypedArray())
            val forged = listOf(sibling(4, true), sibling(4, false))
            save("forged-touring-proof", *forged.toTypedArray())
            forged.forEach(Bitmap::recycle)
            // Geometry rehearsal only. This simulates the map surface already
            // being confined to the existing Centre Stage window; no negotiation.
            val centreReference = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            Canvas(centreReference).apply {
                drawColor(Color.rgb(14,21,24))
                drawBitmap(route,null,Rect(w/4,0,w*3/4,h),null)
            }
            val musicSnapshot = ClusterMusicState.Snapshot(media,cover)
            val centreWindow = DiConnectViews.MapWindow(.25f,.75f)
            val withDock = centreReference.copy(Bitmap.Config.ARGB_8888,true)
            ForgedTouringInstrument.draw(Canvas(withDock),w,h,64f,480f,-23f)
            ForgedTouringProof.drawMediaDock(Canvas(withDock),w,h,centreWindow,musicSnapshot,true)
            unchanged(withDock,centreReference,.25f,0f,.75f,1f)
            unchanged(withDock,centreReference,.75f,0f,1f,.49f)
            unchanged(withDock,centreReference,.75f,.76f,1f,1f)
            assertEquals(coverColour,pixel(withDock,.804f,.58f))
            val fullWithDockRequested = route.copy(Bitmap.Config.ARGB_8888,true)
            ForgedTouringProof.drawMediaDock(Canvas(fullWithDockRequested),w,h,DiConnectViews.MapWindow.FULL,musicSnapshot,true)
            unchanged(fullWithDockRequested,route,0f,0f,1f,1f)
            val centreButDisabled = centreReference.copy(Bitmap.Config.ARGB_8888,true)
            ForgedTouringProof.drawMediaDock(Canvas(centreButDisabled),w,h,centreWindow,musicSnapshot,false)
            unchanged(centreButDisabled,centreReference,0f,0f,1f,1f)
            ForgedTouringProof.drawMediaDock(Canvas(centreButDisabled),w,h,centreWindow,ClusterMusicState.Snapshot(),true)
            unchanged(centreButDisabled,centreReference,0f,0f,1f,1f)
            ForgedTouringInstrument.draw(Canvas(fullWithDockRequested),w,h,64f,480f,-23f)
            save("forged-window-geometry",fullWithDockRequested,withDock)
            val forgedTheme = ClusterThemes.byId(ClusterThemes.FORGED_TOURING)!!.copy(id = "pack-forged-touring")
            assertEquals(ClusterTheme.FORGED_WINDOW, forgedTheme.projectionWindow)
            val forgeBounds = forgedTheme.projectionWindow.pixels(w,h)
            val forgeReference = base.copy(Bitmap.Config.ARGB_8888,true)
            Canvas(forgeReference).apply {
                drawColor(Color.BLACK)
                drawBitmap(route,null,android.graphics.Rect(forgeBounds.left,forgeBounds.top,
                    forgeBounds.right,forgeBounds.bottom),null)
            }
            assertTrue(forgedTheme.availableFor(ClusterConnection.ANDROID_AUTO))
            assertTrue(!forgedTheme.availableFor(ClusterConnection.CARPLAY))
            fun candidate(source: Bitmap, withData: Boolean, window: DiConnectViews.MapWindow): Bitmap {
                val bitmap = source.copy(Bitmap.Config.ARGB_8888, true)
                ThemedClusterView(app, forgedTheme, ClusterConnection.ANDROID_AUTO).apply {
                    layout(0,0,w,h)
                    setMapWindow(window)
                    if (withData) setSnapshot(snapshot)
                    // The actual onDraw honours the user settings; explicit preview
                    // states below also exercise nav/media without changing preferences.
                    draw(Canvas(bitmap))
                }
                return bitmap
            }
            val centreComposite = (forgeReference.copy(Bitmap.Config.ARGB_8888,true)).also { bitmap ->
                ThemedClusterView(app, forgedTheme, ClusterConnection.ANDROID_AUTO, preview = true).apply {
                    layout(0,0,w,h)
                    setSnapshot(snapshot)
                    setGuidance(turn)
                    setPreviewMusic(musicSnapshot)
                    draw(Canvas(bitmap))
                }
            }
            val emptyComposite = candidate(forgeReference,false,forgedTheme.projectionWindow)
            val beforeReconnect = candidate(route,true,DiConnectViews.MapWindow.FULL)
            for (composite in listOf(centreComposite,emptyComposite)) {
                val pixelCount = forgeBounds.width*forgeBounds.height
                val expected = IntArray(pixelCount)
                val actual = IntArray(pixelCount)
                forgeReference.getPixels(expected,0,forgeBounds.width,forgeBounds.left,forgeBounds.top,
                    forgeBounds.width,forgeBounds.height)
                composite.getPixels(actual,0,forgeBounds.width,forgeBounds.left,forgeBounds.top,
                    forgeBounds.width,forgeBounds.height)
                assertTrue("Forged must not paint into any attached map pixel",expected.contentEquals(actual))
            }
            unchanged(beforeReconnect,route,.25f,0f,1f,1f)
            // The stock EV, speed sign and lane indicator occupy the lower left on H7.
            // Decoration is allowed behind them; app telemetry must not enter that area.
            unchanged(centreComposite,emptyComposite,.015f,.77f,.243f,.93f)
            assertEquals(coverColour,pixel(centreComposite,.823f,.852f))
            assertNotEquals(coverColour,pixel(emptyComposite,.823f,.852f))
            save("forged-candidate",centreComposite,emptyComposite,beforeReconnect)
            val lens = ClusterThemes.byId(ClusterThemes.JUNCTION_LENS)!!
            val lensWindow = lens.projectionWindow
            assertEquals(DiConnectViews.MapWindow.SafeContent(13,8,24,10),lensWindow.safeContent)
            val lensBounds = lensWindow.pixels(w, h)
            val lensPath = JunctionLensArtboard.mapOpening(lensWindow, w, h)
            val lensBackground = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(lensBackground).apply {
                drawColor(Color.BLACK)
                val held = save()
                clipPath(lensPath)
                drawBitmap(route, null, Rect(lensBounds.left, lensBounds.top, lensBounds.right, lensBounds.bottom), null)
                restoreToCount(held)
            }
            fun junction(metres: Int, playing: Boolean = false, matching: Boolean = true): Bitmap {
                val bitmap = (if (matching) lensBackground else route).copy(Bitmap.Config.ARGB_8888, true)
                ThemedClusterView(app, lens, ClusterConnection.ANDROID_AUTO, preview = matching).apply {
                    layout(0, 0, w, h)
                    setSnapshot(snapshot)
                    if (metres >= 0) setGuidance(turn.copy(distanceMeters = metres,
                        arrivalEpochSeconds = 1_800_000_000L))
                    if (playing) setPreviewMusic(musicSnapshot)
                    draw(Canvas(bitmap))
                }
                return bitmap
            }
            val cruise = junction(800)
            val near = junction(80)
            val idleLens = junction(-1)
            val lensPlaying = junction(800, playing = true)
            val lensUnmatched = junction(800, matching = false)
            assertTrue(app.resources.openRawResource(R.font.junction_manrope).use { it.read() >= 0 })
            save("junction-lens-candidate", cruise, near, idleLens, lensPlaying, lensUnmatched)
            val lensMask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(lensMask).apply {
                clipPath(lensPath)
                drawColor(Color.WHITE)
            }
            val rect = lensBounds
            val exactLensMap = IntArray(rect.width * rect.height)
            val lensPixels = IntArray(exactLensMap.size)
            val maskPixels = IntArray(exactLensMap.size)
            lensBackground.getPixels(exactLensMap, 0, rect.width, rect.left, rect.top, rect.width, rect.height)
            lensMask.getPixels(maskPixels, 0, rect.width, rect.left, rect.top, rect.width, rect.height)
            for (frame in listOf(cruise, near, idleLens, lensPlaying)) {
                frame.getPixels(lensPixels, 0, rect.width, rect.left, rect.top, rect.width, rect.height)
                val differentAt = exactLensMap.indices.firstOrNull { i ->
                    if (exactLensMap[i] == lensPixels[i]) return@firstOrNull false
                    val x = i % rect.width
                    val y = i / rect.width
                    x in 1 until rect.width - 1 && y in 1 until rect.height - 1 &&
                        (-1..1).all { dy -> (-1..1).all { dx ->
                            maskPixels[(y + dy) * rect.width + x + dx] == Color.WHITE
                        } }
                }
                assertTrue("The lens painted into the attached map at $differentAt", differentAt == null)
                unchanged(frame, lensBackground, .25f, .085f, .662f, .92f) // route
                unchanged(frame, lensBackground, .604f, .767f, .662f, .925f) // credit band within requested provider padding
            }
            lensMask.recycle()
            assertNotEquals(pixel(cruise, .735f, .61f), pixel(lensBackground, .735f, .61f))
            unchanged(lensUnmatched, route, 0f, 0f, 1f, 1f)
            unchanged(cruise, near, 0f, 0f, .24f, 1f)
            unchanged(cruise, lensPlaying, .015f, .77f, .215f, .96f)
            unchanged(cruise, lensPlaying, .448f, .885f, .577f, .96f)
            // Conservative photo-derived exclusion for the parked H7's lower-right stock symbol.
            unchanged(cruise, lensPlaying, .938f, .749f, .999f, .888f)

            assertTrue((.38f*h).toInt().until((.70f*h).toInt()).any { y ->
                (.78f*w).toInt().until((.981f*w).toInt()).any { x -> cruise.getPixel(x,y) != near.getPixel(x,y) }
            })
            assertEquals(coverColour, pixel(lensPlaying, .814f, .779f))
            assertNotEquals(coverColour, pixel(cruise, .814f, .779f))
            listOf(centreComposite,emptyComposite,beforeReconnect,centreReference,forgeReference,withDock,
                fullWithDockRequested,centreButDisabled,cruise,near,idleLens,lensPlaying,lensUnmatched,
                lensBackground).forEach(Bitmap::recycle)
            // Opal overlays an unscaled provider stream. Compare the open map to the
            // original pixels and the stock zones to the same plate without live data.
            run {
                val opal = requireNotNull(ClusterThemes.byId(ClusterThemes.OPAL_TOURER))
                val full = opal.projectionWindow
                assertEquals(DiConnectViews.MapWindow.FULL, full)
                assertTrue(full.valid && full.full)
                assertTrue(opal.availableFor(ClusterConnection.ANDROID_AUTO))
                assertTrue(!opal.availableFor(ClusterConnection.CARPLAY))
                val s = w / 960
                fun render(source: Bitmap, live: Boolean, mismatch: Boolean = false): Bitmap {
                    val frame = source.copy(Bitmap.Config.ARGB_8888, true)
                    ThemedClusterView(app, opal, ClusterConnection.ANDROID_AUTO, preview = !mismatch).apply {
                        layout(0, 0, w, h)
                        setMapWindow(if (mismatch) centreWindow else full)
                        if (live) {
                            setSnapshot(snapshot)
                            setGuidance(turn.copy(remainingSeconds = 2520L, remainingMeters = 38000L,
                                arrivalEpochSeconds = 1_800_012_000L))
                            setPreviewMusic(musicSnapshot)
                        }
                        draw(Canvas(frame))
                    }
                    return frame
                }
                val active = render(route, true)
                val neutral = render(route, false)
                val parked = render(base, false)
                val unmatched = render(route, true, mismatch = true)
                save("opal-tourer-candidate", active, parked, unmatched)
                assertTrue("Opal must wait for the full window", unmatched.sameAs(route))
                assertEquals(coverColour, active.getPixel(778*s, 120*s))
                assertNotEquals(coverColour, parked.getPixel(778*s, 120*s))
                fun regionEqual(a: Bitmap, b: Bitmap, box: Rect): Boolean {
                    for (y in box.top*s until box.bottom*s) for (x in box.left*s until box.right*s)
                        if (a.getPixel(x, y) != b.getPixel(x, y)) return false
                    return true
                }
                for (box in listOf(Rect(440,130,521,246), Rect(0,253,66,280),
                    Rect(850,315,960,360), Rect(900,269,960,321))) {
                    assertTrue("Opal active map $box", regionEqual(active, route, box))
                    assertTrue("Opal idle map $box", regionEqual(parked, base, box))
                }
                for (box in listOf(Rect(14,277,234,346), Rect(430,318,555,360),
                    Rect(715,331,808,360), Rect(420,0,555,59))) {
                    assertTrue("Opal stock zone $box", regionEqual(active, neutral, box))
                }
                for (box in listOf(Rect(151,125,251,170), Rect(125,218,266,240),
                    Rect(889,140,928,232), Rect(700,168,855,226))) {
                    assertTrue("Opal live reading $box", !regionEqual(active, neutral, box))
                }
                for (box in listOf(Rect(370,63,615,110), Rect(340,280,636,309))) {
                    assertTrue("Opal route shown $box", !regionEqual(active, neutral, box))
                    assertTrue("Opal idle route hidden $box", regionEqual(parked, base, box))
                }
                listOf(active, neutral, parked, unmatched).forEach(Bitmap::recycle)
            }
            for ((id, name) in listOf(ClusterThemes.PANORAMA_GT to "panorama-gt",
                ClusterThemes.RALLY_WORKS to "rally-works",
                ClusterThemes.MATERIAL_MOTION to "material-motion-imported", ClusterThemes.ROADBOOK to "roadbook",
                ClusterThemes.SILVERGLASS to "silverglass", ClusterThemes.ONE_DRIVE to "one-drive")) {
                val original = ClusterThemes.byId(id)!!
                val theme = if (id == ClusterThemes.MATERIAL_MOTION) original.copy(id = "pack-material-motion") else original
                val aperture = theme.projectionWindow
                assertTrue(aperture.valid && !aperture.full)
                assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
                assertTrue(!theme.availableFor(ClusterConnection.CARPLAY))
                val bounds = aperture.pixels(w,h)
                val backdrop = base.copy(Bitmap.Config.ARGB_8888,true).apply {
                    Canvas(this).apply {
                        drawColor(Color.BLACK)
                        val clipped = save()
                        clipPath(aperture.visualPath(w,h))
                        drawBitmap(route,null,android.graphics.Rect(bounds.left,bounds.top,
                            bounds.right,bounds.bottom),null)
                        restoreToCount(clipped)
                    }
                }
                fun luxury(active: Boolean, preview: Boolean, source: Bitmap, trip: Boolean = true): Bitmap {
                    val frame = source.copy(Bitmap.Config.ARGB_8888,true)
                    ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview=preview).apply {
                        layout(0,0,w,h)
                        if (!preview && id == ClusterThemes.ROADBOOK) setMapWindow(ClusterTheme.FORGED_WINDOW)
                        if (active) {
                            setSnapshot(snapshot)
                            setGuidance(if (id in setOf(ClusterThemes.ROADBOOK, ClusterThemes.SILVERGLASS, ClusterThemes.ONE_DRIVE) && trip) turn.copy(
                                remainingSeconds = 2520L, remainingMeters = 38000L,
                                arrivalEpochSeconds = 1_800_012_000L) else turn)
                            setPreviewMusic(musicSnapshot)
                        }
                        draw(Canvas(frame))
                    }
                    return frame
                }
                val active = luxury(true,true,backdrop)
                val empty = luxury(false,true,backdrop)
                val unmatched = luxury(true,false,route)
                // Save the diagnostics before asserting; a regression still gets its own render.
                save("$name-candidate",active,empty,unmatched)
                val expected = IntArray(bounds.width * bounds.height)
                val observed = IntArray(expected.size)
                backdrop.getPixels(expected,0,bounds.width,bounds.left,bounds.top,bounds.width,bounds.height)
                val shape = if (id == ClusterThemes.ROADBOOK ||
                    aperture.contour != DiConnectViews.MapWindow.Contour.RECTANGULAR) {
                    val mask = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                    Canvas(mask).apply {
                        val layer = save()
                        clipPath(if (id == ClusterThemes.ROADBOOK)
                            RoadbookDashboard.openingOnDisplay(w.toFloat(),h.toFloat())
                            else aperture.visualPath(w,h))
                        drawColor(Color.WHITE)
                        restoreToCount(layer)
                    }
                    IntArray(expected.size).also {
                        mask.getPixels(it,0,bounds.width,bounds.left,bounds.top,bounds.width,bounds.height)
                        mask.recycle()
                    }
                } else null
                for (frame in listOf(active,empty)) {
                    frame.getPixels(observed,0,bounds.width,bounds.left,bounds.top,bounds.width,bounds.height)
                    val differentAt = expected.indices.firstOrNull { i ->
                        if (expected[i] == observed[i]) return@firstOrNull false
                        if (shape == null) return@firstOrNull true
                        // Skia rounds the contoured clip and the inverse chrome separately.
                        // Only their one-pixel shared edge may blend; all interior pixels are exact.
                        val x = i % bounds.width
                        val y = i / bounds.width
                        x in 1 until bounds.width - 1 && y in 1 until bounds.height - 1 &&
                            (-1..1).all { dy -> (-1..1).all { dx ->
                                shape[(y + dy) * bounds.width + x + dx] == Color.WHITE
                            } }
                    }
                    assertTrue("$name ${w}x$h changed an interior map pixel at " +
                        differentAt?.let { "${bounds.left + it % bounds.width},${bounds.top + it / bounds.width}" },
                        differentAt == null)
                    if (id == ClusterThemes.ROADBOOK) {
                        // The protected centre route stays untouched inside the resized provider.
                        unchanged(frame, backdrop, .26f, .16f, .60f, .899f)
                        unchanged(frame, backdrop, .26f, .050f, .60f, .087f)
                    } else if (shape != null) {
                        unchanged(frame, backdrop, .26f, .12f, .60f, .905f)
                    }
                }
                unchanged(unmatched,route,0f,0f,1f,1f)
                // Compare against the same neutral chrome without readings.
                unchanged(active,empty,.015f,if (id == ClusterThemes.ROADBOOK) .936f else .77f,.215f,.96f)
                unchanged(active,empty,.448f,.885f,.577f,.96f)
                val (dockX,dockY) = when (id) {
                    ClusterThemes.PANORAMA_GT -> .241f to .753f
                    ClusterThemes.RALLY_WORKS -> .734f to .673f
                    ClusterThemes.MATERIAL_MOTION -> .249f to .845f
                    ClusterThemes.ROADBOOK -> .724f to .653f // inside the source album, not its test accent
                    ClusterThemes.SILVERGLASS -> .097f to .405f
                    ClusterThemes.ONE_DRIVE -> .752f to .676f
                    else -> .792f to .822f
                }
                assertEquals(coverColour,pixel(active,dockX,dockY))
                assertNotEquals(coverColour,pixel(empty,dockX,dockY))
                if (id == ClusterThemes.SILVERGLASS) {
                    unchanged(active, empty, .015f, .405f, .061f, .63f) // amber factory zone
                    unchanged(active, empty, .448f, .04f, .577f, .16f) // gear
                }
                if (id == ClusterThemes.ROADBOOK) {
                    val turnOnly = luxury(true, true, backdrop, trip = false)
                    save("roadbook-turn-only", turnOnly)
                    // The ETA and turn/media slots use the full display coordinates.
                    unchanged(turnOnly, empty, .746f, .072f, .972f, .473f)
                    unchanged(active, turnOnly, .685f, .476f, .972f, .929f)
                    unchanged(active, backdrop, .26f, .16f, .60f, .899f) // centre route
                    assertEquals(Color.rgb(8,8,9),pixel(active,.95f,.980f)) // no exposed outside provider slot
                    assertNotEquals(pixel(backdrop,.065f,.827f), pixel(active,.065f,.827f)) // approved contour cuts the speed shelf
                    assertTrue((.225f*h).toInt().until((.415f*h).toInt()).any { y ->
                        (.755f*w).toInt().until((.972f*w).toInt()).any { x ->
                            active.getPixel(x,y) != turnOnly.getPixel(x,y)
                        }
                    })
                    turnOnly.recycle()
                }
                listOf(backdrop,active,empty,unmatched).forEach(Bitmap::recycle)
            }
            (siblings + missing).forEach(Bitmap::recycle)
            save("compare",horizon,panorama,proposed)
            save("states",placeholder,off,idle)
            listOf(base,route,proposed,off,idle,placeholder,horizon,panorama).forEach(Bitmap::recycle)
        }
        cover.recycle()
    }
}


internal fun retiredWideStage() = ClusterTheme(ClusterThemes.WIDE_STAGE, "Wide Stage", ThemeCategory.CONCEPT,
    layout = ClusterTheme.Layout.WIDE_STAGE, accent = Color.rgb(117, 219, 240), surface = Color.rgb(12, 23, 38))

internal fun retiredSkyline() = ClusterTheme(ClusterThemes.SKYLINE, "Skyline", ThemeCategory.CONCEPT,
    layout = ClusterTheme.Layout.SKYLINE, accent = Color.rgb(115, 216, 255), surface = Color.rgb(8, 17, 27))
