package com.shilapi.xcertplay

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import com.shilapi.xcertplay.host.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** Original dial plates in a 960 by 360 coordinate system over the full projection. */
internal class TouringDialDashboard(context: Context, private val theme: ClusterTheme) {
    private val grand = theme.id == "grand-tourer"
    private val turbo = theme.id == "twin-turbo"
    private val face = if (turbo) Typeface.DEFAULT_BOLD else Typeface.SERIF
    private val digits = if (turbo) Typeface.create("sans-serif-black", Typeface.ITALIC) else face
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val art = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2f }
    private val bounds = RectF(0f, 0f, 960f, 360f)
    private val clock = SimpleDateFormat("h:mm a", Locale.ENGLISH)
    private val marker = FuelDoorMarker()
    private val pump = Path().apply {
        addRoundRect(0f, 0f, 7f, 10f, 1f, 1f, Path.Direction.CW)
        moveTo(7f, 4f); quadTo(10f, 3f, 10f, 8f); lineTo(12f, 8f); lineTo(12f, 2f)
    }
    private val pumpInk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 1.2f
    }
    val mediaBox = when {
        grand -> SaddleHorizonLayout.Box(728f, 2f, 956f, 49f)
        turbo -> SaddleHorizonLayout.Box(764f, 58f, 945f, 155f)
        else -> SaddleHorizonLayout.Box(783f, 58f, 951f, 150f)
    }

    // Prepare only the decorative layer. The open sweep joins the central map to
    // Panoramic Horizon's credit gutter without cutting a separate window.
    private val plate = Bitmap.createBitmap(2048, 768, Bitmap.Config.ARGB_8888).also { out ->
        val canvas = Canvas(out)
        fun layer(id: Int) {
            val source = BitmapFactory.decodeResource(context.resources, id,
                BitmapFactory.Options().apply { inScaled = false })
            canvas.drawBitmap(source, 0f, 0f, null)
            source.recycle()
        }
        if (grand) {
            val save = canvas.save()
            // Both plates share the upper contour. Stop before the old auxiliary dial.
            canvas.clipPath(Path().apply {
                moveTo(0f, 0f); lineTo(2048f, 0f); lineTo(2048f, 140f)
                lineTo(765f, 140f); lineTo(637f, 95f)
                lineTo(0f, 186f); close()
            })
            layer(R.drawable.grand_tourer_trim)
            canvas.restoreToCount(save)
        }
        layer(when {
            grand -> R.drawable.grand_tourer_fit
            turbo -> R.drawable.twin_turbo_fit
            else -> R.drawable.midnight_sapphire_plate
        })
        canvas.scale(out.width / 960f, out.height / 360f)
        val opening = Path().apply {
            moveTo(435f, 110f); lineTo(600f, 110f)
            cubicTo(625f, 212f, 798f, 302f, 970f, 263f)
            lineTo(970f, 370f); lineTo(725f, 370f)
            cubicTo(602f, 348f, 624f, 265f, 435f, 260f)
            close()
        }
        canvas.drawPath(opening, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        })
    }

    fun draw(c: Canvas, w: Float, h: Float, frame: PanoramicHorizonDashboard.Frame, now: Long,
             arrow: ((Canvas, RectF) -> Unit)?) {
        val save = c.save()
        c.scale(w / 960f, h / 360f)
        c.drawBitmap(plate, null, bounds, art)
        val x = if (grand) 208f else 133f
        val y = if (grand) 172f else 166f
        frame.speedKph?.takeIf { it.isFinite() && it >= 0f }?.let { speed ->
            val radius = if (grand) 125f else 99f
            val dial = c.save()
            c.rotate(145f, x, y)
            for (i in 0..48) {
                line.color = if (i % 4 == 0) theme.text else theme.accent
                c.drawLine(x + radius, y, x + radius - if (i % 4 == 0) 11f else 4f, y, line)
                c.rotate(250f / 48, x, y)
            }
            c.restoreToCount(dial)
            val pointer = c.save()
            c.rotate(145f + 250f * speed.coerceAtMost(240f) / 240f, x, y)
            line.color = if (turbo) Color.RED else theme.text
            c.drawLine(x + radius - 25f, y, x + radius + 4f, y, line)
            c.restoreToCount(pointer)
            label(c, speed.roundToInt().toString(), x, y + 14f, if (grand) 76f else 52f, if (grand) 165f else 110f, numeric = true)
            label(c, "km/h", x, y + 39f, 16f, 80f)
        }
        // The snapshot has current and RPM but no power measurement. Leave the second dial empty.
        val fuel = frame.fuelPercent?.takeIf { it in 0f..100f }?.let { "${it.roundToInt()}%" }
        val range = frame.rangeKm?.takeIf { it.isFinite() && it >= 0f }?.let { "${it.roundToInt()} km" }
        val odo = StandardClusterVehicleReadouts.formatOdometer(frame.odometerKm)
        if (fuel != null || range != null) {
            val px = if (grand) 173f else 161f
            val py = if (grand) 245f else 334f
            if (frame.fuelDoorLeft) marker.drawLeftOfPump(c, px, py, 5f, theme.text)
            val icon = c.save()
            c.translate(px, py - 5f)
            c.drawPath(pump, pumpInk)
            c.restoreToCount(icon)
            if (grand) {
                label(c, fuel, 215f, 250f, 16f, 52f)
                label(c, range, 208f, 271f, 15f, 84f)
            } else label(c, listOfNotNull(fuel, range).joinToString("  "), 231f, 339f, 14f, 106f)
        }
        label(c, odo, if (grand) 208f else 76f, if (grand) 99f else 339f, 15f, 134f)
        clock.timeZone = TimeZone.getDefault()
        line.color = when {
            grand -> 0xf31b110b.toInt()
            turbo -> 0xee101116.toInt()
            else -> 0xf3080923.toInt()
        }
        c.drawRoundRect(557f, 4f, 722f, 33f, 8f, 8f, line)
        label(c, clock.format(Date(now)), 606f, 24f, 15f, 89f)
        label(c, frame.outsideTempC?.takeIf(Float::isFinite)?.let { "${it.roundToInt()}°C" },
            686f, 24f, 15f, 61f)
        frame.guidance?.let { g ->
            val cx = if (grand) 911f else 858f
            val cy = if (grand) 203f else 204f
            val width = if (grand) 88f else 151f
            arrow?.invoke(c, RectF(cx - 37f, cy - 23f, cx - 17f, cy - 3f))
            label(c, g.distance, cx + 14f, cy - 7f, 16f, 57f)
            label(c, g.road, cx, cy + 12f, 14f, width)
            label(c, g.trip, cx, cy + 30f, 14f, width)
        }
        frame.media?.let { m ->
            val cover = m.cover?.takeUnless { it.isRecycled }
            val l = mediaBox.left + 4f
            val r = mediaBox.right - 4f
            val top = if (grand) 4f else 78f
            if (cover != null) c.drawBitmap(cover, null, RectF(l, top, l + 38f, top + 38f), art)
            val start = if (cover == null) l else l + 44f
            val center = (start + r) / 2f
            label(c, m.title, center, top + 15f, 16f, r - start)
            label(c, m.artist, center, top + 32f, 13f, r - start)
            m.progress?.takeIf { it in 0f..1f }?.let {
                line.color = 0x80ffffff.toInt()
                c.drawLine(start, top + 40f, r, top + 40f, line)
                line.color = theme.accent
                c.drawLine(start, top + 40f, start + (r - start) * it, top + 40f, line)
            }
        }
        c.restoreToCount(save)
    }

    private fun label(c: Canvas, value: String?, x: Float, y: Float, size: Float, width: Float,
                      color: Int = Color.WHITE, numeric: Boolean = false) {
        if (value.isNullOrBlank()) return
        ink.typeface = if (numeric) digits else face
        ink.color = color
        ink.textSize = size
        ink.setShadowLayer(2f, 0f, 1f, Color.BLACK)
        if (numeric && ink.measureText(value) > width) ink.textSize *= width / ink.measureText(value)
        c.drawText(TextUtils.ellipsize(value, ink, width, TextUtils.TruncateAt.END).toString(), x, y, ink)
    }
}
