package com.shilapi.xcertplay

import android.content.res.Resources
import android.graphics.BitmapFactory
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

/** An authored transparent decorative asset. Decode once per theme view, not per frame. */
internal class ArtworkThemeOverlay(resources: Resources, drawable: Int, target: RectF) {
    private val bitmap = BitmapFactory.decodeResource(resources,drawable,
        BitmapFactory.Options().apply { inScaled = false })
    val available: Boolean get() = bitmap != null
    private val destination = RectF(target)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun draw(canvas: Canvas) {
        bitmap?.let { canvas.drawBitmap(it,null,destination,paint) }
    }
}
