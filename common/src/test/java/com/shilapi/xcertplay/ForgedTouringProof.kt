package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.andrerinas.openheadunit.DiConnectViews

/** Native, test-only instrument well from the approved Forged Touring concept. */
internal object ForgedTouringProof {
    /**
     * Compare the stock Centre Stage window with full-width, without changing the
     * projection. This must receive the window actually declared, not the UI's
     * desired window: selection may precede a natural reconnect.
     */
    fun drawMediaDock(
        canvas: Canvas,
        width: Int,
        height: Int,
        declaredWindow: DiConnectViews.MapWindow,
        music: ClusterMusicState.Snapshot,
        musicEnabled: Boolean,
    ) {
        val centre = ClusterTheme.CENTRE_MAP
        if (!musicEnabled || width <= 0 || height <= 0 ||
            declaredWindow != DiConnectViews.MapWindow(centre.first, centre.second)
        ) return
        val info = music.info
        val title = info.title?.takeIf(String::isNotBlank)
        val artist = info.artist?.takeIf(String::isNotBlank)
        if (title == null && artist == null) return
        val restored = canvas.save()
        canvas.scale(width / 1920f, height / 720f)
        // Only right of the declared map, below OEM warning slots, above the lower telltales.
        canvas.clipRect(1455f, 354f, 1898f, 544f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val surround = Path().apply {
            moveTo(1517f, 362f); lineTo(1886f, 362f)
            quadTo(1895f, 362f, 1895f, 375f); lineTo(1895f, 538f)
            lineTo(1459f, 538f); lineTo(1491f, 394f)
            quadTo(1497f, 369f, 1517f, 362f); close()
        }
        paint.shader = LinearGradient(1460f, 360f, 1900f, 533f, 0xff445050.toInt(),
            0xff1a2428.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPath(surround, paint)
        paint.shader = null
        canvas.clipPath(surround)
        paint.color = 0xff11191d.toInt()
        canvas.drawRoundRect(RectF(1503f, 378f, 1879f, 525f), 12f, 12f, paint)
        val artwork = music.artwork?.takeUnless { it.isRecycled }
        val textX = if (artwork != null) 1632f else 1526f
        if (artwork != null) {
            val side = minOf(artwork.height, artwork.width)
            val x = (artwork.width - side) / 2
            val y = (artwork.height - side) / 2
            canvas.drawBitmap(artwork, Rect(x,y,x+side,y+side), RectF(1526f,400f,1613f,487f), paint)
        }
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = 28f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            color = 0xffeef4f2.toInt()
        }
        val available = 1864f - textX
        canvas.drawText(TextUtils.ellipsize(title ?: artist.orEmpty(), text, available,
            TextUtils.TruncateAt.END).toString(), textX, 434f, text)
        if (title != null && artist != null) {
            text.color = 0xffa9bcbf.toInt()
            text.textSize = 23f
            canvas.drawText(TextUtils.ellipsize(artist,text,available,TextUtils.TruncateAt.END).toString(),
                textX,466f,text)
        }
        val duration = info.durationMillis?.takeIf { it > 0L }
        val elapsed = info.elapsedMillis?.takeIf { it >= 0L }
        if (duration != null && elapsed != null) {
            val played = (elapsed.toDouble() / duration).coerceIn(0.0, 1.0).toFloat()
            paint.strokeWidth = 4f
            paint.color = 0xff55676a.toInt()
            canvas.drawLine(textX, 496f, 1864f, 496f, paint)
            if (played > 0f) {
                paint.color = 0xff9cd6b3.toInt()
                canvas.drawLine(textX, 496f, textX + played * available, 496f, paint)
            }
        }
        canvas.restoreToCount(restored)
    }

}
