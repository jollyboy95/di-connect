package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.content.ContextCompat
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import java.util.Date

/**
 * The GWM head-up display strip: turn arrow, distance to the turn, road name and arrival time,
 * only while a route is active. The car already projects speed and its own readouts, so nothing
 * else is drawn; the window is opaque black (invisible on the windscreen) and empty with no route.
 */
internal class GwmAndroidAutoHeadUpView(context: Context) : View(context) {
    enum class Anchor { LEFT, CENTRE, RIGHT }

    private val roundaboutGlyph = RoundaboutGlyph()
    private var imageBytes: ByteArray? = null

    fun setRoundaboutImage(bytes: ByteArray?) {
        if (imageBytes?.contentEquals(bytes ?: byteArrayOf()) == true || (bytes == null && imageBytes == null)) return
        imageBytes = bytes?.copyOf()
        roundaboutGlyph.image?.recycle()
        roundaboutGlyph.image = bytes?.takeIf { it.size <= 262144 }?.let {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(it, 0, it.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                val options = BitmapFactory.Options().apply { inSampleSize = 1 }
                while (maxOf(bounds.outWidth, bounds.outHeight) / options.inSampleSize > 256) options.inSampleSize *= 2
                BitmapFactory.decodeByteArray(it, 0, it.size, options)
            }.getOrNull()
        }
        invalidate()
    }

    /** Google's arrow for any turn, when the phone sends images; drawn instead of our own arrow. */
    private val turnGlyph = RoundaboutGlyph()
    private var turnBytes: ByteArray? = null

    fun setTurnImage(bytes: ByteArray?) {
        if (bytes == null && turnBytes == null) return
        if (bytes != null && turnBytes?.contentEquals(bytes) == true) return
        turnBytes = bytes?.copyOf()
        turnGlyph.image?.recycle()
        turnGlyph.image = bytes?.takeIf { it.size <= 262144 }?.let {
            runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
        }
        invalidate()
    }

    private var arrivalText: String? = null
    private val layoutPreferences = AndroidAutoHudLayout.preferences(context)
    private val layoutChanged = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == AndroidAutoHudLayout.SHOW_REMAINING_DISTANCE) invalidate()
    }

    fun setArrivalText(next: String?) {
        if (arrivalText == next) return
        arrivalText = next
        invalidate()
    }

    private var guidance: ClusterTurnGuidance? = null
    private var anchor = Anchor.CENTRE

    private val distancePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(200, 210, 224)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val etaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val etaLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(160, 172, 188)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private var arrowTint = HudThemeStyle.PLAIN.arrow
    private var style: HudThemeStyle? = null
    private var stopObserving: (() -> Unit)? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        layoutPreferences.registerOnSharedPreferenceChangeListener(layoutChanged)
        invalidate()
        stopObserving = ClusterThemeStore.observe(context) { post { invalidate() } }
    }

    override fun onDetachedFromWindow() {
        layoutPreferences.unregisterOnSharedPreferenceChangeListener(layoutChanged)
        stopObserving?.invoke()
        stopObserving = null
        super.onDetachedFromWindow()
    }

    /** Takes the Android Auto cluster theme's colour and digits (see [HudThemeStyle]). */
    private fun applyStyle(next: HudThemeStyle) {
        if (next == style) return
        style = next
        arrowTint = next.arrow
        roundaboutGlyph.inkColor = next.arrow
        glyphRes = 0
        distancePaint.color = next.text
        distancePaint.typeface = next.typeface
        etaPaint.color = next.text
        etaPaint.typeface = next.typeface
        roadPaint.color = next.muted
        etaLabelPaint.color = next.muted
    }
    private var glyph: Drawable? = null
    private var glyphRes = 0

    fun setGuidance(next: ClusterTurnGuidance?) {
        if (next == guidance) return
        guidance = next
        invalidate()
    }

    fun setAnchor(next: Anchor) {
        anchor = next
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val next = guidance?.takeIf { it.icon != 0 } ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        applyStyle(HudThemeStyle.of(context, ClusterConnection.ANDROID_AUTO))

        val unit = h * 0.5f
        distancePaint.textSize = unit * 0.62f
        roadPaint.textSize = unit * 0.30f
        etaPaint.textSize = unit * 0.40f
        etaLabelPaint.textSize = unit * 0.24f

        val distance = distanceLabel(next.distanceMeters)
        val road = roadLabel(next)
        val eta = next.arrivalEpochSeconds?.takeIf { it > 0 }?.let {
            java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(Date(it * 1000L)) // always 12-hour
        }
        val shownEta = eta ?: arrivalText?.takeIf { it.isNotBlank() }
        val arrow = unit * 0.95f
        val gap = unit * 0.28f
        // A small, squarish HUD area (just the arrow window) gets the stacked layout instead.
        if (w < h * 2.2f) {
            // H7's compact display is physically cropped to A3-C4, regardless of anchor preference.
            drawInNavWindow(canvas, next, distance, shownEta, w, h)
            return
        }
        val textW = maxOf(distancePaint.measureText(distance), minOf(roadPaint.measureText(road), unit * 3.2f))
        val etaW = shownEta?.let { maxOf(etaPaint.measureText(it), etaLabelPaint.measureText(etaLabel)) + gap * 2f } ?: 0f
        val rowW = arrow + gap + textW + etaW
        val left = when (anchor) {
            Anchor.LEFT -> h * 0.15f
            Anchor.CENTRE -> (w - rowW) / 2f
            Anchor.RIGHT -> w - rowW - h * 0.15f
        }.coerceIn(0f, (w - rowW).coerceAtLeast(0f))
        val midY = h / 2f

        glyph = glyphFor(next)
        glyph?.setBounds(left.toInt(), (midY - arrow / 2f).toInt(), (left + arrow).toInt(), (midY + arrow / 2f).toInt())
        glyph?.draw(canvas)

        val textLeft = left + arrow + gap
        canvas.drawText(distance, textLeft, midY + unit * 0.05f, distancePaint)
        if (road.isNotEmpty()) {
            canvas.drawText(ellipsize(road, unit * 3.2f, roadPaint), textLeft, midY + unit * 0.48f, roadPaint)
        }
        shownEta?.let {
            val etaLeft = textLeft + textW + gap * 2f
            canvas.drawText(etaLabel, etaLeft, midY - unit * 0.18f, etaLabelPaint)
            canvas.drawText(it, etaLeft, midY + unit * 0.30f, etaPaint)
        }
    }

    /** Arrow on top, distance under it, arrival time last; everything centred and sized to fit. */
    /**
     * The H7 HUD shows display 3 (480x240) only through its nav-arrow window, measured with a
     * 10x5 grid as cells A3-C4, with column C only half visible: x 0-25 %, y 42-78 % (120x86 px). A large arrow and the distance
     * to the turn on one line; kilometres left and "A:" with the arrival time below.
     */
    private fun drawInNavWindow(canvas: Canvas, next: ClusterTurnGuidance, distance: String, eta: String?, w: Float, h: Float) {
        val inset = h * 0.02f
        val left = w * NAV_WINDOW_LEFT + inset
        val right = w * NAV_WINDOW_RIGHT - inset
        val top = h * NAV_WINDOW_TOP + inset
        val bottom = h * NAV_WINDOW_BOTTOM - inset
        val boxW = right - left
        val boxH = bottom - top
        if (eta == null) {
            // Nothing for a second line: give the whole window to a large arrow over a large distance.
            val big = minOf(boxH * 0.62f, boxW * 0.70f)
            glyph = glyphFor(next)
            val gx = left + (boxW - big) / 2f
            glyph?.setBounds(gx.toInt(), top.toInt(), (gx + big).toInt(), (top + big).toInt())
            glyph?.draw(canvas)
            distancePaint.textAlign = Paint.Align.CENTER
            // Digits are about 0.7 of the type size tall, so this fills the space under the arrow.
            distancePaint.textSize = (boxH - big) * 1.25f
            while (distancePaint.textSize > 8f && distancePaint.measureText(distance) > boxW) distancePaint.textSize *= 0.92f
            val lineTop = top + big
            canvas.drawText(distance, left + boxW / 2f, lineTop + (bottom - lineTop) / 2f - (distancePaint.descent() + distancePaint.ascent()) / 2f, distancePaint)
            distancePaint.textAlign = Paint.Align.LEFT
            return
        }
        // The arrow (or roundabout) takes the full height of a taller first line; the second line
        // is one compact row: kilometres left on the left, then "A:" and the arrival time.
        val lineOne = boxH * 0.74f
        val arrow = minOf(lineOne, boxW * 0.54f)

        glyph = glyphFor(next)
        val arrowTop = top + (lineOne - arrow) / 2f
        glyph?.setBounds(left.toInt(), arrowTop.toInt(), (left + arrow).toInt(), (arrowTop + arrow).toInt())
        glyph?.draw(canvas)

        val textLeft = left + arrow + boxW * 0.04f
        val textWidth = right - textLeft
        distancePaint.textAlign = Paint.Align.LEFT
        distancePaint.textSize = lineOne * 0.48f
        while (distancePaint.textSize > 8f && distancePaint.measureText(distance) > textWidth) distancePaint.textSize *= 0.92f
        val distanceBaseline = top + lineOne / 2f - (distancePaint.descent() + distancePaint.ascent()) / 2f
        canvas.drawText(distance, textLeft, distanceBaseline, distancePaint)

        val lineTwoTop = top + lineOne
        val lineTwo = bottom - lineTwoTop
        val showRemainingDistance = AndroidAutoHudLayout.showRemainingDistance(layoutPreferences)
        val km = next.remainingMeters?.takeIf { showRemainingDistance && it > 0 }?.let { meters ->
            if (meters >= 100_000) "${meters / 1000} km" else String.format(java.util.Locale.US, "%.1f km", meters / 1000f)
        }
        // No AM/PM: the window is about 110 px wide, and an arrival a few hours off is not ambiguous.
        val clock = eta.substringBefore(' ')
        etaPaint.textAlign = Paint.Align.LEFT
        etaLabelPaint.textAlign = Paint.Align.LEFT
        etaPaint.textSize = lineTwo * if (showRemainingDistance) 0.86f else 1.04f
        var space = 0f
        fun rowWidth(): Float {
            etaLabelPaint.textSize = etaPaint.textSize * 0.72f
            space = etaPaint.textSize * 0.22f
            return (km?.let { etaPaint.measureText(it) + space * 1.6f } ?: 0f) + etaLabelPaint.measureText(ARRIVAL_MARK) + space +
                etaPaint.measureText(clock)
        }
        while (etaPaint.textSize > 8f && rowWidth() > boxW) etaPaint.textSize *= 0.95f
        val baseline = lineTwoTop + lineTwo / 2f - (etaPaint.descent() + etaPaint.ascent()) / 2f
        var x = if (showRemainingDistance) left else left + (boxW - rowWidth()).coerceAtLeast(0f) / 2f
        km?.let { canvas.drawText(it, x, baseline, etaPaint); x += etaPaint.measureText(it) + space * 1.6f }
        canvas.drawText(ARRIVAL_MARK, x, baseline, etaLabelPaint)
        canvas.drawText(clock, x + etaLabelPaint.measureText(ARRIVAL_MARK) + space, baseline, etaPaint)
    }

    private companion object {
        const val ARRIVAL_MARK = "A:"
        const val NAV_WINDOW_LEFT = 0f
        // Re-measured on the windscreen: column C is only half visible, so the window ends near
        // 25 %, and the 40 % / 80 % edges sit right on the boundary. Keep a margin inside both.
        const val NAV_WINDOW_RIGHT = 0.25f
        const val NAV_WINDOW_TOP = 0.42f
        const val NAV_WINDOW_BOTTOM = 0.78f
    }

    private fun drawStacked(canvas: Canvas, next: ClusterTurnGuidance, distance: String, eta: String?, w: Float, h: Float) {
        // On the H7 the car's own HUD layer covers most of display 3 and leaves the nav-arrow window
        // on the left, so the position setting picks the column the stack is centred in.
        val (regionLeft, regionWidth) = when (anchor) {
            Anchor.LEFT -> 0f to w * 0.42f
            Anchor.CENTRE -> 0f to w
            Anchor.RIGHT -> w * 0.58f to w * 0.42f
        }
        val lines = if (eta != null) 3.0f else 2.3f
        val unit = minOf(h / lines, regionWidth * 0.62f)
        val arrow = unit * 1.05f
        val total = arrow + unit * 0.75f + (if (eta != null) unit * 0.55f else 0f)
        var y = (h - total) / 2f
        val cx = regionLeft + regionWidth / 2f
        glyph = glyphFor(next)
        glyph?.setBounds((cx - arrow / 2f).toInt(), y.toInt(), (cx + arrow / 2f).toInt(), (y + arrow).toInt())
        glyph?.draw(canvas)
        y += arrow
        distancePaint.textSize = unit * 0.55f
        distancePaint.textAlign = Paint.Align.CENTER
        val shown = ellipsize(distance, regionWidth * 0.96f, distancePaint)
        canvas.drawText(shown, cx, y + unit * 0.62f, distancePaint)
        distancePaint.textAlign = Paint.Align.LEFT
        y += unit * 0.75f
        eta?.let {
            etaPaint.textSize = unit * 0.36f
            etaPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(ellipsize("$etaLabel $it", regionWidth * 0.96f, etaPaint), cx, y + unit * 0.42f, etaPaint)
            etaPaint.textAlign = Paint.Align.LEFT
        }
    }

    private fun glyphFor(next: ClusterTurnGuidance): Drawable? {
        if (turnGlyph.image != null && !NavDemo.active) {
            glyphRes = 0
            return turnGlyph
        }
        if (next.icon in setOf(11, 12, 17, 18)) {
            roundaboutGlyph.exitNumber = next.roundaboutExit
            // Do not leave the roundabout drawable cached as a normal turn's resource.
            glyphRes = 0
            return roundaboutGlyph
        }
        val res = clusterTurnGlyphRes(next.icon)
        if (res != glyphRes) {
            glyph = ContextCompat.getDrawable(context, res)?.mutate()?.apply { setTint(arrowTint) }
            glyphRes = res
        }
        return glyph
    }

    /** Prefer the phone’s artwork; otherwise show a neutral, numbered roundabout. */
    private class RoundaboutGlyph : Drawable() {
        var exitNumber = 0
        var image: Bitmap? = null
        private val ring = RectF()
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = HudThemeStyle.PLAIN.arrow
            strokeCap = Paint.Cap.ROUND
        }
        var inkColor: Int
            get() = ink.color
            set(value) { ink.color = value }
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        override fun draw(canvas: Canvas) {
            val box = RectF(bounds)
            image?.takeUnless { it.isRecycled }?.let {
                canvas.drawBitmap(it, null, box, bitmapPaint)
                return
            }
            val size = minOf(box.width(), box.height())
            val cx = box.centerX()
            val cy = box.centerY()
            val radius = size * .37f
            ring.set(cx - radius, cy - radius, cx + radius, cy + radius)
            ink.strokeWidth = size * .08f
            ink.style = Paint.Style.STROKE
            // Equal, rounded segments mark the island. No entry stem, exit branch or arrowhead:
            // this fallback has no geometric evidence and must look identical in either direction.
            for (quadrant in 0..3) {
                canvas.drawArc(ring, 13f + quadrant * 90f, 64f, false, ink)
            }
            if (exitNumber in 1..10) {
                number.textSize = size * (if (exitNumber < 10) .52f else .43f)
                canvas.drawText(exitNumber.toString(), cx, cy - (number.ascent() + number.descent()) / 2f, number)
            }
        }
        override fun setAlpha(alpha: Int) { ink.alpha = alpha; number.alpha = alpha; bitmapPaint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { bitmapPaint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Android") override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private val etaLabel: String get() = context.getString(R.string.settings_gwm_hud_arrival)

    private fun distanceLabel(meters: Int): String = when {
        meters <= 20 -> context.getString(R.string.turn_card_now)
        meters < 1000 -> context.getString(R.string.turn_card_distance_m, (meters / 10) * 10)
        else -> context.getString(R.string.turn_card_distance_km, meters / 100 / 10f)
    }

    private fun roadLabel(next: ClusterTurnGuidance): String =
        if (next.roundaboutExit in 1..9) context.getString(R.string.turn_card_exit, next.roundaboutExit) else next.road

    private fun ellipsize(text: String, maxWidth: Float, paint: Paint): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 0 && paint.measureText(text.take(end) + "…") > maxWidth) end--
        return text.take(end) + "…"
    }
}


