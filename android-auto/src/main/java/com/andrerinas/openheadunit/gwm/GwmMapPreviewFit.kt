package com.andrerinas.openheadunit.gwm

import com.andrerinas.openheadunit.DiConnectViews.MapWindow.Pixels

/** Fit the whole already-decoded map into the preview box without re-negotiation or route crop. */
internal object GwmMapPreviewFit {
    fun inside(sourceWidth: Int, sourceHeight: Int, box: Pixels): Pixels? {
        if (sourceWidth <= 0 || sourceHeight <= 0 || box.width <= 0 || box.height <= 0) return null
        val useWidth = box.width.toLong() * sourceHeight <= box.height.toLong() * sourceWidth
        val width = if (useWidth) box.width else (box.height.toLong() * sourceWidth / sourceHeight).toInt()
        val height = if (useWidth) (box.width.toLong() * sourceHeight / sourceWidth).toInt() else box.height
        if (width <= 0 || height <= 0) return null
        return Pixels(box.left + (box.width - width) / 2, box.top + (box.height - height) / 2, width, height)
    }
}
