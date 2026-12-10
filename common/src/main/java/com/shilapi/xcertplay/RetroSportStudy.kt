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
 * the right-hand provider card and the cluster's lower factory indicators are not obscured.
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
        canvas.clipRect(.058f * w, .16f * h, .715f * w, .788f * h)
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

        val speedBox = box(.065f, .18f, .318f, .765f)
        card(speedBox)
        val sx = speedBox.left + .037f * h
        val sw = speedBox.right - .035f * h - sx
        type("ROAD SPEED", sx, .285f * h, .033f, muted, sw, true)
        val speed = speedKph?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.toString() ?: "—"
        type(speed, sx, .505f * h, .205f, lime, sw, true)
        type("km/h", sx, .571f * h, .040f, text, sw)
        rangeKm?.takeIf { it.isFinite() && it >= 0f }?.let {
            fill.color = edge
            canvas.drawRect(sx, .62f * h, speedBox.right - .035f * h, .623f * h, fill)
            type("RANGE  ${it.roundToInt()} km", sx, .70f * h, .037f, text, sw, true)
        }

        next?.takeIf { it.icon != 0 && (it.distanceMeters >= 0 || it.road.isNotBlank()) }?.let { guidance ->
            val nav = box(.338f, .18f, .709f, .344f)
            card(nav)
            val pad = .027f * h
            val glyphSize = .099f * h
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
            type(distance ?: "NEXT TURN", tx, .251f * h, .046f, lime, tw, true)
            if (guidance.road.isNotBlank()) type(guidance.road, tx, .305f * h, .032f, text, tw)
        }

        val power = powerKw?.takeIf(Float::isFinite)
        val powerBox = box(.338f, .36f, .709f, .568f)
        card(powerBox)
        val px = powerBox.left + .027f * h
        val right = powerBox.right - .027f * h
        val mid = (px + right) / 2f
        val half = (right - px) / 2f
        val steps = 8
        val pitch = half / steps
        type("CHARGE", px, .418f * h, .032f, regen, right - px, true)
        if (power != null) {
            type(GwmAndroidAutoClusterView.formatKw(power), mid - .063f * h, .418f * h, .032f, text,
                half * .65f, true)
        }
        type("POWER", right - .116f * h, .418f * h, .032f, lime, .116f * h, true)
        val active = power?.let {
            ceil((abs(it) / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceAtMost(1f) * steps).toInt()
        } ?: 0
        for (i in 0 until steps) {
            val top = (.506f - i * .006f) * h
            val offset = (i + .14f) * pitch
            val segment = pitch * .72f
            fill.color = if (power != null && power < 0 && i < active) regen else dormant
            canvas.drawRect(mid - offset - segment, top, mid - offset, .539f * h, fill)
            fill.color = if (power != null && power > 0 && i < active) lime else dormant
            canvas.drawRect(mid + offset, top, mid + offset + segment, .539f * h, fill)
        }

        val title = music.info.title?.takeIf { it.isNotBlank() }
        val artist = music.info.artist?.takeIf { it.isNotBlank() }
        if (title != null || artist != null) {
            val media = box(.338f, .589f, .709f, .765f)
            card(media)
            val artX = media.left + .024f * h
            val artTop = media.top + .022f * h
            val artSize = .131f * h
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
                type("♪", artX + .047f * h, artTop + .091f * h, .064f, lime, artSize)
            }
            val tx = artBox.right + .026f * h
            val tw = media.right - .024f * h - tx
            type(title ?: artist.orEmpty(), tx, .663f * h, .045f, text, tw, true)
            if (title != null && artist != null) type(artist, tx, .719f * h, .031f, muted, tw)
        }
        canvas.restoreToCount(saved)
    }
}
