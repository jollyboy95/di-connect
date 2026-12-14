package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.andrerinas.openheadunit.DiConnectViews
import java.io.File
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertArrayEquals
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
class PanoramicHorizonDashboardTest {
    private val app = RuntimeEnvironment.getApplication()
    private val utc = TimeZone.getTimeZone("UTC")
    private val time = Instant.parse("2026-12-14T17:38:00Z").toEpochMilli()
    private val live = PanoramicHorizonDashboard.Frame(
        speedKph = 72f, fuelPercent = 54f, rangeKm = 418f, odometerKm = 12_640f, outsideTempC = 22f,
        guidance = PanoramicHorizonDashboard.Guidance("420 m", "Harbour Way", "5:42 pm ETA  ·  11 min  ·  7.2 km"),
        media = PanoramicHorizonDashboard.Media("Night Current", "Coastline", null, .42f),
    )

    @Test fun newLayerDoesNotDrawOverFactoryOrProviderReservations() {
        val out = File("build/reports/gwm-cluster/panoramic-horizon").apply { mkdirs() }
        // Conservative software guards from relative H7 photo evidence. Not a measurement of
        // actual firmware overlays or proof that the phone credits land in a particular spot.
        val protected = listOf(
            RectF(446f,0f,515f,46f), RectF(0f,183f,50f,256f),
            RectF(18f,259f,151f,305f), RectF(426f,307f,536f,360f),
            RectF(737f,314f,810f,360f), RectF(819f,154f,915f,221f),
            RectF(850f,315f,960f,360f), RectF(362f,75f,721f,305f),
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
            val media=RectF(735f,227f,940f,306f)
            assertArrayEquals(select(blank,RectF(0f,48f,960f,360f)),select(invalid,RectF(0f,48f,960f,360f)))
            assertArrayEquals(select(withMusic,fullFuel),select(withoutMusic,fullFuel))
            assertArrayEquals(select(blank,media),select(withoutMusic,media))
            assertTrue(!select(withMusic,fullFuel).contentEquals(select(emptyTank,fullFuel)))
            assertTrue(!select(withMusic,fullFuel).contentEquals(select(noRange,fullFuel)))
            assertTrue(!select(withMusic,fullFuel).contentEquals(select(noPercent,fullFuel)))
            listOf(blank,invalid,withoutMusic,withMusic,emptyTank,noRange,noPercent).forEach(Bitmap::recycle)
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
