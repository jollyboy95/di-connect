package com.shilapi.xcertplay

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import com.shilapi.xcertplay.host.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** Decoration and independently drawn live values. The provider texture remains below the view. */
internal class CoutureClusterDashboard(context: Context, private val foil: Boolean, private val fuelDoorLeft:Boolean=false) {
    private val fuelDoorMarker=FuelDoorMarker()
    private val art = BitmapFactory.decodeResource(context.resources,
        if (foil) R.drawable.designer_foil_scarlet_approved else R.drawable.designer_quilting_champagne_approved)
    private val filter = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xed171a20.toInt() }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (foil) 0xffb0b8c0.toInt() else 0xffbda079.toInt()
        style = Paint.Style.STROKE
        strokeWidth = .65f
    }
    private val scratch = RectF()
    private val floor = RectF(0f, 0f, 960f, 360f)
    // The loose Chanel navigation plaque is isolated in the original artwork;
    // move its original pixels while leaving the gear bezel and quilting untouched.
    private val chanelNavSource = Rect(331 * art.width / 960, 51 * art.height / 360,
        629 * art.width / 960, 97 * art.height / 360)
    private val chanelNavLower = RectF(28f, 318f, 326f, 356f)
    private val white = 0xfff6f5f4.toInt()
    private val dim = 0xffc5c8cc.toInt()
    private val clock = SimpleDateFormat("h:mm a", Locale.ENGLISH)
    private var minute = Long.MIN_VALUE
    private var zone: TimeZone? = null
    private var time = ""
    private val fuelIcon = Path().apply {
        addRoundRect(0f, 0f, 8f, 11f, 1f, 1f, Path.Direction.CW)
        moveTo(-1f, 12f); lineTo(9f, 12f)
        moveTo(8f, 6f); quadTo(11f, 5f, 11f, 10f); quadTo(13f, 12f, 13f, 9f)
        lineTo(13f, 4f); lineTo(11f, 2f)
    }
    val media = if (foil) SaddleHorizonLayout.Box(504f, 271f, 772f, 314f)
        else SaddleHorizonLayout.Box(29f, 280f, 274f, 313f)

    fun draw(c: Canvas, w: Float, h: Float, data: PanoramicHorizonDashboard.Frame, now: Long,
             arrow: ((Canvas, RectF) -> Unit)?) {
        val currentZone = TimeZone.getDefault()
        if (minute != now / 60_000 || zone != currentZone) {
            minute = now / 60_000
            zone = currentZone
            clock.timeZone = currentZone
            time = clock.format(Date(now)).lowercase(Locale.ENGLISH)
        }
        val save = c.save()
        c.scale(w / 960f, h / 360f)
        val decoration = c.save()
        if (!foil) excludeOriginalChanelPlaque(c)
        c.drawBitmap(art, null, floor, filter)
        c.restoreToCount(decoration)
        val centre = if (foil) 111f else 832f
        val speed = data.speedKph?.takeIf { it.isFinite() && it >= 0 }?.roundToInt()?.toString() ?: "—"
        text(c, speed, centre, 193f, 81f, 208f, white, centred = true, bold = foil)
        text(c, "km/h", centre, 218f, 19f, 100f, dim, centred = true)
        val fuel = data.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }?.roundToInt()?.let { "$it%" }
        val range = data.rangeKm?.takeIf { it.isFinite() && it >= 0 }?.roundToInt()?.let { "$it km" }
        val status = listOfNotNull(fuel, range).joinToString(" · ")
        if (status.isNotEmpty()) {
            val x = if (foil) 47f else 762f
            if(fuelDoorLeft) fuelDoorMarker.drawLeftOfPump(c,x,258f,5f,white)
            val icon = c.save()
            c.translate(x, 252f)
            c.drawPath(fuelIcon, edge)
            c.restoreToCount(icon)
            text(c, status, x + 25f, 265f, 19f, 145f, white)
        }
        StandardClusterVehicleReadouts.formatOdometer(data.odometerKm)?.let { odo ->
            val x = if (foil) 57f else 832f
            val y = if (foil) 286f else 297f
            text(c, odo, x, y, 14f, 145f, white, centred = !foil)
        }
        val temp = data.outsideTempC?.takeIf { it.isFinite() }?.roundToInt()?.let { "$it°C" }
        // Factory gear letters occupy the centre. Keep the side slots inside
        // the bezel and clear of the stock seatbelt indicator to its right.
        text(c, time, 389f, 29f, 16f, 60f, white, centred = true, minimumSize = 14f)
        temp?.let { text(c, it, 565f, 29f, 16f, 50f, white, centred = true) }

        data.guidance?.let { g ->
            val label = listOfNotNull(g.distance, g.road).joinToString(" · ")
            if (label.isNotBlank() || arrow != null) {
                if (foil) {
                    var x = 361f
                    if (arrow != null) {
                        scratch.set(380f, 61f, 405f, 86f)
                        arrow(c, scratch)
                        x = 421f
                    }
                    text(c, label, x, 79f, 19f, 605f - x, white, minimumSize = 17f)
                } else {
                    c.drawBitmap(art, chanelNavSource, chanelNavLower, filter)
                    var x = 43f
                    if (arrow != null) {
                        scratch.set(43f, 325f, 65f, 347f)
                        arrow(c, scratch)
                        x = 75f
                    }
                    text(c, label, x, 344f, 17f, 312f - x, white, minimumSize = 15f)
                }
            }
        }
        val trip = data.guidance?.trip
        if (foil) {
            trip?.let { text(c, it, 821f, 301f, 15f, 114f, white) }
        } else if (trip != null || data.media != null) {
            // Use the approved lower rail, not an unbacked label over the map.
            scratch.set(media.left - 4, media.top - 2, if (trip != null) 379f else media.right + 4, media.bottom + 3)
            c.drawRoundRect(scratch, 6f, 6f, fill)
            if (trip != null) {
                if (data.media != null) c.drawLine(271f, 286f, 271f, 307f, edge)
                text(c, trip, if (data.media != null) 285f else 35f, 301f, 15f,
                    if (data.media != null) 88f else 332f, white)
            }
        }
        data.media?.let { m ->
            var x = media.left
            val cover = m.cover?.takeUnless { it.isRecycled }
            if (cover != null) {
                scratch.set(x, media.top + 3f, x + 34f, media.top + 37f)
                c.drawBitmap(cover, null, scratch, filter)
                x += 45f
            }
            val room = media.right - x - 6
            m.title?.let { text(c, it, x, media.top + 15f, 16f, room, white) }
            m.artist?.let { text(c, it, x, media.top + 32f, 14f, room, dim) }
        }
        c.restoreToCount(save)
    }

    @Suppress("DEPRECATION") // Android 7 fallback; the H7 uses Android 9.
    private fun excludeOriginalChanelPlaque(c: Canvas) {
        if (Build.VERSION.SDK_INT >= 26) c.clipOutRect(331f, 51f, 629f, 97f)
        else c.clipRect(331f, 51f, 629f, 97f, Region.Op.DIFFERENCE)
    }

    private fun text(c: Canvas, label: String, x: Float, y: Float, size: Float, width: Float,
                     colour: Int, centred: Boolean = false, bold: Boolean = false, minimumSize: Float = size) {
        ink.color = colour
        ink.textSize = size
        ink.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.create("sans-serif-light", Typeface.NORMAL)
        if (minimumSize < size && ink.measureText(label) > width) {
            val required = size * width / ink.measureText(label)
            ink.textSize = required.coerceIn(minimumSize, size)
        }
        ink.textAlign = if (centred) Paint.Align.CENTER else Paint.Align.LEFT
        ink.setShadowLayer(2f, 0f, 1f, 0xe8000000.toInt())
        c.drawText(TextUtils.ellipsize(label, ink, width, TextUtils.TruncateAt.END).toString(), x, y, ink)
    }
}
