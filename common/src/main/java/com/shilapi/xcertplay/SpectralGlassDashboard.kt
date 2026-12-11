package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/** Stationary violet/blue optical frame traced from the approved Spectral Glass reference. */
internal class SpectralGlassDashboard {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rim = opening()
    private val surround = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(0f, 0f, WIDTH, HEIGHT, Path.Direction.CW)
        addPath(rim)
    }
    private val frame = Path().apply {
        moveTo(168f, 11f); lineTo(779f, 8f)
        cubicTo(959f, 7f, 1018f, 23f, 1018f, 88f)
        lineTo(1017f, 245f)
        cubicTo(1013f, 291f, 982f, 297f, 778f, 298f)
        lineTo(181f, 295f)
        cubicTo(61f, 295f, 7f, 281f, 6f, 246f)
        lineTo(6f, 92f)
        cubicTo(6f, 41f, 52f, 13f, 168f, 11f)
        close()
    }
    private val lens = Path().apply {
        moveTo(172f, 12f)
        cubicTo(112f, 16f, 30f, 101f, 23f, 205f)
        cubicTo(9f, 265f, 39f, 282f, 115f, 287f)
        cubicTo(237f, 305f, 279f, 242f, 296f, 155f)
        cubicTo(313f, 87f, 280f, 24f, 226f, 13f)
        close()
    }
    private val wing = Path().apply {
        moveTo(816f, 24f)
        cubicTo(945f, 14f, 1017f, 29f, 1018f, 100f)
        lineTo(1017f, 240f)
        quadTo(1007f, 275f, 952f, 279f)
        lineTo(726f, 289f)
        cubicTo(752f, 281f, 782f, 219f, 808f, 171f)
        cubicTo(844f, 123f, 841f, 142f, 778f, 139f)
        cubicTo(768f, 107f, 798f, 46f, 816f, 24f)
        close()
    }
    private val midnight = LinearGradient(0f,6f,0f,HEIGHT,
        0xff040616.toInt(),0xff0d0925.toInt(),Shader.TileMode.CLAMP)
    private val violetGlass = RadialGradient(164f,151f,166f,
        intArrayOf(0xff070713.toInt(),0xff100d22.toInt(),0xff27224d.toInt(),0xff44216e.toInt()),
        floatArrayOf(0f,.53f,.82f,1f),Shader.TileMode.CLAMP)
    private val blueWing = LinearGradient(794f,55f,985f,267f,
        intArrayOf(0xff09192f.toInt(),0xff080b1c.toInt(),0xff160a2d.toInt()),
        floatArrayOf(0f,.60f,1f),Shader.TileMode.CLAMP)
    private val spectral = LinearGradient(24f,205f,1012f,234f,
        intArrayOf(0xffad60f9.toInt(),0xff392786.toInt(),0xff3ca9fa.toInt(),0xff5540b0.toInt()),
        floatArrayOf(0f,.35f,.76f,1f),Shader.TileMode.CLAMP)

    fun draw(canvas: Canvas, imported: ArtworkThemeOverlay) {
        fill.shader = midnight
        canvas.drawPath(surround,fill)
        val saved = canvas.save()
        canvas.clipPath(surround)
        fill.shader = violetGlass
        canvas.drawPath(lens,fill)
        fill.shader = blueWing
        canvas.drawPath(wing,fill)
        fill.shader = null
        line.shader = spectral
        line.strokeWidth = if (imported.available) .8f else 1.8f
        canvas.drawPath(lens,line)
        canvas.drawPath(wing,line)
        canvas.restoreToCount(saved)
        line.strokeWidth = 1f
        canvas.drawPath(rim,line)
        canvas.drawPath(frame,line)
        line.shader = null
        imported.draw(canvas)
    }

    companion object {
        const val WIDTH = 1024f
        const val HEIGHT = 300f
        val STAGE = ArtworkThemeStage(WIDTH,HEIGHT)
        /** The decorative left lens and sweeping right wing sit above this provider-only opening. */
        fun opening(): Path = Path().apply {
            moveTo(226f,16f)
            cubicTo(395f,9f,623f,10f,822f,14f)
            cubicTo(810f,25f,791f,62f,780f,91f)
            cubicTo(771f,111f,764f,131f,783f,139f)
            quadTo(810f,143f,813f,149f)
            cubicTo(786f,173f,765f,228f,740f,256f)
            cubicTo(725f,275f,704f,278f,687f,278f)
            lineTo(215f,278f)
            cubicTo(255f,259f,279f,219f,290f,179f)
            cubicTo(317f,104f,300f,41f,226f,16f)
            close()
        }
    }
}
