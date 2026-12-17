package com.shilapi.xcertplay

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.shilapi.xcertplay.host.R
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** Overlay study for the approved Panoramic Horizon. No map, telltales or sample data is drawn here. */
internal class PanoramicHorizonDashboard(context: Context, useRustMediaGlass: Boolean = true) {
    data class Guidance(val distance: String?, val road: String?, val trip: String?)
    data class Media(val title: String?, val artist: String?, val cover: Bitmap?, val progress: Float?)
    data class Frame(
        val speedKph: Float? = null,
        val fuelPercent: Float? = null,
        val rangeKm: Float? = null,
        val odometerKm: Float? = null,
        val outsideTempC: Float? = null,
        val guidance: Guidance? = null,
        val media: Media? = null,
        val fuelDoorLeft: Boolean = false,
    )

    private val face = runCatching {
        ResourcesCompat.getFont(context, R.font.panoramic_horizon_manrope)
    }.getOrNull() ?: Typeface.create("sans-serif", Typeface.BOLD)
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val readoutInkBounds = Rect()
    private val fuelDoorMarker = FuelDoorMarker()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = .65f
        color = Color.WHITE
    }
    private val mediaMaterialPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val mediaResources = context.resources
    // Material is baked offline; leave map, live readouts and card placement to Canvas.
    private val rustMediaGlass by lazy {
        if (useRustMediaGlass) loadMediaMaterial(R.drawable.panoramic_horizon_media_glass) else null
    }
    private val rustWrappedMediaGlass by lazy {
        if (useRustMediaGlass) loadMediaMaterial(R.drawable.panoramic_horizon_media_glass_wrapped) else null
    }

    private fun loadMediaMaterial(id: Int): Bitmap? = try {
        BitmapFactory.decodeResource(mediaResources, id)
    } catch (_: Resources.NotFoundException) {
        null
    }
    private val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val turnBox = RectF(36f, 50f, 252f, 113f)
    private val wrappedTurnBox = RectF(36f, 50f, 252f, 132f)
    private val arrowSlot = RectF(53f, 66f, 77f, 91f)
    private val fuelBox = RectF(35f, 309f, 340f, 347f)
    // Expand toward the map centre while keeping the right edge and provider-credit gutter fixed.
    private val mediaBox = RectF(705f, 235f, 932f, 302f)
    private val wrappedMediaBox = RectF(mediaBox.left, mediaBox.top, mediaBox.right, 310f)
    private val coverSlot = RectF(mediaBox.left + 11f, 247f, mediaBox.left + 52f, 288f)
    private val coverClip = Path().apply { addRoundRect(coverSlot, 7f, 7f, Path.Direction.CW) }
    private val coverDest = RectF()
    private val turnGlass = material(turnBox)
    private val wrappedTurnGlass = material(wrappedTurnBox)
    private val fuelGlass = material(fuelBox)
    private val mediaGlass = material(mediaBox)
    private val wrappedMediaGlass = material(wrappedMediaBox)
    private val number = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-AU"))
    private val clock = SimpleDateFormat("h:mm a", Locale.ENGLISH)
    private var cachedMinute = Long.MIN_VALUE
    private var cachedZone: TimeZone? = null
    private var clockText = ""

    fun draw(canvas: Canvas, width: Float, height: Float, frame: Frame, nowMs: Long,
             arrow: ((Canvas, RectF) -> Unit)? = null, zone: TimeZone = TimeZone.getDefault()) {
        if (width <= 0f || height <= 0f) return
        STAGE.draw(canvas, width, height, decorate = {}, live = { _, _ ->
            val minute = nowMs / 60_000L
            if (minute != cachedMinute || cachedZone != zone) {
                cachedMinute = minute
                cachedZone = zone
                clock.timeZone = zone
                clockText = clock.format(Date(nowMs)).lowercase(Locale.ENGLISH)
            }
            // Above and to the right of the H7 car indicator, not at the wheel's rim.
            text(canvas, clockText, 918f, 69f, 15f, 89f, WHITE, Paint.Align.RIGHT, shadow = ReadoutShadow.SMALL)
            frame.outsideTempC?.takeIf { it.isFinite() }?.let {
                text(canvas, "${it.roundToInt()}°C", 918f, 96f, 10f, 45f, SOFT, Paint.Align.RIGHT, shadow = ReadoutShadow.SMALL)
            }
            valid(frame.speedKph)?.let {
                val speed = it.roundToInt().toString()
                val drawnWidth = text(canvas, speed, 64f, 244f, 64f, 128f, WHITE, fit = true, shadow = ReadoutShadow.SPEED)
                text(canvas, "km/h", 77f + drawnWidth, 238f, 12f, 46f, SOFT, shadow = ReadoutShadow.SMALL)
            }
            frame.guidance?.let { guidance ->
                val distance = guidance.distance?.takeIf { it.isNotBlank() }
                val road = guidance.road?.takeIf { it.isNotBlank() }
                val trip = guidance.trip?.takeIf { it.isNotBlank() }
                if (distance != null || road != null || trip != null || arrow != null) {
                    val x = if (arrow != null) 87f else 51f
                    val availableWidth = turnBox.right - x - 10f
                    val wrapAt = road?.let { labelBreak(it, availableWidth, 16f) }
                    if (wrapAt == null) glass(canvas, turnBox, turnGlass, 16f)
                    else glass(canvas, wrappedTurnBox, wrappedTurnGlass, 16f)
                    if (arrow != null) {
                        val save = canvas.save()
                        try {
                            canvas.clipRect(arrowSlot)
                            arrow(canvas, arrowSlot)
                        } finally { canvas.restoreToCount(save) }
                    }
                    distance?.let { text(canvas, it, x, 69f, 12f, availableWidth, AQUA) }
                    road?.let {
                        val baseline = if (distance != null) 88f else 78f
                        if (wrapAt == null) text(canvas, it, x, baseline, 16f, availableWidth, WHITE)
                        else {
                            text(canvas, it.substring(0, wrapAt).trimEnd(), x, baseline, 16f, availableWidth, WHITE)
                            text(canvas, it.substring(wrapAt).trimStart(), x, baseline + 19f, 16f, availableWidth, WHITE)
                        }
                    }
                    trip?.let {
                        val baseline = when {
                            wrapAt != null -> 123f
                            road != null || distance != null -> 104f
                            else -> 86f
                        }
                        text(canvas, it, x, baseline, 10f, availableWidth, SOFT)
                    }
                }
            }
            drawFuel(canvas, frame)
            frame.media?.let { drawMedia(canvas, it) }
        })
    }

    private fun drawFuel(canvas: Canvas, frame: Frame) {
        val percent = frame.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }
        val range = valid(frame.rangeKm)
        val odo = valid(frame.odometerKm)
        if (percent == null && range == null && odo == null) return
        glass(canvas, fuelBox, fuelGlass, 12f)
        val fuelText = listOfNotNull(percent?.let { "${it.roundToInt()}%" },
            range?.let { "${number.format(it.roundToInt())} km" }).joinToString("  ·  ")
        if (fuelText.isNotEmpty()) {
            if (frame.fuelDoorLeft) fuelDoorMarker.drawLeftOfPump(canvas, 49f, 321f, 4f, WHITE)
            text(canvas, "Fuel", 49f, 324f, 9f, 30f, SOFT)
            text(canvas, fuelText, 80f, 324f, 13f, 116f, WHITE)
        }
        if (percent != null) {
            rail(canvas, 50f, 332f, 185f, percent / 100f)
        }
        if (odo != null) {
            if (fuelText.isNotEmpty()) {
                fill.color = 0x569cbecf
                canvas.drawRect(201f, 317f, 202f, 339f, fill)
            }
            text(canvas, "${number.format(odo.roundToInt())} km", 217f, 324f, 13f, 111f, WHITE)
            text(canvas, "Odometer", 217f, 339f, 9f, 111f, SOFT)
        }
    }

    private fun drawMedia(canvas: Canvas, media: Media) {
        val title = media.title?.takeIf { it.isNotBlank() }
        val artist = media.artist?.takeIf { it.isNotBlank() }
        if (title == null && artist == null) return
        val cover = media.cover?.takeUnless { it.isRecycled }
        val x = if (cover != null) coverSlot.right + 11f else mediaBox.left + 12f
        val width = mediaBox.right - x - 12f
        val label = title ?: artist.orEmpty()
        val wrapAt = title?.let { labelBreak(it, width, 14f) }
        if (wrapAt == null) {
            val surface = rustMediaGlass
            if (surface != null) canvas.drawBitmap(surface, null, mediaBox, mediaMaterialPaint)
            else glass(canvas, mediaBox, mediaGlass, 14f)
        } else {
            val surface = rustWrappedMediaGlass
            if (surface != null) canvas.drawBitmap(surface, null, wrappedMediaBox, mediaMaterialPaint)
            else glass(canvas, wrappedMediaBox, wrappedMediaGlass, 14f)
        }
        if (cover != null) {
            val fit = maxOf(coverSlot.width() / cover.width, coverSlot.height() / cover.height)
            coverDest.set(coverSlot.centerX() - cover.width * fit / 2f,
                coverSlot.centerY() - cover.height * fit / 2f,
                coverSlot.centerX() + cover.width * fit / 2f,
                coverSlot.centerY() + cover.height * fit / 2f)
            val save = canvas.save()
            try {
                canvas.clipPath(coverClip)
                canvas.drawBitmap(cover, null, coverDest, coverPaint)
            } finally { canvas.restoreToCount(save) }
        }
        text(canvas, if (wrapAt == null) label else label.substring(0, wrapAt).trimEnd(),
            x, 257f, 14f, width, WHITE)
        if (wrapAt != null) {
            text(canvas, label.substring(wrapAt).trimStart(), x, 273f, 14f, width, WHITE)
        }
        if (title != null && artist != null) {
            text(canvas, artist, x, if (wrapAt == null) 275f else 288f, 11f, width, SOFT)
        }
        media.progress?.takeIf { it.isFinite() && it in 0f..1f }?.let {
            rail(canvas, x, if (wrapAt == null) 284f else 296f, mediaBox.right - 13f, it)
        }
    }

    // Prefer two full-size lines to smaller text; do not split a word at the wrap.
    private fun labelBreak(value: String, width: Float, size: Float): Int? {
        ink.typeface = face
        ink.textSize = size
        if (ink.measureText(value) <= width) return null
        val limit = ink.breakText(value, true, width, null)
        for (i in minOf(limit, value.lastIndex) downTo 1) {
            if (value[i].isWhitespace() && !value[i - 1].isWhitespace() &&
                value.substring(i).any { !it.isWhitespace() }) return i
        }
        return null
    }

    private fun glass(canvas: Canvas, box: RectF, material: Glass, radius: Float) {
        // The Paint is reused by meter tracks and dividers. A prior frame's
        // translucent colour must never multiply the next glass gradient.
        fill.color = Color.WHITE
        fill.shader = material.body
        canvas.drawRoundRect(box, radius, radius, fill)
        fill.shader = null
        edge.shader = material.lip
        canvas.drawRoundRect(box, radius, radius, edge)
        edge.shader = null
    }

    private fun rail(canvas: Canvas, left: Float, top: Float, right: Float, fraction: Float) {
        fill.color = 0x707fadc4
        canvas.drawRoundRect(left, top, right, top + 4f, 2f, 2f, fill)
        if (fraction > 0f) {
            fill.color = AQUA
            canvas.drawRoundRect(left, top, left + (right - left) * fraction, top + 4f, 2f, 2f, fill)
        }
    }

    private fun text(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
                     width: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, fit: Boolean = false,
                     shadow: ReadoutShadow? = null): Float {
        ink.color = color
        ink.typeface = face
        ink.textSize = size
        ink.textAlign = align
        if (fit) ink.textSize *= (width / ink.measureText(value).coerceAtLeast(1f)).coerceAtMost(1f)
        val label = if (fit) value else TextUtils.ellipsize(value, ink, width, TextUtils.TruncateAt.END).toString()
        // The shadow follows the exact glyphs, alignment and fitted size. No
        // dark patch is placed independently on the map behind the readout.
        if (shadow != null && label.isNotEmpty()) {
            // Constrain the low-opacity blur tail as well as the visible stroke.
            // The box follows the visible ink, not the design coords or text advance.
            ink.getTextBounds(label, 0, label.length, readoutInkBounds)
            val advance = ink.measureText(label)
            val left = when (align) {
                Paint.Align.RIGHT -> x - advance
                Paint.Align.CENTER -> x - advance / 2f
                else -> x
            }
            val save = canvas.save()
            try {
                canvas.clipRect(left + readoutInkBounds.left - shadow.pad,
                    y + readoutInkBounds.top - shadow.pad,
                    left + readoutInkBounds.right + shadow.pad,
                    y + readoutInkBounds.bottom + shadow.pad)
                ink.color = READOUT_EDGE
                ink.style = Paint.Style.STROKE
                ink.strokeJoin = Paint.Join.ROUND
                ink.strokeWidth = shadow.stroke
                ink.setShadowLayer(shadow.radius, 0f, shadow.drop, READOUT_SHADE)
                canvas.drawText(label, x, y, ink)
            } finally {
                canvas.restoreToCount(save)
                ink.clearShadowLayer()
                ink.style = Paint.Style.FILL
                ink.color = color
            }
        }
        canvas.drawText(label, x, y, ink)
        return ink.measureText(label)
    }

    private fun valid(value: Float?) = value?.takeIf { it.isFinite() && it >= 0f }

    private enum class ReadoutShadow(val stroke: Float, val radius: Float, val drop: Float, val pad: Float) {
        SMALL(1.4f, 1.35f, .4f, 2f),
        SPEED(2.7f, 2.8f, .75f, 4.5f),
    }

    private data class Glass(val body: Shader, val lip: Shader)

    // Midnight-blue glass with a quiet illuminated top edge, as in the approved
    // art. Denser than the old grey glass so a bright provider road does not show
    // through the text. Confined to the existing card outlines.
    private fun material(box: RectF): Glass = Glass(
        body = LinearGradient(box.left, box.top, box.right, box.bottom,
            intArrayOf(0xf41c3246.toInt(), 0xf20e2031.toInt(), 0xf70b1724.toInt()),
            floatArrayOf(0f, .25f, 1f), Shader.TileMode.CLAMP),
        lip = LinearGradient(0f, box.top, 0f, box.bottom,
            intArrayOf(0x729fc5dd, 0x3d6c95b0, 0x4763839a),
            floatArrayOf(0f, .32f, 1f), Shader.TileMode.CLAMP),
    )

    companion object {
        val STAGE = ArtworkThemeStage(960f, 360f)
        private val READOUT_EDGE = 0xe50a1523.toInt()
        private val READOUT_SHADE = 0xe6091524.toInt()
        private val WHITE = Color.rgb(243, 248, 252)
        private val SOFT = Color.rgb(197, 212, 223)
        private val AQUA = Color.rgb(135, 216, 239)
    }
}
