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

/** Two original transparent plates, with live data rendered in 960 × 360 coordinates. */
internal class OpticalGlassDashboard(context: Context, private val theme: ClusterTheme) {
    private val liquid = theme.id == ClusterThemes.LIQUID_CHROMATIC
    private val face = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val digits = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val art = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xe3090c21.toInt() }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2f }
    private val bounds = RectF(0f, 0f, 960f, 360f)
    private val clock = SimpleDateFormat("h:mm a", Locale.ENGLISH)
    private val marker = FuelDoorMarker()
    private val pump = Path().apply {
        addRoundRect(0f,0f,7f,10f,1f,1f,Path.Direction.CW)
        moveTo(7f,4f); quadTo(10f,3f,10f,8f); lineTo(12f,8f); lineTo(12f,2f)
    }
    private val pumpInk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 1.2f
    }
    val mediaBox = SaddleHorizonLayout.Box(705f, 234f, 943f, 314f)

    // Feather the residual central haze once, leaving the gear and route axis transparent.
    // The projection itself is never painted into or sampled by the plate.
    private val plate = BitmapFactory.decodeResource(context.resources,
        if (liquid) R.drawable.liquid_chromatic_artwork else R.drawable.prismatic_artwork,
        BitmapFactory.Options().apply { inMutable = true; inScaled = false }).apply {
        val across = LinearGradient(0f, 0f, 960f, 0f,
            intArrayOf(0, Color.BLACK, Color.BLACK, 0),
            floatArrayOf(.32f, .433f, .567f, .68f), Shader.TileMode.CLAMP)
        val down = LinearGradient(0f, 270f, 0f, 320f, Color.BLACK, 0, Shader.TileMode.CLAMP)
        val canvas = Canvas(this)
        canvas.scale(width / 960f, height / 360f)
        canvas.drawRect(bounds, Paint().apply {
            shader = ComposeShader(across, down, PorterDuff.Mode.DST_IN)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        })
    }

    fun draw(c: Canvas, w: Float, h: Float, frame: PanoramicHorizonDashboard.Frame, now: Long,
             arrow: ((Canvas, RectF) -> Unit)?) {
        val save = c.save()
        c.scale(w / 960f, h / 360f)
        if (liquid) c.drawCircle(171f, 176f, 89f, glass)
        c.drawBitmap(plate, null, bounds, art)
        val x = if (liquid) 171f else 153f
        val y = if (liquid) 176f else 163f
        frame.speedKph?.takeIf { it.isFinite() && it >= 0f }?.let {
            label(c, it.roundToInt().toString(), x, y + 12f, 78f, 132f, numeric = true)
            label(c, "km/h", x, y + 38f, 17f, 82f, theme.accent)
        }
        val fuel = frame.fuelPercent?.takeIf { it in 0f..100f }?.let { "${it.roundToInt()}%" }
        val range = frame.rangeKm?.takeIf { it.isFinite() && it >= 0f }?.let { "${it.roundToInt()} km" }
        if (fuel != null || range != null) {
            c.drawRoundRect(25f, 274f, 224f, 304f, 15f, 15f, glass)
            if (frame.fuelDoorLeft) marker.drawLeftOfPump(c, 47f, 289f, 5f, theme.text)
            val icon = c.save()
            c.translate(47f, 284f)
            c.drawPath(pump, pumpInk)
            c.restoreToCount(icon)
            label(c, listOfNotNull(fuel, range).joinToString("  ·  "), 139f, 295f, 16f, 145f)
        }
        clock.timeZone = TimeZone.getDefault()
        c.drawRoundRect(12f, 318f, 305f, 349f, 12f, 12f, glass)
        label(c, StandardClusterVehicleReadouts.formatOdometer(frame.odometerKm), 86f, 339f, 15f, 136f)
        label(c, clock.format(Date(now)), 200f, 339f, 15f, 83f)
        label(c, frame.outsideTempC?.takeIf(Float::isFinite)?.let { "${it.roundToInt()}°C" },
            273f, 339f, 15f, 55f)
        frame.guidance?.let { g ->
            val destination = listOfNotNull(g.distance, g.road).joinToString("  ·  ")
            if (destination.isNotBlank() || arrow != null) {
                c.drawRoundRect(317f, 52f, 643f, 86f, 17f, 17f, glass)
                arrow?.invoke(c, RectF(333f, 58f, 355f, 80f))
                label(c, destination, if (arrow == null) 480f else 493f, 75f, 17f, 260f)
            }
            if (!g.trip.isNullOrBlank()) {
                c.drawRoundRect(375f, 325f, 585f, 356f, 15f, 15f, glass)
                label(c, g.trip, 480f, 346f, 16f, 190f)
            }
        }
        frame.media?.let { m ->
            c.drawRoundRect(mediaBox.left, mediaBox.top, mediaBox.right, mediaBox.bottom, 14f, 14f, glass)
            val cover = m.cover?.takeUnless { it.isRecycled }
            if (cover != null) c.drawBitmap(cover, null, RectF(717f, 245f, 763f, 291f), art)
            val left = if (cover == null) 718f else 772f
            val center = (left + 930f) / 2f
            label(c, m.title, center, 263f, 17f, 930f - left)
            label(c, m.artist, center, 285f, 15f, 930f - left, 0xffd5def7.toInt())
            m.progress?.takeIf { it in 0f..1f }?.let {
                line.color = 0x80ffffff.toInt()
                c.drawLine(718f, 302f, 930f, 302f, line)
                line.color = theme.accent
                c.drawLine(718f, 302f, 718f + 212f * it, 302f, line)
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
