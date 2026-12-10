package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import kotlin.math.max
import kotlin.math.roundToInt

/** Upper information band on the existing full-width map. No projection or media controls. */
internal object SkylinePanelStudy {
    // The upper band stops before the right-hand factory warning area at 17% height.
    // The optional media card stops above the lower-left telltales at 80% height.
    private val panel = Color.rgb(8, 17, 27)
    private val secondaryPanel = Color.rgb(15, 27, 41)
    private val edge = Color.rgb(73, 107, 137)
    private val primary = Color.rgb(243, 248, 255)
    private val muted = Color.rgb(185, 202, 218)
    private val accent = Color.rgb(115, 216, 255)
    private val typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    @Suppress("UNUSED_PARAMETER")
    fun draw(
        canvas: Canvas, w: Float, h: Float, speedKph: Float?, rangeKm: Float?, powerKw: Float?,
        music: ClusterMusicState.Snapshot, next: ClusterTurnGuidance?,
        drawTurnGlyph: ((Canvas, ClusterTurnGuidance, RectF, Int) -> Unit)? = null,
    ) {
        if (!w.isFinite() || !h.isFinite() || w <= 0f || h <= 0f) return
        val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = SkylinePanelStudy.typeface }
        val saved = canvas.save()
        try {
            val upper = RectF(.04f*w, .035f*h, .96f*w, .162f*h)
            val topSave = canvas.save()
            canvas.clipRect(upper)
            capsule(canvas, upper, .024f*h, panel, fill)
            fill.color = accent
            canvas.drawRoundRect(.055f*w, .049f*h, .060f*w, .144f*h, .004f*h, .004f*h, fill)
            val speed = speedKph?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.toString() ?: "—"
            write(canvas, text, speed, .077f*w, .127f*h, .087f*h, primary, .135f*w)
            write(canvas, text, "km/h", .219f*w, .126f*h, .034f*h, muted, .08f*w)

            val route = next?.takeIf { it.icon != 0 }
            val distance = route?.distanceMeters?.takeIf { it >= 0 }?.let(::distanceLabel)
            val road = route?.road?.let(::line)?.takeIf(String::isNotEmpty)
            if (route != null && (distance != null || road != null || drawTurnGlyph != null)) {
                fill.color = edge
                canvas.drawRect(.321f*w, .061f*h, .322f*w, .136f*h, fill)
                val roadLeft = if (drawTurnGlyph == null) .343f*w else .400f*w
                drawTurnGlyph?.invoke(canvas, route, RectF(.343f*w, .061f*h, .392f*w, .136f*h), accent)
                write(canvas, text, listOfNotNull(distance, road).joinToString("  ·  "), roadLeft,
                    .118f*h, .053f*h, primary, .718f*w-roadLeft)
            }

            val eta = route?.arrivalEpochSeconds?.takeIf { it in 1..Long.MAX_VALUE/1000L }
                ?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it*1000L)) }
            if (eta != null) {
                fill.color = edge
                canvas.drawRect(.739f*w, .061f*h, .740f*w, .136f*h, fill)
                write(canvas, text, "ETA", .759f*w, .114f*h, .031f*h, muted, .047f*w)
                write(canvas, text, eta, .814f*w, .119f*h, .046f*h, primary, .130f*w)
            }
            canvas.restoreToCount(topSave)
            media(canvas, w, h, music, fill, text)
        } finally {
            canvas.restoreToCount(saved)
        }
    }

    private fun media(canvas: Canvas, w: Float, h: Float, music: ClusterMusicState.Snapshot,
                      fill: Paint, text: TextPaint) {
        val title = music.info.title?.let(::line)?.takeIf(String::isNotEmpty)
        val artist = music.info.artist?.let(::line)?.takeIf(String::isNotEmpty)
        val lead = title ?: artist ?: return
        val box = RectF(.04f*w, .577f*h, .324f*w, .763f*h)
        val clip = canvas.save()
        try {
            canvas.clipRect(box)
            capsule(canvas, box, .025f*h, secondaryPanel, fill)
            val art = RectF(box.left+.024f*h, box.top+.023f*h, box.left+.151f*h, box.top+.150f*h)
            val artClip = canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(art, .011f*h, .011f*h, Path.Direction.CW) })
            fill.color = panel
            canvas.drawRect(art, fill)
            val album = music.artwork?.takeUnless { it.isRecycled || it.width <= 0 || it.height <= 0 }
            if (album != null) {
                val scale = max(art.width()/album.width, art.height()/album.height)
                val halfWidth = album.width*scale/2f
                val halfHeight = album.height*scale/2f
                canvas.drawBitmap(album, null, RectF(art.centerX()-halfWidth, art.centerY()-halfHeight,
                    art.centerX()+halfWidth, art.centerY()+halfHeight), fill)
            } else {
                write(canvas, text, "♪", art.left+.035f*h, art.bottom-.027f*h, .072f*h, accent, art.width()-.042f*h)
            }
            canvas.restoreToCount(artClip)
            val left = art.right+.023f*h
            val right = box.right-.024f*h
            val hasArtist = title != null && artist != null
            write(canvas, text, lead, left, box.top+(if (hasArtist) .077f else .102f)*h,
                .050f*h, primary, right-left)
            if (hasArtist) write(canvas, text, artist.orEmpty(), left, box.top+.128f*h,
                .034f*h, muted, right-left)
            val duration = music.info.durationMillis?.takeIf { it > 0 }
            val elapsed = music.info.elapsedMillis?.takeIf { it >= 0 }
            if (duration != null && elapsed != null && right > left) {
                val fraction = (elapsed.toDouble()/duration).coerceIn(0.0, 1.0).toFloat()
                fill.color = edge
                val y = box.bottom-.023f*h
                canvas.drawRoundRect(left, y, right, y+.005f*h, .003f*h, .003f*h, fill)
                if (fraction > 0f) {
                    fill.color = accent
                    canvas.drawRoundRect(left, y, left+(right-left)*fraction, y+.005f*h, .003f*h, .003f*h, fill)
                }
            }
        } finally {
            canvas.restoreToCount(clip)
        }
    }

    private fun capsule(canvas: Canvas, rect: RectF, radius: Float, colour: Int, paint: Paint) {
        paint.color = colour
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private fun write(canvas: Canvas, paint: TextPaint, value: String, x: Float, y: Float,
                      size: Float, colour: Int, width: Float) {
        if (width <= 0f || value.isEmpty()) return
        paint.textSize = size
        paint.color = colour
        val bounded = TextUtils.ellipsize(value, paint, width, TextUtils.TruncateAt.END).toString()
        canvas.drawText(bounded, x, y, paint)
    }

    private fun line(value: String) = value.take(256).replace('\n', ' ').replace('\r', ' ').trim()

    private fun distanceLabel(metres: Int): String {
        if (metres < 1_000) return "$metres m"
        val km = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
        return "${km.format(metres/1_000.0)} km"
    }
}
