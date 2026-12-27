package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import org.junit.Assert.assertEquals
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
class LegacyClusterReadoutTest {
    private val app = RuntimeEnvironment.getApplication()
    private val catalogue = ThemePacks.parse("""
        {
          "themes": [
            {
              "id": "studio-bavarian",
              "name": "Isar Drive",
              "category": "sport",
              "layout": "bavarian",
              "panel": "card",
              "speed": "condensed",
              "text": "#F4F8FF",
              "secondary": "#AFC0D3",
              "accent": "#3FA2FF",
              "charge": "#FF8A3D",
              "surface": "#E8070D16",
              "edge": "#55A9C8E6"
            },
            {
              "id": "atelier-woodland-retreat",
              "name": "Woodland Retreat",
              "category": "everyday",
              "layout": "woodland_retreat",
              "panel": "card",
              "speed": "plain",
              "text": "#193422",
              "secondary": "#46573D",
              "accent": "#35502D",
              "charge": "#9FAF5E",
              "surface": "#F2EFDA",
              "edge": "#9BB5A88A"
            },
            {
              "id": "atelier-woodland-afterglow",
              "name": "Woodland Afterglow",
              "category": "night",
              "layout": "woodland_retreat",
              "panel": "card",
              "speed": "plain",
              "text": "#EEEAD4",
              "secondary": "#C6CBB5",
              "accent": "#CBBF8B",
              "charge": "#97B58D",
              "surface": "#15231B",
              "edge": "#9BB5A88A",
              "dim": 100
            }
          ]
        }
    """.trimIndent()).associateBy { it.name }

    @Test fun isarReadsActualOdometerWithOrWithoutMusic() {
        check("Isar Drive", listOf(.665f,.646f,.821f,.701f), mapLeft = null)
    }

    @Test fun woodlandReadingsStayOnTheirOwnSideOfTheMap() {
        for (name in listOf("Woodland Retreat","Woodland Afterglow")) {
            check(name, listOf(.188f,.931f,.427f,.982f), mapLeft = .54f)
        }
    }

    @Test fun isarMusicStaysClearOfTheLowerSpeedScale() {
        val theme = requireNotNull(catalogue["Isar Drive"])
        val output = File("build/reports/gwm-cluster/isar-music").apply { mkdirs() }
        var leakedPixels = 0
        for ((w, h) in listOf(1920 to 720, 960 to 360)) {
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            try {
                val view = ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO, preview = true)
                view.layout(0, 0, w, h)
                view.setMapWindow(theme.projectionWindow)
                view.setSnapshot(GwmVehicleData.Snapshot(118f, "D", 100f, 1099f, 25f,
                    SystemClock.elapsedRealtime(), odometerKm = 999999f))
                fun paint(info: CarPlayNowPlaying?): IntArray {
                    val c = Canvas(bitmap)
                    c.drawColor(Color.rgb(29, 55, 64))
                    ClusterThemePreview.drawMap(c, w.toFloat(), h.toFloat(), theme.projectionWindow)
                    view.setPreviewMusic(if (info == null) ClusterMusicState.Snapshot()
                        else ClusterMusicState.Snapshot(info, null))
                    view.draw(c)
                    return IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
                }
                val empty = paint(null)
                for ((label, info) in listOf(
                    "long" to CarPlayNowPlaying(title = "A very long sample track title in the compact layout",
                        artist = "A very long sample artist name", playing = false),
                    "progress" to CarPlayNowPlaying(title = "Sample track", artist = "Sample artist",
                        playing = true, durationMillis = 210_000L, elapsedMillis = 95_000L)
                )) {
                    val known = paint(info)
                    val edge = (.143f * w).toInt()
                    val bottom = (.91f * h).toInt()
                    var visible = 0
                    for (y in bottom until h) for (x in 0 until w) {
                        if (empty[y * w + x] == known[y * w + x]) continue
                        if (x >= edge) leakedPixels++ else visible++
                    }
                    assertTrue("Music stays visible on its own side of the rail at $w: $label", visible > 25)
                    File(output, "isar-$w-$label.png").outputStream().use {
                        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }
        assertEquals("Music must not paint on the speed scale or fill its lower rail", 0, leakedPixels)
    }

    @Test fun approvedLegacyArtworkUsesTheSharedProjectionAndGalleryRenderer() {
        val output = File("build/reports/gwm-cluster/approved-legacy-styles").apply { mkdirs() }
        for ((name, theme) in catalogue) for (connection in ClusterConnection.entries) {
            val tag = name.lowercase().replace(' ', '-')
            val gallery = ClusterThemePreview.render(app, theme, connection, 720, 270)
            try {
                if (tag == "woodland-afterglow") assertBlueHour(gallery)
            } finally {
                gallery.recycle()
            }
            for ((w, h) in listOf(1920 to 720, 960 to 360)) for (full in listOf(true, false)) {
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.rgb(29, 55, 64))
                    ClusterThemePreview.drawMap(canvas, w.toFloat(), h.toFloat(), theme.projectionWindow)
                    val view = ClusterThemeFrame.create(app, theme, connection, preview = true)
                        as ThemedClusterView
                    view.layout(0, 0, w, h)
                    view.setMapWindow(theme.projectionWindow)
                    val now = SystemClock.elapsedRealtime()
                    view.setSnapshot(if (full) GwmVehicleData.Snapshot(118f, "D", 100f, 1099f, 37f,
                        now, odometerKm = 999999f, batteryCurrentA = -120f) else null)
                    view.setGuidance(if (full) ClusterTurnGuidance(3, 0, 1200,
                        "Lower Mountain Scenic Lookout Road", remainingSeconds = 840L,
                        remainingMeters = 12400L, arrivalText = "17:12") else null)
                    view.setPreviewMusic(if (full) ClusterMusicState.Snapshot(CarPlayNowPlaying(
                        title = "A very long sample track title", artist = "Long display artist name",
                        playing = false), null) else ClusterMusicState.Snapshot())
                    view.draw(canvas)
                    if (tag == "woodland-afterglow") assertBlueHour(bitmap)
                    if (tag == "isar-drive" && full) {
                        // The next turn may use the middle, but never cover the power or ODO.
                        val left = (.70f * w).toInt()
                        val top = (.41f * h).toInt()
                        val wide = (.16f * w).toInt()
                        val tall = (.32f * h).toInt()
                        val withGuidance = IntArray(wide * tall)
                        bitmap.getPixels(withGuidance, 0, wide, left, top, wide, tall)
                        val noGuidance = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        try {
                            val other = Canvas(noGuidance)
                            other.drawColor(Color.rgb(29, 55, 64))
                            ClusterThemePreview.drawMap(other, w.toFloat(), h.toFloat(), theme.projectionWindow)
                            view.setGuidance(null)
                            view.draw(other)
                            val withoutGuidance = IntArray(wide * tall)
                            noGuidance.getPixels(withoutGuidance, 0, wide, left, top, wide, tall)
                            assertTrue("Isar guidance must not cover power or odometer: $connection at $w",
                                withGuidance.contentEquals(withoutGuidance))
                            assertTrue("The next turn still renders in the centre: $connection at $w",
                                bitmap.getPixel(w / 2, (.23f * h).toInt()) !=
                                    noGuidance.getPixel(w / 2, (.23f * h).toInt()))
                        } finally {
                            noGuidance.recycle()
                        }
                    }
                    val fixture = if (full) "occupied" else "empty"
                    File(output, "$tag-${connection.name.lowercase()}-$w-$fixture.png").outputStream().use {
                        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun assertBlueHour(bitmap: Bitmap) {
        // Clear sky between the instruments and the map, outside live readings and guidance.
        val colour = bitmap.getPixel((bitmap.width * .515f).toInt(), (bitmap.height * .25f).toInt())
        assertTrue("Afterglow uses its distinct blue-hour scene rather than the dawn fallback",
            Color.blue(colour) > Color.red(colour) + 10)
    }

    private fun check(name: String, slot: List<Float>, mapLeft: Float?) {
        val theme = requireNotNull(catalogue[name])
        if (mapLeft != null) assertEquals(mapLeft,theme.projectionWindow.left,.0001f)
        val lampRegions = listOf(
            listOf(.081f,.768f,.187f,.906f), listOf(.760f,.066f,.817f,.184f),
            listOf(.871f,.160f,.929f,.305f), listOf(.927f,.242f,.978f,.383f),
            listOf(.938f,.749f,.999f,.888f), listOf(.748f,.914f,.797f,.999f),
            listOf(.448f,.885f,.577f,.970f)
        )
        val output = File("build/reports/gwm-cluster/legacy-readouts").apply { mkdirs() }
        for ((w,h) in listOf(1920 to 720,960 to 360)) {
            val rendered = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val source = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(29,55,64))
                ClusterThemePreview.drawMap(Canvas(this),w.toFloat(),h.toFloat(),theme.projectionWindow)
            }
            // Only the odometer input may vary between whole-frame comparisons.
            var clockMillis = 1_800_000_000_000L
            val view = ThemedClusterView(app,theme,ClusterConnection.ANDROID_AUTO,preview = true,
                luxuryWallClockMillis = { clockMillis }).apply {
                layout(0,0,w,h)
                setMapWindow(theme.projectionWindow)
            }
            fun paint(odo: Float?, music: Boolean): IntArray {
                val c = Canvas(rendered)
                c.drawBitmap(source,0f,0f,null)
                view.setSnapshot(GwmVehicleData.Snapshot(42f,"P",56f,520f,19f,
                    SystemClock.elapsedRealtime(),odometerKm = odo))
                view.setPreviewMusic(if (music) ClusterMusicState.Snapshot(CarPlayNowPlaying(
                    title = "Fixture music",artist = "Fixture artist",playing = true),null)
                    else ClusterMusicState.Snapshot())
                view.draw(c)
                return IntArray(w*h).also { rendered.getPixels(it,0,w,0,0,w,h) }
            }
            fun pixels(l: Float,t: Float,r: Float,b: Float): IntArray =
                intArrayOf((l*w).toInt(),(t*h).toInt(),(r*w).toInt(),(b*h).toInt())
            fun differences(a: IntArray,b: IntArray,box: IntArray): Int {
                var n=0
                for(y in box[1] until box[3]) for(x in box[0] until box[2]) if(a[y*w+x]!=b[y*w+x]) n++
                return n
            }
            try {
                for (on in listOf(false,true)) {
                    val blank = paint(null,on)
                    val invalid = paint(-1f,on)
                    val known = paint(239405f,on)
                    assertEquals("Missing odometer must never become a fabricated value ($name)",0,
                        differences(blank,invalid,intArrayOf(0,0,w,h)))
                    val bounds = pixels(slot[0],slot[1],slot[2],slot[3])
                    val inSlot = differences(blank,known,bounds)
                    assertTrue("Real odometer remains readable ($name at $w, music=$on)",inSlot>40)
                    assertEquals("No unrelated pixels may change ($name)",inSlot,
                        differences(blank,known,intArrayOf(0,0,w,h)))
                    for (r in lampRegions) assertEquals("Must not touch OEM indicator ($name)",0,
                        differences(blank,known,pixels(r[0],r[1],r[2],r[3])))
                    if (mapLeft != null) assertEquals("No odometer ink on the provider’s surface ($name)",0,
                        differences(blank,known,pixels(mapLeft,0f,1f,1f)))
                    else assertEquals("Keep the pre-existing lower power scale label unobstructed",0,
                        differences(blank,known,pixels(.781f,.708f,.860f,.754f)))
                    if (on) File(output,"${name.lowercase().replace(' ','-')}-$w.png").outputStream().use {
                        assertTrue(rendered.compress(Bitmap.CompressFormat.PNG,100,it))
                    }
                }
                if (theme.layout == ClusterTheme.Layout.WOODLAND_RETREAT) {
                    val before = paint(null, false)
                    clockMillis += 60_000L
                    val after = paint(null, false)
                    val header = differences(before, after, pixels(.51f, 0f, .63f, .12f))
                    assertTrue("Woodland clock must advance with the supplied minute ($name)", header > 0)
                    assertEquals("Only the clock may change ($name)", header,
                        differences(before, after, intArrayOf(0, 0, w, h)))
                }
            } finally { rendered.recycle(); source.recycle() }
        }
    }
}
