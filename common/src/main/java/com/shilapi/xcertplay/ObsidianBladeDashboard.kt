package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.shilapi.xcertplay.host.R

/** Exact Obsidian Blade artboard, with independent steering-side OEM indicators above it. */
internal class ObsidianBladeDashboard(context: Context) {
    private val chrome = ArtworkThemeOverlay(context.resources,R.drawable.obsidian_blade_reference_shell,
        RectF(0f,0f,STAGE.width,STAGE.height))
    private val numberTypeface = runCatching {
        ResourcesCompat.getFont(context,R.font.obsidian_barlow_medium_italic)
    }.getOrNull() ?: Typeface.create("sans-serif-condensed",Typeface.ITALIC)
    private val labelTypeface = runCatching {
        ResourcesCompat.getFont(context,R.font.obsidian_barlow_regular)
    }.getOrNull() ?: Typeface.create("sans-serif",Typeface.NORMAL)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val visibleInk = Rect()
    private val directionPath = Path().apply {
        moveTo(9f,55f)
        lineTo(47f,24f)
        lineTo(434f,24f)
        lineTo(408f,62f)
        lineTo(9f,75f)
        close()
    }
    private val wash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(33f,22f,379f,75f,
            intArrayOf(0xfa090a0c.toInt(),0xd90a0b0e.toInt(),0x000a0b0e),
            floatArrayOf(0f,.76f,1f),Shader.TileMode.CLAMP)
    }
    private val arrowBox = RectF(55f,29f,90f,62f)
    private val foreground = Color.rgb(248,246,244)
    private val subtext = Color.rgb(226,223,219)

    fun draw(canvas: Canvas, width: Float, height: Float, speed: String, distance: String?,
        road: String?, hasArrow: Boolean, readings: StandardClusterVehicleReadouts? = null, arrow: (RectF) -> Unit) {
        if (!chrome.available) return
        STAGE.draw(canvas,width,height,decorate = { chrome.draw(canvas) },live = { _, _ ->
            if (hasArrow || distance != null || road != null) {
                canvas.drawPath(directionPath,wash)
                if (hasArrow) arrow(arrowBox)
                if (distance != null) label(canvas,distance,104f,49f,22f,65f,Paint.Align.LEFT,foreground)
                if (road != null) {
                    val x=if (distance == null) 104f else 173f
                    label(canvas,road,x,49f,17f,372f-x,Paint.Align.LEFT,foreground)
                }
            }
            // Roadbook's in-car photo places fixed icons across the original top of the speed bay.
            // Use the first safe strip below them; the authored red edge and chrome stay put.
            text.typeface = numberTypeface
            text.textSize = 86f
            text.textAlign = Paint.Align.CENTER
            text.color = foreground
            text.fontFeatureSettings = "'tnum'"
            text.getTextBounds(speed,0,speed.length,visibleInk)
            val v = minOf(1f,157f / text.measureText(speed).coerceAtLeast(1f),
                54f / visibleInk.height().coerceAtLeast(1))
            text.textSize *= v
            val saved=canvas.save()
            try {
                canvas.clipRect(811f,117f,1002f,177f)
                canvas.drawText(speed,903f,173f,text)
            } finally {
                canvas.restoreToCount(saved)
            }
            text.fontFeatureSettings = null
            label(canvas,"km/h",889f,196f,20f,71f,Paint.Align.CENTER,subtext)
            readings?.odometer?.let { vehicleLabel(canvas,it,893f,219f) }
            readings?.fuel?.let { vehicleLabel(canvas,it,893f,236f) }
            readings?.range?.let { vehicleLabel(canvas,it,893f,253f) }
            // The lower red blade is decorative. Gear and READY remain true OEM overlays.
        })
    }

    private fun vehicleLabel(canvas: Canvas, value: String, x: Float, baseline: Float) {
        text.typeface = labelTypeface
        text.textSize = 14f
        text.textAlign = Paint.Align.CENTER
        text.color = subtext
        text.textSize *= (124f / text.measureText(value).coerceAtLeast(1f)).coerceAtMost(1f)
        canvas.drawText(value,x,baseline,text)
    }

    private fun label(canvas: Canvas,value: String,x: Float,y: Float,size: Float,width: Float,
        align: Paint.Align, colour: Int) {
        text.typeface = labelTypeface
        text.textAlign = align
        text.textSize = size
        text.color = colour
        val clipped = TextUtils.ellipsize(value,text,width,TextUtils.TruncateAt.END).toString()
        canvas.drawText(clipped,x,y,text)
    }

    companion object { val STAGE = ArtworkThemeStage(1024f,299f) }
}
