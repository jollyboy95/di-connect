package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/** One Drive's traced silhouette, angled turn blade and purple optical fold. No live data. */
internal class OneDriveDashboard {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val mapRim = opening()
    private val surround = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(0f, 0f, WIDTH, HEIGHT, Path.Direction.CW)
        addPath(mapRim)
    }
    private val case = RectF(3f, 5f, 1083f, 309f)
    private val plane = LinearGradient(0f, 10f, 0f, HEIGHT,
        0xff101326.toInt(), 0xff0a0e1e.toInt(), Shader.TileMode.CLAMP)
    private val blade = Path().apply {
        moveTo(596f, 31f)
        lineTo(716f, 31f)
        quadTo(745f, 33f, 732f, 61f)
        lineTo(667f, 264f)
        quadTo(660f, 288f, 632f, 290f)
        lineTo(516f, 290f)
        quadTo(482f, 289f, 497f, 259f)
        lineTo(567f, 54f)
        quadTo(574f, 31f, 596f, 31f)
        close()
    }
    private val satin = LinearGradient(554f, 48f, 673f, 280f,
        intArrayOf(0xff322f59.toInt(), 0xff191d36.toInt(), 0xff111729.toInt()),
        floatArrayOf(0f, .57f, 1f), Shader.TileMode.CLAMP)
    private val wing = Path().apply {
        moveTo(792f, 20f)
        lineTo(1018f, 20f)
        cubicTo(1056f, 21f, 1071f, 36f, 1071f, 72f)
        lineTo(1071f, 196f)
        lineTo(755f, 196f)
        cubicTo(703f, 196f, 711f, 263f, 668f, 288f)
        quadTo(655f, 296f, 638f, 293f)
        cubicTo(668f, 273f, 680f, 219f, 695f, 177f)
        lineTo(745f, 52f)
        quadTo(762f, 20f, 792f, 20f)
        close()
    }
    private val violet = RadialGradient(775f, 45f, 334f,
        intArrayOf(0xffb392ed.toInt(), 0xff9164ce.toInt(), 0xff453678.toInt(), 0xff201839.toInt()),
        floatArrayOf(0f, .18f, .52f, 1f), Shader.TileMode.CLAMP)
    private val glossyAccent = Path().apply {
        moveTo(907f, 196f)
        cubicTo(975f, 195f, 1013f, 133f, 1071f, 119f)
        lineTo(1071f, 196f)
        close()
    }
    private val violetAccent = LinearGradient(947f, 133f, 1063f, 196f,
        0x66af7bef, 0x16132b5e, Shader.TileMode.CLAMP)
    private val bladeEdge = LinearGradient(558f, 28f, 686f, 275f,
        0xff8781b9.toInt(), 0xff514968.toInt(), Shader.TileMode.CLAMP)
    private val wingEdge = LinearGradient(808f, 30f, 692f, 291f,
        0xffd6b4fa.toInt(), 0xff514080.toInt(), Shader.TileMode.CLAMP)

    fun draw(canvas: Canvas, overlay: ArtworkThemeOverlay) {
        fill.shader = plane
        canvas.drawPath(surround, fill)
        fill.shader = satin
        canvas.drawPath(blade, fill)
        line.shader = bladeEdge
        line.strokeWidth = 1.15f
        canvas.drawPath(blade, line)
        fill.shader = violet
        canvas.drawPath(wing, fill)
        fill.shader = violetAccent
        canvas.drawPath(glossyAccent, fill)
        fill.shader = null
        line.shader = wingEdge
        line.strokeWidth = if (overlay.available) .9f else 1.7f
        canvas.drawPath(wing, line)
        line.shader = null
        line.color = 0xff3d4162.toInt()
        line.strokeWidth = .8f
        canvas.drawPath(mapRim, line)
        canvas.drawRoundRect(case, 53f, 53f, line)
        overlay.draw(canvas)
    }

    companion object {
        const val WIDTH = 1086f
        const val HEIGHT = 313f
        val STAGE = ArtworkThemeStage(WIDTH, HEIGHT)

        fun opening(): Path = Path().apply {
            moveTo(68f, 20f)
            lineTo(582f, 20f)
            cubicTo(565f, 29f, 567f, 43f, 560f, 62f)
            lineTo(489f, 269f)
            quadTo(483f, 284f, 514f, 295f)
            lineTo(66f, 295f)
            quadTo(16f, 292f, 16f, 244f)
            lineTo(16f, 72f)
            quadTo(16f, 23f, 68f, 20f)
            close()
        }

        fun clockChip(): RectF = RectF(28f, 25f, 133f, 60f)
    }
}
