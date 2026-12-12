package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.shilapi.xcertplay.host.R

/** Exact approved Night Shift artboard. The provider and fixed vehicle indicators own other layers. */
internal class NightShiftDashboard(context: Context) {
    data class Media(val title: String?, val artist: String?, val cover: Bitmap?)
    private val chrome = ArtworkThemeOverlay(context.resources, R.drawable.night_shift_reference_shell,
        RectF(0f, 0f, STAGE.width, STAGE.height))
    private val face = runCatching { ResourcesCompat.getFont(context, R.font.night_shift_sora) }
        .getOrNull() ?: Typeface.create("sans-serif", Typeface.NORMAL)
    // Sora's variable design is distinct from Junction's Manrope; request legible authored
    // weights explicitly. Old Android versions get a readable regular sans fallback.
    private val compatibleFace = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        face else Typeface.create("sans-serif",Typeface.NORMAL)
    private val label = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(171, 189, 203)
        strokeWidth = 1.3f
    }
    // No audio dummy in the idle artwork. With real metadata, the small right-panel
    // row stays below turn guidance and left of the observed factory circle.
    private val mediaBox = RectF(796f,208f,1002f,244f)
    private val mediaCover = RectF(802f,211f,832f,241f)
    private val mediaFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff131e27.toInt() }
    private val mediaImage = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val arrowBox = RectF(820f, 107f, 878f, 167f)

    fun draw(canvas: Canvas, width: Float, height: Float, speed: String, distance: String?,
        road: String?, hasArrow: Boolean, media: Media?, readouts: StandardClusterVehicleReadouts? = null,
        arrow: (RectF) -> Unit) {
        if (!chrome.available) return
        STAGE.draw(canvas, width, height, decorate = { chrome.draw(canvas) }, live = { _, _ ->
            // Telltales reported across the bottom left sit below these two lines.
            number(canvas, speed, 105f, 170f, 81f, 142f, Paint.Align.CENTER, metallic = true)
            secondary(canvas, "km/h", 105f, 200f, 21f, 90f, Paint.Align.CENTER)
            val hasText = distance != null || road != null
            if (hasArrow) {
                arrow(arrowBox)
                if (hasText) canvas.drawLine(888f, 105f, 888f, 178f, divider)
            }
            if (distance != null) number(canvas, distance, 906f, 142f, 46f, 148f)
            if (road != null) secondary(canvas, road, 906f, if (distance == null) 146f else 176f,
                22f, 148f)
            // Right-panel telemetry in the quiet band between live directions and music.
            readouts?.odometer?.let { secondary(canvas,it,810f,191f,12f,182f) }
            readouts?.fuel?.let { secondary(canvas,it,810f,203f,11f,75f) }
            readouts?.range?.let { secondary(canvas,it,893f,203f,11f,102f) }
            media?.let { real ->
                val title = real.title?.trim()?.takeIf { it.isNotEmpty() }
                val artist = real.artist?.trim()?.takeIf { it.isNotEmpty() }
                if (title != null || artist != null) {
                    canvas.drawRoundRect(mediaBox, 8f, 8f, mediaFill)
                    val cover = real.cover?.takeUnless { it.isRecycled }
                    if (cover != null) canvas.drawBitmap(cover, null, mediaCover, mediaImage)
                    val left = if (cover != null) 841f else 805f
                    val room = mediaBox.right - left - 7f
                    secondary(canvas, title ?: requireNotNull(artist), left,
                        if (title != null && artist != null) 222f else 232f, 14f, room)
                    if (title != null && artist != null) secondary(canvas, artist, left, 237f, 11f, room)
                }
            }
        })
    }

    private fun number(canvas: Canvas, value: String, x: Float, baseline: Float, size: Float,
        width: Float, align: Paint.Align = Paint.Align.LEFT, metallic: Boolean = false) {
        label.typeface = compatibleFace
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) label.setFontVariationSettings("'wght' 500")
        label.fontFeatureSettings = "'tnum'"
        label.textSize = size
        label.textAlign = align
        label.color = Color.rgb(245, 249, 253)
        val fit = width / label.measureText(value).coerceAtLeast(1f)
        if (fit < 1f) label.textSize = size * fit
        if (metallic) label.shader = LinearGradient(0f, baseline + label.ascent(), 0f, baseline,
            0xfff4f7fa.toInt(), 0xff9fadba.toInt(), Shader.TileMode.CLAMP)
        canvas.drawText(value, x, baseline, label)
        label.shader = null
        label.fontFeatureSettings = null
    }

    private fun secondary(canvas: Canvas, value: String, x: Float, baseline: Float, size: Float,
        width: Float, align: Paint.Align = Paint.Align.LEFT) {
        label.typeface = compatibleFace
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) label.setFontVariationSettings("'wght' 400")
        label.textSize = size
        label.textAlign = align
        label.color = Color.rgb(214, 225, 236)
        val fitted = fittedNightShiftString(value, label, width, size)
        canvas.drawText(fitted, x, baseline, label)
    }

    companion object {
        internal fun fittedNightShiftString(value: String, paint: TextPaint, width: Float, size: Float): String {
            // Common road labels should fit the authored slot before falling back to an ellipsis.
            paint.textSize = size * (width / paint.measureText(value).coerceAtLeast(1f)).coerceIn(.80f,1f)
            return TextUtils.ellipsize(value, paint, width, TextUtils.TruncateAt.END).toString()
        }

        val STAGE = ArtworkThemeStage(1086f, 276f)
    }
}
