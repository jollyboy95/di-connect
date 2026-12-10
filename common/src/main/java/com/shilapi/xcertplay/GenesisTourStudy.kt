package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A read-only study: camera-style instruments, not an imitation of factory vehicle indicators. */
internal object GenesisTourStudy {
    private val ivory = Color.rgb(248, 241, 228)
    private val champagne = Color.rgb(219, 191, 149)
    private val silver = Color.rgb(190, 197, 202)
    private val charcoal = Color.rgb(15, 20, 24)
    private val outline = Color.rgb(110, 103, 92)
    private val serif = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    private val sans = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    /**
     * Width/height are cluster dimensions, not the map window. All drawing stays left of the
     * provider/stock right overlays, above the bottom telltales, and within a bounded panel.
     * The host decides when media or guidance may be shown by supplying empty/null values.
     */
    fun draw(
        canvas: Canvas,
        w: Float,
        h: Float,
        speedKph: Float?,
        rangeKm: Float?,
        powerKw: Float?,
        music: ClusterMusicState.Snapshot,
        next: ClusterTurnGuidance?,
    ) {
        if (!w.isFinite() || !h.isFinite() || w <= 0f || h <= 0f) return
        val unit = min(h, w / 2.3f)
        val bounds = RectF(.028f*w, .177f*h, .727f*w, .751f*h)
        val saved = canvas.save()
        canvas.clipRect(bounds)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val words = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        fun text(value: String, x: Float, y: Float, size: Float, colour: Int,
            available: Float, align: Paint.Align = Paint.Align.LEFT, face: Typeface = sans) {
            if (available <= 0f) return
            words.color = colour
            words.textAlign = align
            words.textSize = size * unit
            words.typeface = face
            canvas.drawText(TextUtils.ellipsize(value, words, available, TextUtils.TruncateAt.END).toString(), x, y, words)
        }
        fun roundRect(box: RectF, radius: Float, colour: Int) {
            fill.color = colour
            canvas.drawRoundRect(box, radius, radius, fill)
        }

        fill.shader = LinearGradient(0f, bounds.top, 0f, bounds.bottom,
            Color.rgb(39, 43, 47), charcoal, Shader.TileMode.CLAMP)
        roundRect(bounds, .043f*unit, Color.WHITE)
        fill.shader = null
        stroke.color = outline
        stroke.strokeWidth = .0022f*unit
        canvas.drawRoundRect(bounds, .043f*unit, .043f*unit, stroke)
        stroke.color = Color.rgb(75, 74, 71)
        canvas.drawLine(.246f*w, .238f*h, .246f*w, .685f*h, stroke)

        text("TOURING", .064f*w, .295f*h, .025f, champagne, .158f*w)
        val speed = speedKph?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.toString() ?: "—"
        text(speed, .138f*w, .523f*h, .213f, ivory, .186f*w, Paint.Align.CENTER, serif)
        text("km/h", .138f*w, .605f*h, .035f, silver, .168f*w, Paint.Align.CENTER)

        val radius = min(.112f*unit, .058f*w)
        val y = .377f*h
        fun dial(x: Float, title: String, primary: String, secondary: String) {
            fill.color = Color.rgb(66, 64, 59)
            canvas.drawCircle(x, y, radius, fill)
            fill.color = charcoal
            canvas.drawCircle(x, y, radius*.88f, fill)
            stroke.color = champagne
            stroke.strokeWidth = .0024f*unit
            canvas.drawArc(RectF(x-radius*.96f, y-radius*.96f, x+radius*.96f, y+radius*.96f),
                217f, 106f, false, stroke)
            stroke.color = Color.rgb(116, 112, 105)
            stroke.strokeWidth = .0016f*unit
            for (i in 0..20) {
                val angle = Math.toRadians((35 + i*14).toDouble())
                val outer = radius*.81f
                val inner = radius*(if (i%5 == 0) .65f else .73f)
                val dx = cos(angle).toFloat()
                val dy = sin(angle).toFloat()
                canvas.drawLine(x + dx*inner, y + dy*inner, x + dx*outer, y + dy*outer, stroke)
            }
            text(primary, x, y+radius*.12f, .052f, ivory, radius*1.48f, Paint.Align.CENTER, serif)
            text(secondary, x, y+radius*.48f, .021f, silver, radius*1.41f, Paint.Align.CENTER)
            text(title, x, y+radius+.041f*h, .021f, champagne, .126f*w, Paint.Align.CENTER)
        }
        val range = rangeKm?.takeIf { it.isFinite() && it >= 0f }
        val power = powerKw?.takeIf { it.isFinite() }
        val turnDistance = next?.distanceMeters?.takeIf { next.icon != 0 && it >= 0 }
        val distanceLabel = when {
            turnDistance == null -> "—" to ""
            turnDistance < 1000 -> turnDistance.toString() to "m"
            else -> String.format(java.util.Locale.getDefault(), "%.1f", turnDistance / 1000f) to "km"
        }
        dial(.332f*w, "RANGE", range?.roundToInt()?.toString() ?: "—", if (range != null) "km" else "")
        dial(.483f*w, "HYBRID POWER",
            power?.let { val rounded = it.roundToInt(); if (rounded > 0) "+$rounded" else rounded.toString() } ?: "—",
            if (power != null) "kW" else "")
        dial(.634f*w, "NEXT TURN", distanceLabel.first, distanceLabel.second)

        val title = music.info.title?.takeIf { it.isNotBlank() }
        val artist = music.info.artist?.takeIf { it.isNotBlank() }
        if (title != null || artist != null) {
            val box = RectF(.271f*w, .560f*h, .694f*w, .710f*h)
            roundRect(box, .019f*unit, Color.rgb(39, 45, 49))
            val side = .105f*unit
            val artBox = RectF(box.left+.027f*unit, box.centerY()-side/2f,
                box.left+.027f*unit+side, box.centerY()+side/2f)
            val album = music.artwork?.takeUnless { it.isRecycled }
            if (album != null) {
                val artSave = canvas.save()
                val clip = Path().apply { addRoundRect(artBox, .010f*unit, .010f*unit, Path.Direction.CW) }
                canvas.clipPath(clip)
                val scale = maxOf(artBox.width()/album.width, artBox.height()/album.height)
                val halfW = album.width*scale/2f
                val halfH = album.height*scale/2f
                canvas.drawBitmap(album, null, RectF(artBox.centerX()-halfW, artBox.centerY()-halfH,
                    artBox.centerX()+halfW, artBox.centerY()+halfH), fill)
                canvas.restoreToCount(artSave)
            } else {
                roundRect(artBox, .010f*unit, charcoal)
                text("♪", artBox.centerX(), artBox.centerY()+.024f*unit, .049f, champagne, side, Paint.Align.CENTER)
            }
            val tx = artBox.right+.024f*unit
            val maxWidth = box.right-tx-.024f*unit
            val secondary = if (title != null) artist else null
            text(title ?: artist.orEmpty(), tx, box.centerY() - if (secondary != null) .010f*unit else -.013f*unit,
                .037f, ivory, maxWidth)
            if (secondary != null) text(secondary, tx, box.centerY()+.039f*unit, .026f, silver, maxWidth)
        }
        canvas.restoreToCount(saved)
    }
}
