package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

/** The approved full-height truss and lower swept media dock, without any vehicle readings. */
internal class ForgedArtworkDashboard {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val mapRim = opening()
    private val shell = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(0f, 0f, WIDTH, HEIGHT, Path.Direction.CW)
        addPath(mapRim)
    }
    private val bezel = RectF(3f,4f,1021f,338f)
    private val dark = LinearGradient(0f,0f,0f,HEIGHT,
        intArrayOf(0xff222525.toInt(),0xff0a0c0d.toInt(),0xff080a0a.toInt()),
        floatArrayOf(0f,.39f,1f),Shader.TileMode.CLAMP)
    private val darkSteel = LinearGradient(0f,31f,233f,307f,
        intArrayOf(0xff343636.toInt(),0xff121313.toInt(),0xff383a3a.toInt(),0xff181a1b.toInt()),
        floatArrayOf(0f,.30f,.72f,1f),Shader.TileMode.CLAMP)
    private val steel = LinearGradient(40f,5f,244f,317f,
        intArrayOf(0xff2c2e2f.toInt(),0xff797a7b.toInt(),0xff343637.toInt(),0xff212223.toInt()),
        floatArrayOf(0f,.30f,.48f,1f),Shader.TileMode.CLAMP)
    private val panel = Path().apply {
        moveTo(48f,4f); lineTo(250f,4f)
        quadTo(260f,5f,255f,28f)
        cubicTo(244f,139f,221f,236f,191f,308f)
        quadTo(180f,338f,156f,338f)
        lineTo(40f,338f)
        quadTo(6f,336f,5f,299f)
        lineTo(5f,58f)
        quadTo(6f,5f,48f,4f)
        close()
    }
    private val recess = Path().apply {
        moveTo(58f,28f); lineTo(197f,28f)
        quadTo(226f,28f,217f,66f)
        cubicTo(211f,147f,202f,206f,184f,258f)
        quadTo(178f,285f,150f,292f)
        lineTo(56f,312f)
        quadTo(22f,315f,22f,273f)
        lineTo(22f,79f)
        quadTo(25f,31f,58f,28f)
        close()
    }
    private val dock = Path().apply {
        moveTo(652f,338f)
        lineTo(692f,266f)
        quadTo(704f,247f,720f,246f)
        lineTo(1011f,246f)
        lineTo(1010f,307f)
        quadTo(1010f,333f,997f,336f)
        close()
    }
    private val media = LinearGradient(0f,246f,0f,338f,
        0xff242829.toInt(),0xff101213.toInt(),Shader.TileMode.CLAMP)

    fun draw(canvas: Canvas, artwork: ArtworkThemeOverlay) {
        fill.shader = dark
        canvas.drawPath(shell,fill)
        val saved = canvas.save()
        canvas.clipPath(shell)
        fill.shader = steel
        canvas.drawPath(panel,fill)
        fill.shader = darkSteel
        canvas.drawPath(recess,fill)
        fill.shader = null
        line.shader = null
        line.strokeWidth = 1f
        line.color = 0x1c979797
        val brush = canvas.save()
        canvas.clipPath(recess)
        for (x in 25..219 step 3) canvas.drawLine(x.toFloat(),34f,x+6f,310f,line)
        canvas.restoreToCount(brush)
        fill.shader = media
        canvas.drawPath(dock,fill)
        fill.shader = null
        line.strokeWidth = if (artwork.available) .8f else 1.5f
        line.color = 0xff6f7070.toInt()
        canvas.drawPath(panel,line)
        canvas.drawPath(dock,line)
        artwork.draw(canvas)
        canvas.restoreToCount(saved)
        line.strokeWidth = .9f
        line.color = 0xff787777.toInt()
        canvas.drawPath(mapRim,line)
        canvas.drawRoundRect(bezel,34f,34f,line)
    }

    companion object {
        const val WIDTH = 1024f
        const val HEIGHT = 342f
        val STAGE = ArtworkThemeStage(WIDTH,HEIGHT)
        fun opening(): Path = Path().apply {
            moveTo(251f,47f)
            lineTo(980f,47f)
            quadTo(1008f,47f,1008f,71f)
            lineTo(1008f,246f)
            lineTo(720f,246f)
            quadTo(700f,246f,690f,264f)
            lineTo(677f,285f)
            lineTo(187f,285f)
            cubicTo(218f,222f,239f,128f,251f,47f)
            close()
        }
    }
}
