package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.andrerinas.openheadunit.DiConnectViews
import kotlin.math.min

/**
 * A small decorative recess outside the photographed rectangular projection aperture.
 * This is not map content: no pixels are sampled, extended or drawn inside the map.
 * Draw behind the existing materials/readouts. The backdrop remains neutral for either
 * provider; actual map day/night seams still require a parked vehicle check.
 */
internal class MapApertureRecess {
    private val left = Shoulder()
    private val right = Shoulder()
    private var previous: DiConnectViews.MapWindow.Pixels? = null
    private var previousWidth = 0
    private var previousHeight = 0
    private var previousNoir = false

    fun draw(canvas: Canvas, width: Int, height: Int, window: DiConnectViews.MapWindow, noir: Boolean) {
        if (width <= 0 || height <= 0) return
        val pixels = window.pixels(width,height)
        if (pixels != previous || width != previousWidth || height != previousHeight || noir != previousNoir) {
            previous = pixels
            previousWidth = width
            previousHeight = height
            previousNoir = noir
            val top = pixels.top.toFloat()
            val bottom = pixels.bottom.toFloat()
            left.configure(pixels.left.toFloat(),top,bottom,if (noir) -min(35f*width/960f,pixels.left.toFloat()) else 0f)
            right.configure(pixels.right.toFloat(),top,bottom,min(50f*width/960f,(width-pixels.right).toFloat()))
        }
        left.draw(canvas)
        right.draw(canvas)
    }

    private class Shoulder {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val shape = Path()
        private var visible = false
        private var left = 0
        private var right = 0
        private var top = 0
        private var bottom = 0

        fun configure(edge: Float, y0: Float, y1: Float, side: Float) {
            visible = side != 0f && y1 > y0
            if (!visible) return
            val tip = edge + side
            val easing = min((y1-y0)*.12f,kotlin.math.abs(side)*.8f)
            left = minOf(edge,tip).toInt()
            right = kotlin.math.ceil(maxOf(edge,tip)).toInt()
            top = y0.toInt()
            bottom = y1.toInt()
            shape.rewind()
            shape.moveTo(edge,y0)
            shape.cubicTo(edge+side*.50f,y0,tip,y0+easing*.55f,tip,y0+easing)
            shape.lineTo(tip,y1-easing)
            shape.cubicTo(tip,y1-easing*.55f,edge+side*.50f,y1,edge,y1)
            shape.close()
            fill.shader = LinearGradient(edge,0f,tip,0f,
                intArrayOf(0xde181f25.toInt(),0x6d181f25,0x00181f25),
                floatArrayOf(0f,.47f,1f),Shader.TileMode.CLAMP)
        }

        fun draw(canvas: Canvas) {
            if (!visible) return
            val save = canvas.save()
            // Integer rectangle clipping prevents even antialiasing spilling into the map.
            canvas.clipRect(left,top,right,bottom)
            canvas.drawPath(shape,fill)
            canvas.restoreToCount(save)
        }
    }
}
