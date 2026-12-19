package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.shilapi.xcertplay.host.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** A fitted, offline transparent material plate; all changing data is drawn separately. */
internal class JadeCanopyDashboard(context: Context,private val fuelDoorLeft:Boolean=false) {
    private val fuelDoorMarker=FuelDoorMarker()
    private val pumpEdge=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xffabd6cb.toInt(); style=Paint.Style.STROKE; strokeWidth=1f
    }
    private val pumpBacking=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0xf0112829.toInt() }
    private val pump=Path().apply {
        addRoundRect(0f,0f,7f,10f,1f,1f,Path.Direction.CW)
        addRect(1.4f,1.5f,5.4f,4.3f,Path.Direction.CW)
        moveTo(-1f,11f); lineTo(8f,11f)
        moveTo(7f,5f); quadTo(9f,5f,9f,9f); quadTo(11f,10f,11f,8f); lineTo(11f,2f)
    }
    data class Media(val title: String?, val artist: String?, val cover: Bitmap?,
                     val progress: Float?, val durationMillis: Long?)
    private val material = BitmapFactory.decodeResource(context.resources, R.drawable.cluster_jade_canopy)
    private val filter = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val normal = runCatching { ResourcesCompat.getFont(context, R.font.roadbook_inter_display_regular) }
        .getOrNull() ?: Typeface.DEFAULT
    private val bold = Typeface.create(normal, Typeface.BOLD)
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val clear = 0xfff6fcfc.toInt()
    private val muted = 0xffadc7c8.toInt()
    private val backing = RectF(0f, 0f, 960f, 360f)
    private val arrowSlot = RectF(381f, 63f, 407f, 88f)
    private val albumSlot = RectF(792f, 101f, 880f, 187f)
    private val albumMask = Path().apply { addRoundRect(albumSlot,13f,13f,Path.Direction.CW) }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff335657.toInt() }
    private val played = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(751f, 250f, 921f, 250f, 0xff56c7ae.toInt(), 0xffe9e2b9.toInt(), Shader.TileMode.CLAMP)
    }
    private val timeFormat = SimpleDateFormat("h:mm a", Locale.ENGLISH)
    private var localZone: TimeZone? = null
    private var minute = Long.MIN_VALUE
    private var clock = ""

    fun draw(c: Canvas, w: Float, h: Float, frame: PanoramicHorizonDashboard.Frame, media: Media?,
             now: Long, arrow: ((Canvas, RectF) -> Unit)?) {
        val zone = TimeZone.getDefault()
        if (minute != now / 60_000 || localZone != zone) {
            minute = now / 60_000
            localZone = zone
            timeFormat.timeZone = zone
            clock = timeFormat.format(Date(now)).lowercase(Locale.ENGLISH)
        }
        val save = c.save()
        c.scale(w / 960f, h / 360f)
        c.drawBitmap(material, null, backing, filter)

        val speed = frame.speedKph?.takeIf { it.isFinite() && it >= 0 }?.roundToInt()?.toString() ?: "—"
        text(c, speed, 141f, 194f, 81f, 186f, clear, Paint.Align.CENTER, true)
        text(c, "km/h", 141f, 218f, 18f, 112f, muted, Paint.Align.CENTER)
        val fuel = frame.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }?.roundToInt()?.let { "$it%" }
        val range = frame.rangeKm?.takeIf { it.isFinite() && it >= 0 }?.roundToInt()?.let { "$it km" }
        val status=listOfNotNull(fuel,range).joinToString(" · ")
        if(status.isNotBlank()) {
            c.drawRoundRect(56f,249f,71f,264f,3f,3f,pumpBacking)
            if(fuelDoorLeft) fuelDoorMarker.drawLeftOfPump(c,58f,256f,5f,clear)
            val icon=c.save()
            c.translate(58f,251f); c.drawPath(pump,pumpEdge); c.restoreToCount(icon)
            text(c,status,148f,262f,17f,155f,clear,Paint.Align.CENTER)
        }
        StandardClusterVehicleReadouts.formatOdometer(frame.odometerKm)?.let { odo ->
            text(c, odo, 149f, 280f, 12f, 100f, clear, Paint.Align.CENTER)
        }
        text(c, clock, 28f, 329f, 16f, 85f, muted)
        frame.outsideTempC?.takeIf(Float::isFinite)?.roundToInt()?.let { text(c, "$it°C", 119f, 329f, 16f, 76f, muted) }

        frame.guidance?.let { g ->
            arrow?.invoke(c, arrowSlot)
            val label = listOfNotNull(g.distance, g.road).joinToString(" · ")
            if (arrow == null) text(c,label,480f,79.5f,18f,279f,clear,Paint.Align.CENTER)
            else text(c,label,420f,79.5f,18f,198f,clear)
            g.trip?.let { text(c,it,480f,322f,17f,268f,clear,Paint.Align.CENTER) }
        }

        media?.let { m ->
            val album = m.cover?.takeUnless(Bitmap::isRecycled)
            if (album != null) {
                val clip = c.save()
                c.clipPath(albumMask)
                c.drawBitmap(album, null, albumSlot, filter)
                c.restoreToCount(clip)
            }
            val titleY = if (album == null) 181f else 211f
            m.title?.let { text(c,it,836f,titleY,19f,180f,clear,Paint.Align.CENTER,true) }
            m.artist?.let { text(c,it,836f,titleY+20f,15f,178f,muted,Paint.Align.CENTER) }
            m.progress?.takeIf(Float::isFinite)?.coerceIn(0f,1f)?.let { fraction ->
                c.drawRoundRect(750f,247f,921f,252f,2.5f,2.5f,track)
                if (fraction > 0) c.drawRoundRect(750f,247f,750f + 171f*fraction,252f,2.5f,2.5f,played)
                m.durationMillis?.takeIf { it > 0 }?.let { duration ->
                    text(c, durationLabel((duration * fraction.toDouble()).toLong()), 750f, 270f, 12f, 72f, muted)
                    text(c, durationLabel(duration), 921f, 270f, 12f, 72f, muted, Paint.Align.RIGHT)
                }
            }
        }
        c.restoreToCount(save)
    }

    private fun durationLabel(ms: Long): String {
        val seconds = ms / 1_000
        return "%d:%02d".format(Locale.ENGLISH, seconds / 60, seconds % 60)
    }

    private fun text(c: Canvas, value: String, x: Float, y: Float, size: Float, width: Float, colour: Int,
                     align: Paint.Align = Paint.Align.LEFT, emphasise: Boolean = false) {
        if (value.isBlank()) return
        ink.color = colour
        ink.typeface = if (emphasise) bold else normal
        ink.textAlign = align
        ink.textSize = size
        ink.setShadowLayer(2f, 0f, 1f, 0xdc000000.toInt())
        c.drawText(TextUtils.ellipsize(value, ink, width, TextUtils.TruncateAt.END).toString(), x, y, ink)
    }
}
