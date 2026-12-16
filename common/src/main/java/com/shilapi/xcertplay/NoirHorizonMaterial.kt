package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.Matrix
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Region
import android.graphics.PorterDuff
import android.graphics.Shader

/** Restrained black material, with small generic enamel inlays, not brand motifs. */
internal class NoirHorizonMaterial(calfskin: Bitmap? = null) {
    enum class Finish { RESTRAINED, CHROMATIC }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val leftEdge = Path().apply {
        moveTo(0f, 63f)
        cubicTo(82f, 57f, 148f, 60f, 176f, 115f)
        cubicTo(216f, 190f, 168f, 226f, 170f, 277f)
        cubicTo(171f, 317f, 196f, 346f, 242f, 360f)
    }
    private val rightEdge = Path().apply {
        moveTo(960f, 39f)
        cubicTo(792f, 57f, 750f, 57f, 725f, 135f)
        cubicTo(686f, 220f, 705f, 328f, 598f, 360f)
    }
    private val leftPanel = Path(leftEdge).apply { lineTo(0f, 360f); close() }
    private val rightPanel = Path(rightEdge).apply { lineTo(960f, 360f); close() }
    private val leather = LinearGradient(
        0f, 58f, 0f, 360f, intArrayOf(0xff272a2d.toInt(), 0xff171b1f.toInt(), 0xff0b0f13.toInt()),
        null, Shader.TileMode.CLAMP
    )
    private val leatherPhoto = calfskin?.let { image ->
        val tile = BitmapShader(image, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
            setLocalMatrix(Matrix().apply { setScale(.72f, .72f) })
        }
        ComposeShader(leather, tile, PorterDuff.Mode.SRC_OVER)
    }
    private val edging = LinearGradient(
        0f, 40f, 0f, 360f, intArrayOf(0xff858381.toInt(), 0xff383737.toInt(), 0xff191c20.toInt()),
        null, Shader.TileMode.CLAMP
    )
    private val stitches = DashPathEffect(floatArrayOf(2.5f, 2.7f), 1f)
    private val inlays = listOf(
        Triple(148f, 102f, 0xff319593.toInt()), Triple(165f, 126f, 0xffa74753.toInt()),
        Triple(771f, 86f, 0xff795b96.toInt()), Triple(748f, 108f, 0xff648354.toInt()),
        Triple(736f, 129f, 0xff466b91.toInt())
    )

    private val threadColours = intArrayOf(
        0xff53a9b5.toInt(), 0xff6daf78.toInt(), 0xffc5a257.toInt(),
        0xffba7057.toInt(), 0xffb5698c.toInt(), 0xff977bbb.toInt()
    )
    private val threadSegments = Path()
    private val ribbonMeasure = PathMeasure()
    private val extraInlays = listOf(
        Triple(119f, 86f, 3.5f), Triple(157f, 118f, 2.5f),
        Triple(171f, 143f, 3f), Triple(174f, 165f, 2.5f),
        Triple(170f, 190f, 3f), Triple(164f, 212f, 2.5f),
        Triple(155f, 236f, 3f), Triple(155f, 260f, 2.5f),
        Triple(155f, 282f, 3f), Triple(166f, 310f, 2.5f),
        Triple(727f, 139f, 2.5f), Triple(722f, 157f, 3f),
        Triple(714f, 184f, 2.5f), Triple(707f, 208f, 3f),
        Triple(701f, 232f, 2.5f), Triple(696f, 261f, 3f),
        Triple(684f, 284f, 2.5f), Triple(673f, 308f, 3f),
        Triple(896f, 89f, 6f), Triple(869f, 115f, 5f)
    )

    fun draw(canvas: Canvas, width: Float, height: Float, finish: Finish = Finish.RESTRAINED) {
        val save = canvas.save()
        canvas.scale(width / 960f, height / 360f)
        paint.style = Paint.Style.FILL
        paint.shader = leather
        if (leatherPhoto == null) {
            drawPanels(canvas)
        } else {
            val projectionPass = canvas.save()
            with(NoirHorizonLayout.map) { canvas.clipRect(left, top, right, bottom) }
            drawPanels(canvas)
            canvas.restoreToCount(projectionPass)
            val photoPass = canvas.save()
            clipProjection(canvas)
            paint.shader = leatherPhoto
            paint.isFilterBitmap = true
            drawPanels(canvas)
            paint.isFilterBitmap = false
            canvas.restoreToCount(photoPass)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3.5f
        paint.shader = edging
        canvas.drawPath(leftEdge, paint)
        canvas.drawPath(rightEdge, paint)
        paint.shader = null
        paint.color = 0xff66676a.toInt()
        paint.strokeWidth = 1f
        paint.pathEffect = stitches
        val seam = canvas.save()
        canvas.translate(3.5f, 1f)
        canvas.drawPath(rightEdge, paint)
        canvas.restoreToCount(seam)
        paint.pathEffect = null
        paint.style = Paint.Style.FILL
        for ((x, y, colour) in inlays) {
            paint.color = 0xff101519.toInt()
            canvas.drawRoundRect(x - 3.5f, y - 2.5f, x + 3.5f, y + 2.5f, 2f, 2f, paint)
            paint.color = colour
            canvas.drawRoundRect(x - 2.5f, y - 1.3f, x + 2.5f, y + 1.3f, 1f, 1f, paint)
        }
        if (finish == Finish.CHROMATIC) {
            val decorationSave = canvas.save()
            clipProjection(canvas)
            drawThread(canvas, leftPanel, leftEdge, -2.2f)
            drawThread(canvas, rightPanel, rightEdge, 2.2f)
            paint.style = Paint.Style.FILL
            for ((index, point) in extraInlays.withIndex()) {
                val (x, y, radius) = point
                paint.color = 0xff0d1115.toInt()
                canvas.drawRoundRect(x - radius - 1f, y - 2.6f, x + radius + 1f, y + 2.6f, 2.6f, 2.6f, paint)
                paint.color = threadColours[index % threadColours.size]
                canvas.drawRoundRect(x - radius, y - 1.4f, x + radius, y + 1.4f, 1.4f, 1.4f, paint)
            }
            canvas.restoreToCount(decorationSave)
        }
        canvas.restoreToCount(save)
    }

    private fun drawPanels(canvas: Canvas) {
        canvas.drawPath(leftPanel, paint)
        canvas.drawPath(rightPanel, paint)
    }

    @Suppress("DEPRECATION") // DIFFERENCE is supported on minSdk 24.
    private fun clipProjection(canvas: Canvas) = with(NoirHorizonLayout.map) {
        canvas.clipRect(left, top, right, bottom, Region.Op.DIFFERENCE)
    }

    private fun drawThread(canvas: Canvas, backing: Path, edge: Path, shift: Float) {
        val save = canvas.save()
        canvas.clipPath(backing)
        canvas.translate(shift, 3f)
        ribbonMeasure.setPath(edge, false)
        val end = ribbonMeasure.length
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.15f
        paint.strokeCap = Paint.Cap.ROUND
        for (colour in threadColours.indices) {
            threadSegments.rewind()
            var start = colour * 5f
            while (start < end) {
                ribbonMeasure.getSegment(start, minOf(start + 2.8f, end), threadSegments, true)
                start += 5f * threadColours.size
            }
            paint.color = threadColours[colour]
            canvas.drawPath(threadSegments, paint)
        }
        paint.strokeCap = Paint.Cap.BUTT
        canvas.restoreToCount(save)
    }
}
