package com.shilapi.xcertplay

import android.graphics.Path
import com.andrerinas.openheadunit.DiConnectViews

/** Authored optical cutout over a rectangular provider surface. */
internal object JunctionLensArtboard {
    fun mapOpening(window: DiConnectViews.MapWindow, width: Int, height: Int): Path {
        val bounds = window.pixels(width, height)
        val top = bounds.top.toFloat()
        val bottom = bounds.bottom.toFloat()
        fun y(fraction: Float) = top + fraction * bounds.height
        fun x(fraction: Float) = fraction * width
        return Path().apply {
            moveTo(x(.171f), top)
            lineTo(x(.808f), top)
            cubicTo(x(.775f), y(.23f), x(.741f), y(.46f), x(.717f), y(.65f))
            cubicTo(x(.697f), y(.80f), x(.691f), y(.865f), x(.675f), bottom)
            lineTo(x(.165f), bottom)
            cubicTo(x(.179f), y(.874f), x(.222f), y(.648f), x(.221f), y(.507f))
            cubicTo(x(.220f), y(.324f), x(.184f), y(.144f), x(.171f), top)
            close()
        }
    }
}
