package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
import android.text.TextPaint
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Original instrument-first retro sport composition. Draws within an explicit safe envelope;
 * the central route, right-hand provider card and lower factory indicators stay clear.
 */
internal object RetroSportStudy {
    private val panel = Color.rgb(19, 24, 23)
    private val edge = Color.rgb(86, 99, 79)
    private val text = Color.rgb(247, 249, 236)
    private val muted = Color.rgb(194, 205, 187)
    private val lime = Color.rgb(223, 244, 129)
    private val regen = Color.rgb(122, 221, 190)
    private val dormant = Color.rgb(55, 67, 56)
    private val mono = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val ui = Typeface.create("sans-serif", Typeface.NORMAL)

    fun draw(
        canvas: Canvas,
        w: Float,
        h: Float,
        speedKph: Float?,
        rangeKm: Float?,
        powerKw: Float?,
        music: ClusterMusicState.Snapshot,
        next: ClusterTurnGuidance?,
        drawTurnGlyph: ((Canvas, ClusterTurnGuidance, RectF, Int) -> Unit)? = null,
    ) {
        if (!w.isFinite() || !h.isFinite() || w <= 0f || h <= 0f) return
        val saved = canvas.save()
        // Never occupy the Google card or any of the low factory telltales/gear/READY slots.
        canvas.clipRect(.038f * w, .148f * h, .337f * w, .788f * h)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val label = TextPaint(Paint.ANTI_ALIAS_FLAG)
        fun box(l: Float, t: Float, r: Float, b: Float) = RectF(l * w, t * h, r * w, b * h)
        fun card(bounds: RectF) {
            fill.style = Paint.Style.FILL
            fill.color = panel
            canvas.drawRoundRect(bounds, .012f * h, .012f * h, fill)
            fill.strokeWidth = .002f * h
            fill.style = Paint.Style.STROKE
            fill.color = edge
            canvas.drawRoundRect(bounds, .012f * h, .012f * h, fill)
            fill.style = Paint.Style.FILL
        }
        fun type(value: CharSequence, x: Float, y: Float, size: Float, colour: Int, width: Float, bold: Boolean = false) {
            if (width <= 0) return
            label.color = colour
            label.typeface = if (bold) mono else ui
            label.textSize = size * h
            val visible = TextUtils.ellipsize(value, label, width, TextUtils.TruncateAt.END).toString()
            canvas.drawText(visible, x, y, label)
        }

        val speedBox = box(.045f, .16f, .329f, .384f)
        card(speedBox)
        val sx = speedBox.left + .028f * h
        val sw = speedBox.right - .027f * h - sx
        type("ROAD SPEED", sx, .209f * h, .025f, muted, sw, true)
        val speed = speedKph?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.toString() ?: "—"
        type(speed, sx, .332f * h, .125f, lime, sw * .60f, true)
        type("km/h", sx + sw * .63f, .294f * h, .029f, text, sw * .37f)
        rangeKm?.takeIf { it.isFinite() && it >= 0f }?.let {
            type("${it.roundToInt()} km range", sx + sw * .63f, .342f * h, .021f, muted, sw * .37f, true)
        }

        next?.takeIf { it.icon != 0 && (it.distanceMeters >= 0 || it.road.isNotBlank()) }?.let { guidance ->
            val nav = box(.045f, .398f, .329f, .518f)
            card(nav)
            val pad = .027f * h
            val glyphSize = .073f * h
            val left = nav.left + pad
            if (drawTurnGlyph != null) {
                val top = nav.centerY() - glyphSize * .5f
                drawTurnGlyph(canvas, guidance, RectF(left, top, left + glyphSize, top + glyphSize), lime)
            }
            val tx = left + if (drawTurnGlyph == null) 0f else glyphSize + pad
            val tw = nav.right - pad - tx
            val metres = guidance.distanceMeters
            val distance = when {
                metres < 0 -> null
                metres < 1_000 -> "$metres m"
                else -> {
                    // Format in tenths without implying more precision than the projection supplied.
                    val scaled = metres / 100
                    "${scaled / 10}.${scaled % 10} km"
                }
            }
            type(distance ?: "NEXT TURN", tx, .449f * h, .035f, lime, tw, true)
            if (guidance.road.isNotBlank()) type(guidance.road, tx, .489f * h, .026f, text, tw)
        }

        val power = powerKw?.takeIf(Float::isFinite)
        val powerBox = box(.045f, .532f, .329f, .641f)
        card(powerBox)
        val px = powerBox.left + .027f * h
        val right = powerBox.right - .027f * h
        val mid = (px + right) / 2f
        val half = (right - px) / 2f
        val steps = 8
        val pitch = half / steps
        type("CHARGE", px, .568f * h, .024f, regen, (right - px) * .32f, true)
        if (power != null) {
            type(GwmAndroidAutoClusterView.formatKw(power), px + (right - px) * .36f, .568f * h, .024f, text,
                (right - px) * .31f, true)
        }
        type("POWER", px + (right - px) * .72f, .568f * h, .024f, lime, (right - px) * .28f, true)
        val active = power?.let {
            ceil((abs(it) / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceAtMost(1f) * steps).toInt()
        } ?: 0
        for (i in 0 until steps) {
            val top = (.611f - i * .0035f) * h
            val offset = (i + .14f) * pitch
            val segment = pitch * .72f
            fill.color = if (power != null && power < 0 && i < active) regen else dormant
            canvas.drawRect(mid - offset - segment, top, mid - offset, .624f * h, fill)
            fill.color = if (power != null && power > 0 && i < active) lime else dormant
            canvas.drawRect(mid + offset, top, mid + offset + segment, .624f * h, fill)
        }

        val title = music.info.title?.takeIf { it.isNotBlank() }
        val artist = music.info.artist?.takeIf { it.isNotBlank() }
        if (title != null || artist != null) {
            val media = box(.045f, .655f, .329f, .778f)
            card(media)
            val artX = media.left + .024f * h
            val artTop = media.top + .016f * h
            val artSize = .090f * h
            val artwork = music.artwork?.takeUnless(Bitmap::isRecycled)
            val artBox = RectF(artX, artTop, artX + artSize, artTop + artSize)
            if (artwork != null) {
                val side = minOf(artwork.width, artwork.height)
                val x = (artwork.width - side) / 2
                val y = (artwork.height - side) / 2
                canvas.drawBitmap(artwork, android.graphics.Rect(x, y, x + side, y + side), artBox, fill)
            } else {
                fill.color = dormant
                canvas.drawRect(artBox, fill)
                type("♪", artX + .029f * h, artTop + .067f * h, .046f, lime, artSize)
            }
            val tx = artBox.right + .026f * h
            val tw = media.right - .024f * h - tx
            type(title ?: artist.orEmpty(), tx, .705f * h, .035f, text, tw, true)
            if (title != null && artist != null) type(artist, tx, .748f * h, .025f, muted, tw)
        }
        canvas.restoreToCount(saved)
    }
}
