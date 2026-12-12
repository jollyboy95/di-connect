package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import androidx.core.content.res.ResourcesCompat
import com.shilapi.xcertplay.host.R
import java.util.Date

/** Dark Material Motion: exact source material, a live map underneath, and independent readings. */
internal class DarkMaterialDashboard(private val context: Context) {
    data class Media(val title: String?, val artist: String?, val artwork: Bitmap?, val progress: Float?)

    private val chrome = ArtworkThemeOverlay(context.resources,R.drawable.dark_material_reference_shell,
        RectF(0f,0f,STAGE.width,STAGE.height))
    private val face = runCatching { ResourcesCompat.getFont(context,R.font.dark_material_figtree) }
        .getOrNull() ?: Typeface.create("sans-serif",Typeface.NORMAL)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = .7f
    }
    private val mediaPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val clockRect = RectF(40f,26f,121f,62f)
    private val mediaRect = RectF(31f,151f,297f,215f)
    private val cover = RectF(46f,160f,98f,208f)
    private val coverClip = Path().apply { addRoundRect(cover,9f,9f,Path.Direction.CW) }
    private val coverDestination = RectF()
    private val arrowRect = RectF(788f,140f,828f,183f)
    private val iris = Color.rgb(232,242,232)
    private val secondary = Color.rgb(207,226,214)
    private val gold = Color.rgb(255,233,163)
    private val clockGradient = LinearGradient(40f,26f,121f,62f,
        0xed304b3c.toInt(),0xf021362e.toInt(),Shader.TileMode.CLAMP)
    private val mediaGradient = LinearGradient(32f,152f,295f,215f,
        0xff273631.toInt(),0xff131b1b.toInt(),Shader.TileMode.CLAMP)
    private var clockAtMinute = Long.MIN_VALUE
    private var clockText = ""

    fun draw(canvas: Canvas, width: Float, height: Float, speed: String, distance: String?,
        road: String?, hasArrow: Boolean, eta: String?, etaLabel: String, trip: String, media: Media?,
        readings: StandardClusterVehicleReadouts? = null, arrow: (RectF) -> Unit) {
        if (!chrome.available) return
        STAGE.draw(canvas,width,height,decorate = { chrome.draw(canvas) },live = { _, _ ->
            // The reference's giant numeral is narrowed and its units nudged left. The parking,
            // green and red H7 slots have priority and are not recreated on this layer.
            val old = canvas.save()
            try {
                canvas.clipRect(843f,54f,942f,116f)
                reading(canvas,speed,892f,112f,83f,94f,Paint.Align.CENTER,iris,710, shrink = true)
            } finally {
                canvas.restoreToCount(old)
            }
            reading(canvas,"km/h",947f,110f,20f,54f,Paint.Align.LEFT,secondary,450)

            if (hasArrow) arrow(arrowRect)
            if (distance != null)
                reading(canvas,distance,844f,160f,33f,198f,Paint.Align.LEFT,iris,680,shrink = true)
            if (road != null)
                reading(canvas,road,845f,if (distance != null) 184f else 165f,
                    16f,196f,Paint.Align.LEFT,secondary,470)
            if (eta != null)
                reading(canvas,"$etaLabel $eta",831f,234f,18f,111f,Paint.Align.CENTER,gold,620,shrink = true)
            if (trip.isNotEmpty())
                reading(canvas,trip,1010f,234f,16f,105f,Paint.Align.RIGHT,secondary,490,shrink = true)

            readings?.odometer?.let { reading(canvas,it,765f,254f,11f,96f,Paint.Align.LEFT,secondary,530,true) }
            readings?.fuel?.let { reading(canvas,it,867f,254f,11f,59f,Paint.Align.LEFT,secondary,530,true) }
            readings?.range?.let { reading(canvas,it,934f,254f,11f,82f,Paint.Align.LEFT,secondary,530,true) }
            drawClock(canvas)
            if (media != null) drawMedia(canvas,media)
        })
    }

    private fun reading(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
        width: Float, align: Paint.Align, colour: Int, weight: Int, shrink: Boolean = false) {
        text.typeface = face
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) text.setFontVariationSettings("'wght' $weight")
        text.textAlign = align
        text.textSize = size
        text.color = colour
        if (shrink) {
            text.fontFeatureSettings = "'tnum'"
            text.textSize = size * (width / text.measureText(value).coerceAtLeast(1f)).coerceAtMost(1f)
        }
        val drawn = if (shrink) value else TextUtils.ellipsize(value,text,width,TextUtils.TruncateAt.END).toString()
        canvas.drawText(drawn,x,y,text)
        text.fontFeatureSettings = null
    }

    private fun drawClock(canvas: Canvas) {
        val now = System.currentTimeMillis()
        val minute = now / 60_000L
        if (minute != clockAtMinute) {
            clockText = DateFormat.getTimeFormat(context).format(Date(now))
            clockAtMinute = minute
        }
        fill.shader = clockGradient
        canvas.drawRoundRect(clockRect,18f,18f,fill)
        fill.shader = null
        reading(canvas,clockText,80.5f,50f,19f,70f,Paint.Align.CENTER,secondary,620,shrink = true)
    }

    private fun drawMedia(canvas: Canvas, media: Media) {
        // Same floating artwork-first card, moved up just enough to clear both lower-left OEM slots.
        fill.shader = mediaGradient
        canvas.drawRoundRect(mediaRect,20f,20f,fill)
        fill.shader = null
        edge.color = Color.rgb(111,134,120)
        canvas.drawRoundRect(mediaRect,20f,20f,edge)
        media.artwork?.takeUnless { it.isRecycled }?.let { frame ->
            val factor = maxOf(cover.width()/frame.width,cover.height()/frame.height)
            coverDestination.set(cover.centerX()-frame.width*factor/2,
                cover.centerY()-frame.height*factor/2,cover.centerX()+frame.width*factor/2,
                cover.centerY()+frame.height*factor/2)
            val saved = canvas.save()
            try {
                canvas.clipPath(coverClip)
                canvas.drawBitmap(frame,null,coverDestination,mediaPaint)
            } finally {
                canvas.restoreToCount(saved)
            }
        }
        media.title?.let { reading(canvas,it,111f,174f,17f,171f,Paint.Align.LEFT,iris,650) }
        media.artist?.let { reading(canvas,it,112f,193f,15f,170f,Paint.Align.LEFT,secondary,430) }
        media.progress?.takeIf { it.isFinite() }?.coerceIn(0f,1f)?.let { done ->
            val x = 112f
            val point = x + 133f*done
            fill.color = Color.rgb(71,88,80)
            canvas.drawRoundRect(x,201f,245f,205f,2f,2f,fill)
            fill.color = Color.rgb(168,203,183)
            if (done > 0f) canvas.drawRoundRect(x,201f,point,205f,2f,2f,fill)
            canvas.drawCircle(point,203f,3.8f,fill)
        }
    }

    companion object { val STAGE = ArtworkThemeStage(1086f,286f) }
}
