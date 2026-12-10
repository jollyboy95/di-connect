package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.roundToInt

/** The live renderer and native geometry fixture use the same Forged speed instrument. */
internal object ForgedTouringInstrument {
    fun draw(canvas: Canvas, width: Int, height: Int, speedKph: Float?, rangeKm: Float?, powerKw: Float?, speedColour: Int = Color.rgb(247, 248, 238)) {
        if (width <= 0 || height <= 0) return
        val saved = canvas.save()
        canvas.scale(width / 1920f, height / 720f)
        // Whole-screen coordinates. Keep the real upper telltales and lower
        // READY/road-sign areas entirely open, not just the previous fixture boxes.
        canvas.clipRect(54f, 142f, 480f, 548f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val outer = Path().apply {
            moveTo(137f, 147f); lineTo(414f, 147f)
            quadTo(449f, 147f, 455f, 182f)
            cubicTo(438f, 270f, 435f, 417f, 478f, 514f)
            quadTo(479f, 541f, 444f, 541f); lineTo(112f, 541f)
            quadTo(80f, 541f, 73f, 504f)
            cubicTo(56f, 393f, 64f, 279f, 91f, 184f)
            quadTo(99f, 147f, 137f, 147f); close()
        }
        paint.shader = LinearGradient(62f, 200f, 470f, 448f,
            intArrayOf(0xff14191e.toInt(), 0xff586168.toInt(), 0xff20292d.toInt(),
                0xff39464b.toInt(), 0xff101619.toInt()),
            floatArrayOf(0f, .22f, .53f, .82f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(outer, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.2f
        paint.color = 0xff7a888e.toInt(); canvas.drawPath(outer, paint)
        paint.style = Paint.Style.FILL
        val well = Path().apply {
            moveTo(153f, 164f); lineTo(399f, 164f)
            quadTo(425f, 164f, 426f, 194f)
            cubicTo(409f, 294f, 405f, 417f, 446f, 508f)
            quadTo(446f, 523f, 418f, 523f); lineTo(131f, 523f)
            quadTo(112f, 523f, 107f, 497f)
            cubicTo(93f, 389f, 96f, 279f, 123f, 191f)
            quadTo(130f, 164f, 153f, 164f); close()
        }
        paint.color = 0xff090f12.toInt()
        canvas.drawPath(well, paint)
        val inside = canvas.save()
        canvas.clipPath(well)
        paint.shader = LinearGradient(133f, 169f, 309f, 516f,
            intArrayOf(0xff354145.toInt(), 0xff10181b.toInt(), 0xff273438.toInt()),
            floatArrayOf(0f, .48f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(100f, 165f, 450f, 525f, paint)
        paint.shader = null
        // Brushed surface and reflected shoulders are bounded by the well. The
        // numbers sit on the same curved dark surface, not a rectangular card.
        for (y in 173..520 step 3) {
            paint.color = if (y % 5 == 0) 0x16687576 else 0x16101719
            canvas.drawLine(104f, y.toFloat(), 444f, (y + 4).toFloat(), paint)
        }
        val lens = Path().apply {
            moveTo(220f, 248f); cubicTo(277f, 230f, 370f, 235f, 425f, 249f)
            lineTo(451f, 452f); cubicTo(367f, 440f, 283f, 437f, 208f, 457f)
            quadTo(226f, 355f, 220f, 248f); close()
        }
        paint.shader = LinearGradient(214f, 284f, 422f, 390f,
            intArrayOf(0xff263033.toInt(), 0xff0c1114.toInt(), 0xff151d21.toInt()),
            floatArrayOf(0f, .56f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(lens, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.8f
        paint.color = 0xff657378.toInt()
        canvas.drawPath(Path().apply {
            moveTo(220f, 248f); cubicTo(277f, 230f, 370f, 235f, 425f, 249f)
        }, paint)
        paint.color = 0xff0c1317.toInt()
        canvas.drawPath(Path().apply {
            moveTo(208f, 457f); cubicTo(283f, 437f, 367f, 440f, 451f, 452f)
        }, paint)
        paint.style = Paint.Style.FILL
        for (i in 0..15) {
            val y = 181f + 21f * i
            val length = if (i % 3 == 0) 61f else 34f
            val x = 134f + abs(i - 7) * 2.4f
            paint.color = if (i % 3 == 0) 0xff77878b.toInt() else 0xff505e63.toInt()
            canvas.drawLine(x, y, x + length, y + 1f, paint)
            paint.color = 0xff131c21.toInt()
            canvas.drawLine(x, y + 1f, x + length, y + 2f, paint)
        }
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        paint.color = speedColour
        val speed = speedKph?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.toString() ?: "—"
        paint.textSize = 106f
        val measured = paint.measureText(speed)
        if (measured > 173f) paint.textSize *= 173f / measured
        canvas.drawText(speed, 318f, 371f, paint)
        paint.textSize = 29f
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.color = 0xffbac8ca.toInt()
        canvas.drawText("km/h", 318f, 405f, paint)
        rangeKm?.takeIf { it.isFinite() && it in 0f..9999f }?.let { range ->
            paint.textSize = 24f
            canvas.drawText("${range.roundToInt()} km range", 312f, 466f, paint)
        }
        canvas.restoreToCount(inside)

        // The decorative tick marks are not a second speed scale.
        // Power lights only from a finite input; missing data leaves an unlit rail.
        val rail = Path().apply {
            moveTo(112f, 260f); quadTo(90f, 376f, 108f, 473f)
        }
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 10f; paint.color = 0xff151f20.toInt()
        canvas.drawPath(rail, paint)
        powerKw?.takeIf { it.isFinite() && it != 0f }?.let { power ->
            val active = canvas.save()
            val fill = (abs(power) / GwmAndroidAutoClusterView.BATTERY_FULL_SCALE_KW).coerceIn(0f, 1f)
            canvas.clipRect(79f, 477f - 223f * fill, 124f, 477f)
            paint.strokeWidth = 7f
            paint.color = if (power < 0) 0xff80ddc0.toInt() else 0xffa2ee79.toInt()
            canvas.drawPath(rail, paint)
            canvas.restoreToCount(active)
        }
        canvas.restoreToCount(saved)
    }

}
