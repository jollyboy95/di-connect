package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/** Approved Hyper Drive chrome in the original artwork's coordinate space, with the map cut out. */
internal class HyperDriveDashboard {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rim = opening()
    private val surround = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(0f, 0f, WIDTH, HEIGHT, Path.Direction.CW)
        addPath(rim)
    }
    private val border = RectF(3f, 5f, 1083f, 296f)
    private val turn = RectF(898f, 71f, 1065f, 188f)
    private val trip = RectF(898f, 189f, 1065f, 261f)
    private val dark = LinearGradient(0f, 4f, WIDTH, HEIGHT,
        intArrayOf(0xff050d13.toInt(), 0xff031b20.toInt(), 0xff030e13.toInt()),
        floatArrayOf(0f, .53f, 1f), Shader.TileMode.CLAMP)
    private val teal = RadialGradient(112f, 146f, 149f,
        intArrayOf(0xff083237.toInt(), 0xff052027.toInt(), 0xff020e16.toInt()),
        floatArrayOf(0f, .50f, 1f), Shader.TileMode.CLAMP)
    private val lens = Path().apply {
        moveTo(5f, 26f)
        lineTo(224f, 24f)
        quadTo(191f, 76f, 192f, 125f)
        quadTo(193f, 180f, 221f, 224f)
        quadTo(153f, 208f, 71f, 212f)
        quadTo(23f, 198f, 5f, 167f)
        close()
    }
    private val turnGlass = LinearGradient(0f, 71f, 0f, 188f,
        0xff0d3438.toInt(), 0xff06151a.toInt(), Shader.TileMode.CLAMP)
    private val tripGlass = LinearGradient(0f, 189f, 0f, 261f,
        0xff061c20.toInt(), 0xff031016.toInt(), Shader.TileMode.CLAMP)
    private val optic = LinearGradient(152f, 25f, 930f, 274f,
        intArrayOf(0xff2c7b82.toInt(), 0xff44d0c3.toInt(), 0xff235b65.toInt(), 0xff78d9ca.toInt()),
        floatArrayOf(0f, .35f, .79f, 1f), Shader.TileMode.CLAMP)

    fun draw(canvas: Canvas, reflections: ArtworkThemeOverlay) {
        fill.shader = dark
        canvas.drawPath(surround, fill)
        val save = canvas.save()
        canvas.clipPath(surround)
        fill.shader = teal
        canvas.drawPath(lens, fill)
        canvas.restoreToCount(save)
        fill.shader = turnGlass
        canvas.drawRoundRect(turn, 25f, 25f, fill)
        fill.shader = tripGlass
        canvas.drawRoundRect(trip, 23f, 23f, fill)
        fill.shader = null
        line.shader = optic
        line.strokeWidth = if (reflections.available) 1f else 1.5f
        canvas.drawPath(rim, line)
        canvas.drawRoundRect(turn, 25f, 25f, line)
        canvas.drawRoundRect(trip, 23f, 23f, line)
        line.shader = null
        line.color = 0xff548b9e.toInt()
        line.strokeWidth = .7f
        canvas.drawRoundRect(border, 55f, 55f, line)
        reflections.draw(canvas)
    }

    companion object {
        const val WIDTH = 1086f
        const val HEIGHT = 299f
        val STAGE = ArtworkThemeStage(WIDTH, HEIGHT)
        fun opening(): Path = Path().apply {
            moveTo(302f, 24f)
            lineTo(812f, 24f)
            cubicTo(879f, 24f, 897f, 58f, 894f, 113f)
            lineTo(892f, 177f)
            cubicTo(890f, 243f, 859f, 278f, 789f, 278f)
            lineTo(343f, 278f)
            cubicTo(288f, 278f, 259f, 250f, 229f, 198f)
            cubicTo(200f, 154f, 193f, 107f, 213f, 74f)
            cubicTo(229f, 45f, 254f, 24f, 302f, 24f)
            close()
        }
    }
}
