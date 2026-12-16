package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/** Neutral material layer only, in 960 × 360 artwork coordinates. */
internal class PlatinumHorizonMaterial {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val panel = Path().apply {
        moveTo(574f, 0f)
        cubicTo(564f, 7f, 554f, 22f, 554f, 51f)
        lineTo(554f, 301f)
        cubicTo(554f, 328f, 549f, 349f, 533f, 360f)
        lineTo(960f, 360f)
        lineTo(960f, 0f)
        close()
    }
    private val spine = Path(panel).apply {
        addRect(678f, 0f, 960f, 360f, Path.Direction.CW)
        fillType = Path.FillType.EVEN_ODD
    }
    private val edge = Path().apply {
        moveTo(574f, 0f)
        cubicTo(564f, 7f, 554f, 22f, 554f, 51f)
        lineTo(554f, 301f)
        cubicTo(554f, 328f, 549f, 349f, 533f, 360f)
    }
    private val navy = vertical(0xff192433, 0xff101724, 0xff0c1320)
    private val ink = vertical(0xff24282d, 0xff1a1d21, 0xff111419)
    private val anodised = vertical(0xff72797b, 0xffd4d6d3, 0xff727a7b)
    private val highlights = vertical(0xffeef0ed, 0xffaaaead, 0xffedf0ee)
    private val outerRail = LinearGradient(
        920f, 0f, 960f, 0f,
        intArrayOf(0xff30363a.toInt(), 0xffabb2b1.toInt(), 0xff687273.toInt()),
        floatArrayOf(0f, .24f, 1f), Shader.TileMode.CLAMP
    )

    fun draw(canvas: Canvas, width: Float, height: Float) {
        val saved = canvas.save()
        canvas.scale(width / PlatinumHorizonLayout.W, height / PlatinumHorizonLayout.H)
        fill(canvas, panel, navy)
        fill(canvas, spine, ink)
        stroke(canvas, edge, anodised, 9f)
        stroke(canvas, edge, highlights, 2f)
        paint.style = Paint.Style.FILL
        paint.shader = outerRail
        canvas.drawRect(920f, 0f, 960f, 360f, paint)
        paint.shader = null
        paint.color = 0xff171a1d.toInt()
        canvas.drawRect(912f, 0f, 921f, 360f, paint)
        paint.color = 0xff464b4f.toInt()
        canvas.drawRect(677f, 0f, 679f, 360f, paint)
        canvas.restoreToCount(saved)
    }

    private fun fill(canvas: Canvas, path: Path, material: Shader) {
        paint.style = Paint.Style.FILL
        paint.shader = material
        canvas.drawPath(path, paint)
    }

    private fun stroke(canvas: Canvas, path: Path, material: Shader, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.shader = material
        paint.strokeWidth = width
        canvas.drawPath(path, paint)
    }

    private fun vertical(top: Long, middle: Long, bottom: Long): Shader = LinearGradient(
        0f, 0f, 0f, 360f, intArrayOf(top.toInt(), middle.toInt(), bottom.toInt()),
        null, Shader.TileMode.CLAMP
    )
}
