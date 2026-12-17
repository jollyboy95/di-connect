package com.shilapi.xcertplay

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Build

/**
 * H7/B11 is the verified car in this cluster. Generic GWM detection and forced mode are
 * intentionally insufficient to infer a fuel-door side. No vehicle service or property writes.
 */
internal object H7FuelDoorSide {
    private val maker = Regex("(?:^|[^a-z0-9])(?:haval|gwm|great[ _-]?wall)(?=$|[^a-z0-9])",RegexOption.IGNORE_CASE)
    private val modelId = Regex("(?:^|[^a-z0-9])(?:h7|b11)(?=$|[^a-z0-9])",RegexOption.IGNORE_CASE)

    // Exact firmware identity from the read-only H7 head unit survey: B11 is not
    // a standalone token in this build. Do not generalise the suffix to other builds.
    private val surveyedBuild = Regex(
        "(?:^|[^a-z0-9])GW35OVBPU1G091203B11(?=$|[^a-z0-9])", RegexOption.IGNORE_CASE
    )

    fun leftForBuild(): Boolean = leftForIdentity(Build.MANUFACTURER,Build.BRAND,Build.MODEL,
        Build.DEVICE,Build.PRODUCT,Build.DISPLAY,Build.FINGERPRINT)

    internal fun leftForIdentity(vararg hints: String?): Boolean {
        val identity=hints.filterNotNull().joinToString(" ")
        return maker.containsMatchIn(identity) &&
            (modelId.containsMatchIn(identity) || surveyedBuild.containsMatchIn(identity))
    }
}

/** Geometry is placed next to the live fuel pump, not in an image or directional cue. */
internal class FuelDoorMarker {
    private val path=Path()
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xe416191a.toInt(); style=Paint.Style.STROKE; strokeWidth=.85f
        strokeJoin=Paint.Join.ROUND
    }

    fun drawLeftOfPump(canvas: Canvas,pumpLeft: Float,pumpCentreY: Float,size: Float,color: Int) {
        val baseX=pumpLeft-2f
        path.rewind()
        path.moveTo(baseX-size,pumpCentreY)
        path.lineTo(baseX,pumpCentreY-size*.66f)
        path.lineTo(baseX,pumpCentreY+size*.66f)
        path.close()
        canvas.drawPath(path,outline)
        fill.color=color
        canvas.drawPath(path,fill)
    }
}
