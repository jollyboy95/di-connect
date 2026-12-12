package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

/** The original textured rally shell and tapered map cutout, with no simulated information. */
internal class RallyArtworkDashboard {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rim = opening()
    private val surround = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(0f,0f,WIDTH,HEIGHT,Path.Direction.CW)
        addPath(rim)
    }
    private val bezel = RectF(3f,4f,1021f,301f)
    private val side = Path().apply {
        moveTo(559f,299f)
        lineTo(701f,69f)
        quadTo(717f,42f,741f,42f)
        lineTo(998f,42f)
        quadTo(1017f,42f,1017f,64f)
        lineTo(1017f,270f)
        quadTo(1016f,296f,988f,299f)
        close()
    }
    private val matte = LinearGradient(0f,0f,WIDTH,HEIGHT,
        0xff131617.toInt(),0xff17130e.toInt(),Shader.TileMode.CLAMP)
    private val graphite = LinearGradient(644f,44f,988f,280f,
        intArrayOf(0xff21201b.toInt(),0xff0e1011.toInt(),0xff251f18.toInt()),
        floatArrayOf(0f,.53f,1f),Shader.TileMode.CLAMP)
    private val powerBay = Path().apply {
        moveTo(625f,245f); lineTo(640f,218f)
        quadTo(646f,210f,657f,210f)
        lineTo(980f,210f); lineTo(966f,237f)
        quadTo(961f,246f,951f,246f)
        close()
    }

    fun draw(canvas: Canvas, reflections: ArtworkThemeOverlay) {
        fill.shader = matte
        canvas.drawPath(surround,fill)
        val saved = canvas.save()
        canvas.clipPath(surround)
        fill.shader = graphite
        canvas.drawPath(side,fill)
        fill.shader = null
        val texture = canvas.save()
        canvas.clipPath(side)
        line.color = 0x16393629
        line.strokeWidth = .75f
        for (y in 50..300 step 3) canvas.drawLine(564f,y.toFloat(),1016f,y-3f,line)
        canvas.restoreToCount(texture)
        line.color = 0xffd9c7a8.toInt()
        line.strokeWidth = if (reflections.available) 1f else 1.7f
        canvas.drawPath(side,line)
        canvas.drawPath(powerBay,line)

        // The vertical slashes in the artwork are unlit decoration behind capable factory
        // statuses. Only the horizontally measured, separately labelled power bar lights.
        for (i in 0..5) {
            val left = 957f - i*10f
            val y = 55f + i*24f
            fill.color = if (i % 2 == 0) 0xff312316.toInt() else 0xff3b2a15.toInt()
            canvas.drawPath(Path().apply {
                moveTo(left,y); lineTo(left+42f,y)
                lineTo(left+34f,y+18f); lineTo(left-8f,y+18f); close()
            },fill)
        }
        reflections.draw(canvas)
        canvas.restoreToCount(saved)
        line.strokeWidth = 2f
        line.color = 0xffdbc9ae.toInt()
        canvas.drawPath(rim,line)
        line.strokeWidth = .8f
        line.color = 0xff65625a.toInt()
        canvas.drawRoundRect(bezel,32f,32f,line)
    }

    companion object {
        const val WIDTH = 1024f
        const val HEIGHT = 306f
        val STAGE = ArtworkThemeStage(WIDTH,HEIGHT)
        fun opening(): Path = Path().apply {
            moveTo(10f,54f); lineTo(642f,54f)
            quadTo(661f,54f,667f,65f)
            lineTo(565f,239f)
            quadTo(559f,250f,546f,250f)
            lineTo(10f,250f)
            close()
        }
    }
}
