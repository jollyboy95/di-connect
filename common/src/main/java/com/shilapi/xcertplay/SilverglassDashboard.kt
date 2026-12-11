package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/** Static layer traced in the coordinate space of the approved Silverglass gallery panel. */
internal class SilverglassDashboard {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val surround = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(0f, 0f, WIDTH, HEIGHT, Path.Direction.CW)
        addPath(opening())
    }
    private val case = RectF(3f, 4f, 1083f, 311f)
    private val glass = Path().apply {
        // A single capacious convex lens, with the map-facing edge cut back into the upper glass.
        moveTo(310f, 20f)
        cubicTo(238f, 32f, 181f, 91f, 178f, 156f)
        cubicTo(169f, 220f, 217f, 282f, 295f, 302f)
        cubicTo(336f, 312f, 425f, 303f, 511f, 302f)
        cubicTo(442f, 280f, 393f, 235f, 376f, 190f)
        cubicTo(353f, 129f, 371f, 57f, 420f, 18f)
        close()
    }
    private val blackShell = LinearGradient(0f, 0f, 0f, HEIGHT,
        intArrayOf(0xff080e16.toInt(), 0xff050a12.toInt(), 0xff071c30.toInt()),
        floatArrayOf(0f, .64f, 1f), Shader.TileMode.CLAMP)
    private val blueGlass = RadialGradient(277f, 151f, 178f,
        intArrayOf(0xff080e19.toInt(), 0xff0e2036.toInt(), 0xff204866.toInt(), 0xff467ca5.toInt()),
        floatArrayOf(0f, .53f, .85f, 1f), Shader.TileMode.CLAMP)
    private val shimmer = LinearGradient(0f, 13f, 0f, 304f,
        intArrayOf(0xff8ebae4.toInt(), 0xff29496a.toInt(), 0xff87badb.toInt()),
        floatArrayOf(0f, .58f, 1f), Shader.TileMode.CLAMP)
    private val innerReflection = LinearGradient(360f, 105f, 460f, 195f,
        intArrayOf(0, 0x584c88bb, 0), floatArrayOf(0f, .53f, 1f), Shader.TileMode.CLAMP)
    private val mapRim = opening()

    fun draw(canvas: Canvas, reflection: ArtworkThemeOverlay) {
        fill.shader = blackShell
        canvas.drawPath(surround, fill)
        val saved = canvas.save()
        // Clip only the app's decoration, never the actual provider surface.
        canvas.clipPath(surround)
        fill.shader = blueGlass
        canvas.drawPath(glass, fill)
        fill.shader = innerReflection
        canvas.drawPath(glass, fill)
        fill.shader = null
        line.shader = shimmer
        line.strokeWidth = if (reflection.available) .85f else 1.7f
        canvas.drawPath(glass, line)
        canvas.restoreToCount(saved)
        line.strokeWidth = 1.4f
        canvas.drawPath(mapRim, line)
        line.strokeWidth = .9f
        canvas.drawRoundRect(case, 57f, 57f, line)
        line.shader = null
        reflection.draw(canvas)
    }

    companion object {
        const val WIDTH = 1086f
        const val HEIGHT = 315f
        val STAGE = ArtworkThemeStage(WIDTH, HEIGHT)

        /** Optical opening in front of the rectangular map; the rounded far edge and wider
         * lens sweep leave the centre/route and far lower-right map credit transparent. */
        fun opening(): Path = Path().apply {
            moveTo(419f, 19f)
            lineTo(1012f, 19f)
            cubicTo(1055f, 19f, 1072f, 40f, 1072f, 75f)
            lineTo(1072f, 243f)
            cubicTo(1072f, 277f, 1055f, 298f, 1014f, 298f)
            lineTo(512f, 298f)
            cubicTo(458f, 296f, 400f, 239f, 379f, 198f)
            cubicTo(348f, 135f, 364f, 59f, 419f, 19f)
            close()
        }

        // Keep the main gear and upper-right factory indicators distinct from the authored labels.
        // The lower trip capsule ends before the centred bottom-telltale region.
        fun turnCard(): RectF = RectF(430f, 56f, 726f, 122f)
        fun tripCard(): RectF = RectF(548f, 242f, 845f, 276f)
        fun temperatureBox(): RectF = RectF(959f, 24f, 1046f, 48f)
    }
}
