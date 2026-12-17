package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import com.andrerinas.openheadunit.DiConnectViews
import java.io.File
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class PanoramicHorizonDashboardTest {
    private val app = RuntimeEnvironment.getApplication()
    private val utc = TimeZone.getTimeZone("UTC")
    private val time = Instant.parse("2026-12-14T17:38:00Z").toEpochMilli()
    private val live = PanoramicHorizonDashboard.Frame(
        speedKph = 72f, fuelPercent = 54f, rangeKm = 418f, odometerKm = 12_640f, outsideTempC = 22f,
        guidance = PanoramicHorizonDashboard.Guidance("420 m", "Harbour Way", "5:42 pm ETA  ·  11 min  ·  7.2 km"),
        media = PanoramicHorizonDashboard.Media("Night Current", "Coastline", null, .42f),
    )

    @Test fun rustGlassStaysInsideMediaCard() {
        val out = File("build/reports/gwm-cluster/panoramic-rust-glass").apply { mkdirs() }
        for ((w,h) in sizes()) {
            val scale = w / 960
            for ((label,frame) in listOf("normal" to live, "wrapped" to live.copy(media =
                PanoramicHorizonDashboard.Media("A Long Song Title for the Widened Panoramic Horizon Music Card",
                    "Coastline", null, .42f)))) {
                val map = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                ClusterThemePreview.drawMap(Canvas(map), w.toFloat(), h.toFloat(), DiConnectViews.MapWindow.FULL)
                fun render(study: Boolean) = map.copy(Bitmap.Config.ARGB_8888,true).apply {
                    (if (study) PanoramicHorizonDashboard(app) else PanoramicHorizonDashboard(app, useRustMediaGlass = false)).draw(Canvas(this), w.toFloat(), h.toFloat(), frame, time, zone = utc)
                }
                val current = render(false)
                val rust = render(true)
                val a = IntArray(w*h)
                val b = IntArray(w*h)
                current.getPixels(a,0,w,0,0,w,h)
                rust.getPixels(b,0,w,0,0,w,h)
                var changed = 0
                for (i in a.indices) if (a[i] != b[i]) {
                    val x = i % w
                    val y = i / w
                    assertTrue("Effect outside card at $x,$y", x in 704*scale until 933*scale &&
                        y in 234*scale until (if (label == "normal") 303 else 311)*scale)
                    changed++
                }
                assertTrue("Expected visible glass difference", changed > 500 * scale * scale)
                for ((name,img) in listOf("current" to current, "rust" to rust)) {
                    File(out,"$label-$name-$w.png").outputStream().use {
                        assertTrue(img.compress(Bitmap.CompressFormat.PNG,100,it))
                    }
                }
                map.recycle()
                current.recycle()
                rust.recycle()
            }
        }
    }

    @Test fun newLayerDoesNotDrawOverFactoryOrProviderReservations() {
        val out = File("build/reports/gwm-cluster/panoramic-horizon").apply { mkdirs() }
        // Conservative software guards from relative H7 photo evidence. Not a measurement of
        // actual firmware overlays or proof that the phone credits land in a particular spot.
        val protected = listOf(
            RectF(446f,0f,515f,46f), RectF(0f,183f,50f,256f),
            RectF(18f,259f,151f,305f), RectF(426f,307f,536f,360f),
            RectF(737f,314f,810f,360f), RectF(819f,154f,915f,221f),
            RectF(850f,315f,960f,360f), RectF(362f,75f,721f,234f),
            RectF(362f,234f,704f,305f),
            RectF(838f,78f,877f,112f),
        )
        for ((w,h) in sizes()) {
            val painter = PanoramicHorizonDashboard(app)
            val map = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            ClusterThemePreview.drawMap(Canvas(map), w.toFloat(), h.toFloat(), DiConnectViews.MapWindow.FULL)
            val actual = map.copy(Bitmap.Config.ARGB_8888,true)
            painter.draw(Canvas(actual),w.toFloat(),h.toFloat(), live,time, arrow = { canvas, slot ->
                val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 2f }
                canvas.drawLine(slot.left+4f,slot.bottom-3f,slot.left+4f,slot.top+4f,ink)
                canvas.drawLine(slot.left+4f,slot.top+4f,slot.right-3f,slot.top+4f,ink)
            }, zone = utc)
            for (box in protected) assertArrayEquals("protected area $box at $w", select(map,box),select(actual,box))
            for (box in listOf(RectF(58f,192f,155f,240f), RectF(46f,314f,195f,338f),
                RectF(50f,54f,245f,109f), RectF(751f,241f,925f,297f))) {
                assertTrue("expected app reading at $box", !select(map,box).contentEquals(select(actual,box)))
            }
            File(out,"panoramic-$w.png").outputStream().use {
                assertTrue(actual.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            actual.recycle()
            map.recycle()
        }
    }

    @Test fun invalidVehicleDataIsBlankAndFuelDoesNotDependOnMusic() {
        for ((w,h) in sizes()) {
            val dashboard = PanoramicHorizonDashboard(app)
            fun render(frame: PanoramicHorizonDashboard.Frame): Bitmap =
                Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also {
                    dashboard.draw(Canvas(it),w.toFloat(),h.toFloat(), frame,time,zone = utc)
                }
            val blank=render(PanoramicHorizonDashboard.Frame())
            val invalid=render(PanoramicHorizonDashboard.Frame(fuelPercent=102f,rangeKm=-1f,
                odometerKm=Float.NaN, speedKph=Float.NEGATIVE_INFINITY))
            val withoutMusic=render(live.copy(media=null))
            val withMusic=render(live)
            val emptyTank=render(live.copy(fuelPercent=0f))
            val noRange=render(live.copy(rangeKm=null))
            val noPercent=render(live.copy(fuelPercent=null))
            val fullFuel=RectF(35f,307f,342f,350f)
            val media=RectF(704f,234f,933f,311f)
            assertArrayEquals(select(blank,RectF(0f,48f,960f,360f)),select(invalid,RectF(0f,48f,960f,360f)))
            assertArrayEquals(select(withMusic,fullFuel),select(withoutMusic,fullFuel))
            assertArrayEquals(select(blank,media),select(withoutMusic,media))
            assertTrue(!select(withMusic,fullFuel).contentEquals(select(emptyTank,fullFuel)))
            assertTrue(!select(withMusic,fullFuel).contentEquals(select(noRange,fullFuel)))
            assertTrue(!select(withMusic,fullFuel).contentEquals(select(noPercent,fullFuel)))
            listOf(blank,invalid,withoutMusic,withMusic,emptyTank,noRange,noPercent).forEach(Bitmap::recycle)
        }
    }

    @Test fun h7FuelDoorArrowOnlyChangesPixelsLeftOfTheLiveFuelLabel() {
        for ((w,h) in sizes()) {
            fun render(frame: PanoramicHorizonDashboard.Frame) =
                Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also {
                    PanoramicHorizonDashboard(app).draw(Canvas(it),w.toFloat(),h.toFloat(),frame,time,zone = utc)
                }
            val generic = render(live)
            val h7 = render(live.copy(fuelDoorLeft = true))
            val onlyOdo = live.copy(fuelPercent = null, rangeKm = null)
            val noFuelGeneric = render(onlyOdo)
            val noFuelH7 = render(onlyOdo.copy(fuelDoorLeft = true))
            val region = RectF(41f,317f,49f,325f)
            assertFalse(select(generic,region).contentEquals(select(h7,region)))
            assertArrayEquals(select(noFuelGeneric,region),select(noFuelH7,region))
            val s = w / 960
            val genericPixels = select(generic,RectF(0f,0f,960f,360f))
            val h7Pixels = select(h7,RectF(0f,0f,960f,360f))
            for (i in genericPixels.indices) if (genericPixels[i] != h7Pixels[i]) {
                assertTrue(i % w in 41*s until 49*s && i / w in 317*s until 325*s)
            }
            listOf(generic,h7,noFuelGeneric,noFuelH7).forEach(Bitmap::recycle)
        }
    }

    @Test fun twelveHourClockDoesNotDependOnSystemClockPreference() {
        val dashboard = PanoramicHorizonDashboard(app)
        for ((timestamp,wanted) in listOf("00:05" to "12:05 am","12:05" to "12:05 pm","17:38" to "5:38 pm")) {
            dashboard.draw(Canvas(Bitmap.createBitmap(960,360,Bitmap.Config.ARGB_8888)),960f,360f,
                PanoramicHorizonDashboard.Frame(),Instant.parse("2026-12-14T$timestamp:00Z").toEpochMilli(),zone=utc)
            val clockField = PanoramicHorizonDashboard::class.java.getDeclaredField("clockText").apply { isAccessible=true }
            assertEquals(wanted,clockField.get(dashboard))
        }
    }

    @Test fun androidAutoCatalogueUsesFullMapAndExistingLiveInputs() {
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.PANORAMIC_HORIZON))
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        assertEquals(DiConnectViews.MapWindow.FULL, theme.projectionWindow)
        assertEquals(R.drawable.gallery_concept_panoramic_horizon,
            ClusterThemeGalleryArtwork.drawableFor(theme.id, ClusterConnection.ANDROID_AUTO))
        val savedMusic = AirPlayPersistence.loadGwmMusicCard(app)
        val savedDirections = ClusterThemeStore.directionsCard(app)
        val out = File("build/reports/gwm-cluster/panoramic-horizon").apply { mkdirs() }
        try {
            for ((w,h) in sizes()) {
                val map = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                ClusterThemePreview.drawMap(Canvas(map),w.toFloat(),h.toFloat(),theme.projectionWindow)
                fun render(window: DiConnectViews.MapWindow, music: Boolean, nav: Boolean) =
                    map.copy(Bitmap.Config.ARGB_8888,true).apply {
                        AirPlayPersistence.saveGwmMusicCard(app, music)
                        ClusterThemeStore.setDirectionsCard(app, nav)
                        ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO).also { view ->
                            view.layout(0,0,w,h)
                            view.setMapWindow(window)
                            view.setSnapshot(GwmVehicleData.Snapshot(72f,"D",54f,418f,22f,
                                SystemClock.elapsedRealtime(),odometerKm=12_640f))
                            view.setGuidance(ClusterTurnGuidance(3,0,420,"Harbour Way",
                                remainingSeconds=660L,remainingMeters=7200L,arrivalText="5:42 pm"))
                            view.setPreviewMusic(ClusterMusicState.Snapshot(CarPlayNowPlaying(title="Night Current",
                                artist="Coastline",playing=false,durationMillis=240_000L,elapsedMillis=102_000L)))
                            view.draw(Canvas(this))
                        }
                    }
                val live = render(theme.projectionWindow,true,true)
                val off = render(theme.projectionWindow,false,false)
                val wrong = render(DiConnectViews.MapWindow(.3f,.7f),true,true)
                val whole = RectF(0f,0f,960f,360f)
                val protected = listOf(RectF(366f,58f,727f,234f), RectF(366f,234f,704f,308f))
                val route = RectF(35f,49f,253f,114f)
                val music = RectF(704f,234f,933f,311f)
                val fuel = RectF(35f,307f,342f,350f)
                assertArrayEquals(select(map,whole),select(wrong,whole))
                for (box in protected) assertArrayEquals(select(map,box),select(live,box))
                assertArrayEquals(select(map,route),select(off,route))
                assertArrayEquals(select(map,music),select(off,music))
                assertArrayEquals(select(live,fuel),select(off,fuel))
                assertFalse(select(off,route).contentEquals(select(live,route)))
                assertFalse(select(off,music).contentEquals(select(live,music)))
                assertFalse(select(map,fuel).contentEquals(select(live,fuel)))
                File(out,"catalogue-$w.png").outputStream().use {
                    assertTrue(live.compress(Bitmap.CompressFormat.PNG,100,it))
                }
                listOf(map,live,off,wrong).forEach(Bitmap::recycle)
            }
        } finally {
            AirPlayPersistence.saveGwmMusicCard(app,savedMusic)
            ClusterThemeStore.setDirectionsCard(app,savedDirections)
        }
    }

    @Test fun mediaArtworkTransitionsAndPartialGuidanceKeepTheirOwnSpace() {
        val out = File("build/reports/gwm-cluster/panoramic-horizon").apply { mkdirs() }
        for ((w,h) in sizes()) {
            val dashboard = PanoramicHorizonDashboard(app)
            val album = Bitmap.createBitmap(96, 40, Bitmap.Config.ARGB_8888)
            Canvas(album).apply {
                drawColor(Color.MAGENTA)
                drawRect(28f, 0f, 68f, 40f, Paint().apply { color = Color.CYAN })
            }
            val partial = live.copy(guidance = PanoramicHorizonDashboard.Guidance(
                null, "The Northern Distributor and Harbour Approach", "12:42 pm ETA  ·  2 h 34 min  ·  186.7 km"
            ))
            val info = PanoramicHorizonDashboard.Media(
                "The Long Way Home (Live at the Harbour)", "Coastline Orchestra and Guests", album, .5f
            )
            val background = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            ClusterThemePreview.drawMap(Canvas(background), w.toFloat(), h.toFloat(), DiConnectViews.MapWindow.FULL)
            fun render(frame: PanoramicHorizonDashboard.Frame) =
                background.copy(Bitmap.Config.ARGB_8888, true).also {
                    dashboard.draw(Canvas(it), w.toFloat(), h.toFloat(), frame, time, zone = utc)
                }
            val withCover = render(partial.copy(media = info))
            val coverless = render(partial.copy(media = info.copy(cover = null)))
            album.recycle()
            val recycledCover = render(partial.copy(media = info))
            val noProgress = render(partial.copy(media = info.copy(cover = null, progress = Float.NaN)))
            val noRoad = render(partial.copy(media = null, guidance = partial.guidance?.copy(road = null)))
            val empty = render(partial.copy(media = null, guidance = null))
            val shortTitle = render(partial.copy(media = info.copy(title = "Night Current", artist = null, progress = null)))
            val longTitle = render(partial.copy(media = info.copy(artist = null, progress = null)))
            val secondTitle = RectF(768f, 260f, 920f, 275f)
            assertTrue(select(longTitle, secondTitle).any { Color.red(it) > 229 && Color.green(it) > 229 })
            assertFalse(select(shortTitle, secondTitle).any { Color.red(it) > 229 && Color.green(it) > 229 })
            // Check the extra width contains title glyphs, not just wider glass.
            val newWithArtText = RectF(769f, 246f, 791f, 257f)
            val newCoverlessText = RectF(718f, 246f, 740f, 257f)
            fun hasTitle(bitmap: Bitmap, box: RectF) =
                select(bitmap, box).count { Color.red(it) > 235 && Color.green(it) > 235 } >= 6
            assertTrue(hasTitle(withCover, newWithArtText))
            assertTrue(hasTitle(coverless, newCoverlessText))
            assertFalse(hasTitle(empty, newWithArtText))
            assertFalse(hasTitle(empty, newCoverlessText))
            for (box in listOf(RectF(0f, 231f, 727f, 234f), RectF(0f, 234f, 704f, 311f),
                RectF(933f, 234f, 960f, 311f), RectF(0f, 311f, 960f, 360f))) {
                assertArrayEquals(select(empty, box), select(longTitle, box))
            }
            shortTitle.recycle()
            longTitle.recycle()
            val artwork = RectF(728f, 258f, 743f, 273f)
            val mediaBox = RectF(704f, 234f, 933f, 311f)
            val trip = RectF(50f, 92f, 242f, 110f)
            val nav = RectF(34f, 49f, 254f, 115f)
            val attribution = RectF(850f, 315f, 960f, 360f)
            assertTrue(select(withCover, artwork).all { it == Color.CYAN })
            assertArrayEquals(select(coverless, mediaBox), select(recycledCover, mediaBox))
            assertFalse(select(coverless, mediaBox).contentEquals(select(noProgress, mediaBox)))
            assertFalse(select(withCover, trip).contentEquals(select(empty, trip)))
            assertFalse(select(noRoad, nav).contentEquals(select(empty, nav)))
            assertArrayEquals(select(withCover, nav), select(coverless, nav))
            assertArrayEquals(select(background, attribution), select(withCover, attribution))
            assertArrayEquals(select(background, attribution), select(coverless, attribution))
            for ((name,image) in listOf("artwork" to withCover, "coverless" to coverless, "partial-trip" to noRoad)) {
                File(out, "$name-$w.png").outputStream().use {
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
            listOf(background, withCover, coverless, recycledCover, noProgress, noRoad, empty).forEach(Bitmap::recycle)
        }
    }

    @Test fun longRoadTakesASecondLineWithoutMovingOtherDashboardInformation() {
        val out = File("build/reports/gwm-cluster/panoramic-horizon").apply { mkdirs() }
        for ((w,h) in sizes()) {
            val dashboard = PanoramicHorizonDashboard(app)
            val map = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            ClusterThemePreview.drawMap(Canvas(map),w.toFloat(),h.toFloat(),DiConnectViews.MapWindow.FULL)
            val arrow: (Canvas, RectF) -> Unit = { target, slot ->
                target.drawCircle(slot.centerX(), slot.centerY(), 4f, Paint().apply { color = Color.WHITE })
            }
            fun render(road: String, trip: String? = live.guidance?.trip) =
                map.copy(Bitmap.Config.ARGB_8888,true).apply {
                    dashboard.draw(Canvas(this),w.toFloat(),h.toFloat(),
                        live.copy(guidance = live.guidance?.copy(road = road, trip = trip)),time,arrow,utc)
                }
            val usual = render("Harbour Way")
            val wrapped = render("The Northern Distributor and Harbour")
            val wrappedNoTrip = render("The Northern Distributor and Harbour", null)
            val unbroken = render("WWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWW")
            val belowOriginal = RectF(45f, 114f, 245f, 130f)
            val otherInfo = RectF(0f, 137f, 960f, 360f)
            assertArrayEquals(select(map, belowOriginal), select(usual, belowOriginal))
            assertArrayEquals(select(map, belowOriginal), select(unbroken, belowOriginal))
            assertFalse(select(map, belowOriginal).contentEquals(select(wrapped, belowOriginal)))
            assertFalse(select(wrappedNoTrip, belowOriginal).contentEquals(select(wrapped, belowOriginal)))
            assertTrue(select(wrappedNoTrip, RectF(87f, 98f, 241f, 109f))
                .any { Color.red(it) > 225 && Color.green(it) > 225 && Color.blue(it) > 225 })
            assertArrayEquals(select(usual, otherInfo), select(wrapped, otherInfo))
            assertArrayEquals(select(usual, RectF(259f, 48f, 960f, 137f)),
                select(wrapped, RectF(259f, 48f, 960f, 137f)))
            for ((name,image) in listOf("short-road" to usual, "long-road" to wrapped)) {
                File(out, "$name-$w.png").outputStream().use {
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
            listOf(map, usual, wrapped, wrappedNoTrip, unbroken).forEach(Bitmap::recycle)
        }
    }

    @Test fun clockAndTemperatureKeepContrastOverABrightMapWithoutChangingOtherRegions() {
        val bright = Color.rgb(195, 227, 250)
        val output = File("build/reports/gwm-cluster/panoramic-horizon-daylight").apply { mkdirs() }
        for ((w,h) in sizes()) {
            val base = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply { eraseColor(bright) }
            val rendered = base.copy(Bitmap.Config.ARGB_8888,true)
            val frame = PanoramicHorizonDashboard.Frame(outsideTempC = 23f)
            PanoramicHorizonDashboard(app).draw(Canvas(rendered),w.toFloat(),h.toFloat(),frame,time,zone=utc)
            for (box in listOf(RectF(843f,53f,925f,73f), RectF(883f,84f,925f,100f))) {
                val pixels = select(rendered,box)
                assertTrue("Expected a dark glyph outline at $box",
                    pixels.any { Color.red(it) < 80 && Color.green(it) < 96 })
                assertTrue("Glyph interior stays light at $box",
                    pixels.any { it != bright && Color.red(it) > 175 && Color.green(it) > 190 && Color.blue(it) > 200 })
                assertTrue("Soft contrast is visible right around the lettering at $box",
                    pixels.any { it != bright && Color.red(it) in 110..187 })
            }
            val unaffected = listOf(RectF(0f,0f,960f,45f), RectF(0f,45f,827f,108f),
                RectF(838f,78f,877f,112f), RectF(0f,108f,960f,360f),
                RectF(842f,55f,855f,70f), RectF(890f,81f,910f,86f))
            for (box in unaffected) assertArrayEquals(select(base,box),select(rendered,box))
            File(output,"clock-outline-$w.png").outputStream().use {
                assertTrue(rendered.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            base.recycle()
            rendered.recycle()
        }
    }

    @Test fun speedHasASoftLocalShadowAndPreservesMapOutsideIt() {
        val bright = Color.rgb(195, 227, 250)
        for ((w,h) in sizes()) {
            val base = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply { eraseColor(bright) }
            val rendered = base.copy(Bitmap.Config.ARGB_8888,true)
            PanoramicHorizonDashboard(app).draw(Canvas(rendered),w.toFloat(),h.toFloat(),
                PanoramicHorizonDashboard.Frame(speedKph = 188f),time,zone=utc)
            val speed = select(rendered, RectF(60f,188f,229f,250f))
            assertTrue(speed.any { Color.red(it) < 80 && Color.green(it) < 96 })
            assertTrue(speed.any { Color.red(it) > 229 && Color.green(it) > 229 })
            assertTrue("Shadow feathers toward the map immediately beside the glyphs",
                speed.any { it != bright && Color.red(it) in 145..189 })
            for (box in listOf(RectF(142f,175f,177f,190f), RectF(147f,252f,168f,257f),
                RectF(200f,208f,224f,220f))) {
                assertArrayEquals("No independent dark patch behind the speed at $box",
                    select(base,box),select(rendered,box))
            }
            for (box in listOf(RectF(0f,0f,51f,259f), RectF(0f,257f,960f,360f),
                RectF(258f,130f,960f,257f))) {
                assertArrayEquals(select(base,box),select(rendered,box))
            }
            val out = File("build/reports/gwm-cluster/panoramic-horizon-wheel").apply { mkdirs() }
            File(out,"speed-halo-$w.png").outputStream().use {
                assertTrue(rendered.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            base.recycle()
            rendered.recycle()
        }
    }

    @Test fun midnightGlassKeepsTheLiveMapUnchangedOutsideTheReadoutSurfaces() {
        val out = File("build/reports/gwm-cluster/panoramic-horizon-midnight").apply { mkdirs() }
        for ((w,h) in sizes()) {
            val painter = PanoramicHorizonDashboard(app)
            val dark = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                ClusterThemePreview.drawMap(Canvas(this),w.toFloat(),h.toFloat(),DiConnectViews.MapWindow.FULL)
            }
            val busy = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                val canvas = Canvas(this)
                canvas.drawColor(Color.rgb(34,158,210))
                val dividers = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(221,241,249)
                    strokeWidth = h / 155f
                }
                for (i in -8..15) canvas.drawLine(i*w/10f,0f,(i+5)*w/10f,h.toFloat(),dividers)
                dividers.color = Color.rgb(157,210,239)
                for (i in 1..7) canvas.drawLine(0f,i*h/8f,w.toFloat(),(i+1)*h/8f,dividers)
            }
            for ((label,base) in listOf("dark" to dark, "bright" to busy)) {
                val canvasImage = base.copy(Bitmap.Config.ARGB_8888,true)
                painter.draw(Canvas(canvasImage),w.toFloat(),h.toFloat(),live,time,zone=utc)
                for (box in listOf(RectF(365f,64f,725f,234f), RectF(365f,234f,704f,306f),
                    RectF(838f,78f,877f,112f),
                    RectF(420f,309f,541f,360f), RectF(850f,315f,960f,360f))) {
                    assertArrayEquals("Keep live map/OEM pixels at $box in $label",select(base,box),select(canvasImage,box))
                }
                val glassSamples = listOf(RectF(190f,60f,232f,80f), RectF(275f,325f,319f,339f),
                    RectF(865f,242f,907f,252f))
                for (box in glassSamples) {
                    val pixels = select(canvasImage,box)
                    assertTrue("The card stays navy rather than taking on the provider's colour at $box",
                        pixels.count { Color.red(it) < 49 && Color.green(it) < 93 &&
                            Color.blue(it) - Color.red(it) > 12 } > pixels.size * .9)
                }
                File(out,"$label-$w.png").outputStream().use {
                    assertTrue(canvasImage.compress(Bitmap.CompressFormat.PNG,100,it))
                }
                canvasImage.recycle()
                base.recycle()
            }
        }
    }

    private fun sizes() = listOf(1920 to 720,960 to 360)
    private fun select(bitmap: Bitmap, rect: RectF): IntArray {
        val area = RectF(rect)
        PanoramicHorizonDashboard.STAGE.transform(bitmap.width.toFloat(),bitmap.height.toFloat()).mapRect(area)
        val width = area.width().toInt()
        val height = area.height().toInt()
        return IntArray(width*height).also {
            bitmap.getPixels(it,0,width,area.left.toInt(),area.top.toInt(),width,height)
        }
    }
}
