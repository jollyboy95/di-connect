package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.shilapi.xcertplay.host.R

/** Original Basalt case: neutral chamfered slate, wide independent map, two instrument bays. */
internal class BasaltAtlasDashboard(context: Context) {
    data class Media(val title: String?, val artist: String?, val artwork: Bitmap?, val progress: Float?)

    private val chrome = ArtworkThemeOverlay(context.resources,R.drawable.basalt_atlas_reference_shell,
        RectF(0f,0f,STAGE.width,STAGE.height))
    private val face = runCatching { ResourcesCompat.getFont(context,R.font.basalt_atlas_dm_sans) }
        .getOrNull() ?: Typeface.create("sans-serif",Typeface.NORMAL)
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val detail = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val artworkPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrowBox = RectF(872f,43f,918f,89f)
    private val album = RectF(872f,146f,956f,220f)
    private val albumClip = Path().apply { addRoundRect(album,4f,4f,Path.Direction.CW) }
    private val albumDestination = RectF()
    private var cachedRoad: String? = null
    private var cachedRoadHasDistance = false
    private var roadLayout: StaticLayout? = null
    private val foreground = Color.rgb(245,249,242)
    private val secondary = Color.rgb(221,231,215)
    private val accent = Color.rgb(191,229,174)

    fun draw(canvas: Canvas, width: Float, height: Float, speed: String, distance: String?,
        road: String?, hasArrow: Boolean, media: Media?, readings: StandardClusterVehicleReadouts? = null, arrow: (RectF) -> Unit) {
        if (!chrome.available) return
        STAGE.draw(canvas,width,height,decorate = { chrome.draw(canvas) },live = { _, _ ->
            // Preserve the real baseline at the optically centred left position. No recreated gear
            // or READY icons: those shown in the reference are owned by the car and not re-drawn.
            number(canvas,speed,102f,154f,76f,128f,Paint.Align.CENTER,450)
            label(canvas,"km/h",101f,180f,16f,90f,Paint.Align.CENTER,secondary)
            readings?.odometer?.let { label(canvas,it,101f,207f,12f,136f,Paint.Align.CENTER,secondary) }
            readings?.fuel?.let { label(canvas,it,33f,226f,11f,62f,Paint.Align.LEFT,secondary) }
            readings?.range?.let { label(canvas,it,101f,226f,11f,81f,Paint.Align.LEFT,secondary) }
            if (hasArrow) arrow(arrowBox)
            if (distance != null) number(canvas,distance,925f,66f,24f,69f,Paint.Align.LEFT,500)
            if (road != null) drawRoad(canvas,road,distance != null)
            if (media != null) drawMedia(canvas,media)
        })
    }

    private fun font(p: TextPaint, size: Float, align: Paint.Align, colour: Int, weight: Int) {
        p.typeface = face
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) p.setFontVariationSettings("'wght' $weight")
        p.textSize = size
        p.textAlign = align
        p.color = colour
    }

    private fun number(canvas: Canvas, value: String, x: Float, baseline: Float, size: Float,
        available: Float, align: Paint.Align, weight: Int) {
        font(paint,size,align,foreground,weight)
        paint.fontFeatureSettings = "'tnum'"
        val scale = (available / paint.measureText(value).coerceAtLeast(1f)).coerceAtMost(1f)
        paint.textSize *= scale
        canvas.drawText(value,x,baseline,paint)
        paint.fontFeatureSettings = null
    }

    private fun label(canvas: Canvas, value: String, x: Float, baseline: Float, size: Float,
        available: Float, align: Paint.Align, colour: Int, weight: Int = 400) {
        font(paint,size,align,colour,weight)
        val visible = TextUtils.ellipsize(value,paint,available,TextUtils.TruncateAt.END).toString()
        canvas.drawText(visible,x,baseline,paint)
    }

    private fun drawRoad(canvas: Canvas, road: String, hasDistance: Boolean) {
        if (cachedRoad != road || cachedRoadHasDistance != hasDistance) {
            cachedRoad = road
            cachedRoadHasDistance = hasDistance
            font(detail,12.5f,Paint.Align.LEFT,foreground,400)
            // Two legitimate live lines, truncated only beyond the bay. Preserve room by the
            // upper-right stock status strip (narrow inset rather than a theme-level style change).
            roadLayout = StaticLayout.Builder.obtain(road,0,road.length,detail,56)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
                .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build()
        }
        val saved = canvas.save()
        try {
            canvas.translate(925f,if (hasDistance) 76f else 59f)
            roadLayout?.draw(canvas)
        } finally {
            canvas.restoreToCount(saved)
        }
    }

    private fun drawMedia(canvas: Canvas, media: Media) {
        media.artwork?.takeUnless { it.isRecycled }?.let { frame ->
            val factor = maxOf(album.width()/frame.width,album.height()/frame.height)
            albumDestination.set(album.centerX()-frame.width*factor/2,
                album.centerY()-frame.height*factor/2,album.centerX()+frame.width*factor/2,
                album.centerY()+frame.height*factor/2)
            val saved = canvas.save()
            try {
                canvas.clipPath(albumClip)
                canvas.drawBitmap(frame,null,albumDestination,artworkPaint)
            } finally {
                canvas.restoreToCount(saved)
            }
        }
        media.title?.let { label(canvas,it,872f,242f,16f,91f,Paint.Align.LEFT,foreground,540) }
        media.artist?.let { label(canvas,it,872f,262f,14f,91f,Paint.Align.LEFT,secondary) }
        media.progress?.takeIf { it.isFinite() }?.coerceIn(0f,1f)?.let { done ->
            accentPaint.color = Color.rgb(43,59,49)
            canvas.drawRoundRect(872f,276f,963f,280f,2f,2f,accentPaint)
            if (done > 0f) {
                accentPaint.color = accent
                canvas.drawRoundRect(872f,276f,872f+91f*done,280f,2f,2f,accentPaint)
            }
        }
    }

    companion object { val STAGE = ArtworkThemeStage(1024f,322f) }
}
