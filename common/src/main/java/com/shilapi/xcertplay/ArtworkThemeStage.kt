package com.shilapi.xcertplay

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF

/**
 * Reference coordinate space for a theme, independent of the navigation provider.
 * The view beneath this stage owns the live map; the factory instrument layer sits above it.
 * Nothing in this stage can supply either a replacement map or a factory telltale.
 */
internal class ArtworkThemeStage(val width: Float, val height: Float) {
    fun transform(displayWidth: Float, displayHeight: Float): Matrix =
        Matrix().apply { setScale(displayWidth / width, displayHeight / height) }

    inline fun draw(canvas: Canvas, displayWidth: Float, displayHeight: Float,
        decorate: () -> Unit, live: (Float, Float) -> Unit) {
        val sx = displayWidth / width
        val sy = displayHeight / height
        val saved = canvas.save()
        try {
            canvas.scale(sx,sy)
            decorate()
            live(sx,sy)
        } finally {
            canvas.restoreToCount(saved)
        }
    }
}

/** The classic dials use one physical scale on both axes. Apply that to one authored
 * instrument, not its surrounding asymmetric trim or the provider map. */
internal inline fun Canvas.withUniformInstrumentScale(sx:Float,sy:Float,cx:Float,cy:Float,draw:()->Unit) {
    val unit=minOf(sx,sy)
    val save=save()
    try {
        scale(unit/sx,unit/sy,cx,cy)
        draw()
    } finally { restoreToCount(save) }
}

/** An authored transparent decorative asset. Decode once per theme view, not per frame. */
internal class ArtworkThemeOverlay(resources: Resources, drawable: Int, target: RectF,
    protectedPockets: List<RectF> = emptyList(), feather: Float = 0f) {
    private val bitmap = BitmapFactory.decodeResource(resources,drawable,
        BitmapFactory.Options().apply { inScaled = false })?.let { source ->
        if (protectedPockets.isEmpty()) source else {
            // Cache the matte once at source resolution, not on every vehicle update.
            // Every protected rectangle is completely clear; the surrounding trim
            // fades gently into the unchanged underlying provider rather than
            // showing a hard rectangular bite in the artwork.
            val masked=Bitmap.createBitmap(source.width,source.height,Bitmap.Config.ARGB_8888)
            val c=Canvas(masked)
            c.drawBitmap(source,0f,0f,null)
            source.recycle()
            c.scale(masked.width/target.width(),masked.height/target.height())
            c.translate(-target.left,-target.top)
            val erase=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.BLACK
                xfermode=PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            }
            fun gradient(rect:RectF,x0:Float,y0:Float,x1:Float,y1:Float) {
                erase.shader=LinearGradient(x0,y0,x1,y1,Color.BLACK,Color.TRANSPARENT,Shader.TileMode.CLAMP)
                c.drawRect(rect,erase)
            }
            protectedPockets.forEach { box ->
                erase.shader=null
                c.drawRect(box,erase)
                if (feather>0f) {
                    val f=feather
                    gradient(RectF(box.left-f,box.top,box.left,box.bottom),box.left,0f,box.left-f,0f)
                    gradient(RectF(box.right,box.top,box.right+f,box.bottom),box.right,0f,box.right+f,0f)
                    gradient(RectF(box.left,box.top-f,box.right,box.top),0f,box.top,0f,box.top-f)
                    gradient(RectF(box.left,box.bottom,box.right,box.bottom+f),0f,box.bottom,0f,box.bottom+f)
                    for ((x,y,corner) in listOf(
                        Triple(box.left,box.top,RectF(box.left-f,box.top-f,box.left,box.top)),
                        Triple(box.right,box.top,RectF(box.right,box.top-f,box.right+f,box.top)),
                        Triple(box.left,box.bottom,RectF(box.left-f,box.bottom,box.left,box.bottom+f)),
                        Triple(box.right,box.bottom,RectF(box.right,box.bottom,box.right+f,box.bottom+f)))) {
                        erase.shader=RadialGradient(x,y,f,Color.BLACK,Color.TRANSPARENT,Shader.TileMode.CLAMP)
                        c.drawRect(corner,erase)
                    }
                }
            }
            masked
        }
    }
    val available: Boolean get() = bitmap != null
    private val destination = RectF(target)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun draw(canvas: Canvas) {
        bitmap?.let { canvas.drawBitmap(it,null,destination,paint) }
    }
}
