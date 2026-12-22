package com.shilapi.xcertplay

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.shilapi.xcertplay.host.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** Exact designer art plates, clipped away from live map and factory readout zones. */
internal class DesignerCollectionDashboard(context: Context, private val theme: ClusterTheme) {
    private val style = when (theme.id) {
        ClusterThemes.BOTTEGA_WOVEN -> Style.WOVEN
        ClusterThemes.BURBERRY_CHECK -> Style.CHECK
        ClusterThemes.CELINE_GOLD_EDGE -> Style.GOLD
        ClusterThemes.LOEWE_COGNAC, ClusterThemes.LOEWE_OBSIDIAN -> Style.PUZZLE
        else -> error("Unsupported designer collection theme")
    }
    private enum class Style { WOVEN, CHECK, GOLD, PUZZLE }
    private val bitmap = BitmapFactory.decodeResource(context.resources, when (theme.id) {
        ClusterThemes.BOTTEGA_WOVEN -> R.drawable.designer_bottega_woven
        ClusterThemes.BURBERRY_CHECK -> R.drawable.designer_burberry_check
        ClusterThemes.CELINE_GOLD_EDGE -> R.drawable.designer_celine_gold_edge
        ClusterThemes.LOEWE_COGNAC -> R.drawable.designer_loewe_cognac
        else -> R.drawable.designer_loewe_obsidian
    })
    private val canvasBox = RectF(0f, 0f, 960f, 360f)
    private val art = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rule = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xe5171a1d.toInt() }
    private val marker = FuelDoorMarker()
    private val pump = Path().apply {
        addRoundRect(0f,0f,6f,9f,1f,1f,Path.Direction.CW)
        moveTo(6f,4f); quadTo(9f,3f,9f,8f); lineTo(11f,8f); lineTo(11f,2f)
    }
    private val pumpInk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.text; style = Paint.Style.STROKE; strokeWidth = .8f
    }
    private val albumBox = RectF()
    private val gearAndFactory = Path().apply {
        // Leave the full-map provider attribution pockets exactly as in Panoramic.
        addRect(0f,253f,65f,279f,Path.Direction.CW)
        addRect(918f,330f,960f,360f,Path.Direction.CW)
    }
    private val mask = Path().apply {
        fun box(l:Float,t:Float,r:Float,b:Float) = addRect(l,t,r,b,Path.Direction.CW)
        when (style) {
            Style.WOVEN -> {
                moveTo(0f,0f); lineTo(230f,0f)
                cubicTo(250f,65f,272f,155f,284f,240f)
                cubicTo(296f,277f,265f,335f,243f,360f)
                lineTo(0f,360f); close()
                moveTo(960f,0f); lineTo(732f,0f)
                cubicTo(710f,65f,688f,155f,674f,240f)
                cubicTo(669f,279f,700f,335f,723f,360f)
                lineTo(960f,360f); close()
                box(289f,0f,685f,47f); box(339f,303f,621f,342f)
            }
            Style.CHECK -> {
                box(0f,289f,960f,360f)
                box(23f,10f,148f,47f)
                box(266f,0f,681f,49f)
            }
            Style.GOLD -> {
                box(43f,67f,251f,274f); box(709f,67f,916f,274f)
                box(95f,0f,187f,55f); box(315f,28f,646f,69f)
                box(335f,278f,625f,318f)
            }
            Style.PUZZLE -> {
                moveTo(0f,0f); lineTo(229f,0f); lineTo(335f,360f); lineTo(0f,360f); close()
                moveTo(960f,0f); lineTo(748f,0f); lineTo(644f,360f); lineTo(960f,360f); close()
                box(297f,0f,675f,47f); box(344f,298f,631f,342f)
            }
        }
        op(gearAndFactory, Path.Op.DIFFERENCE)
    }
    private val clock = SimpleDateFormat("h:mm a", Locale.ENGLISH)
    private var minute = Long.MIN_VALUE
    private var localZone: TimeZone? = null
    private var time = ""
    val mediaBox = when (style) {
        Style.WOVEN -> SaddleHorizonLayout.Box(736f,140f,943f,258f)
        Style.CHECK -> SaddleHorizonLayout.Box(589f,300f,824f,327f)
        Style.GOLD -> SaddleHorizonLayout.Box(723f,138f,902f,247f)
        Style.PUZZLE -> SaddleHorizonLayout.Box(733f,151f,937f,268f)
    }

    fun draw(c:Canvas, w:Float, h:Float, frame:PanoramicHorizonDashboard.Frame, now:Long,
             arrow:((Canvas,RectF)->Unit)?) {
        val zone = TimeZone.getDefault()
        if (minute != now / 60_000L || localZone != zone) {
            minute = now / 60_000L; localZone = zone; clock.timeZone = zone
            time = clock.format(Date(now)).lowercase(Locale.ENGLISH)
        }
        val scaled = c.save()
        c.scale(w / 960f,h / 360f)
        val clipped = c.save()
        c.clipPath(mask)
        c.drawBitmap(bitmap,null,canvasBox,art)
        c.restoreToCount(clipped)
        val speed = frame.speedKph?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.toString()
        val fuel = frame.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }?.roundToInt()?.let { "$it%" }
        val range = frame.rangeKm?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.let { "$it km" }
        val fuelText = listOfNotNull(fuel,range).joinToString(" · ").takeIf(String::isNotBlank)
        val odo = StandardClusterVehicleReadouts.formatOdometer(frame.odometerKm)
        val temp = frame.outsideTempC?.takeIf(Float::isFinite)?.roundToInt()?.let { "$it°C" }
        val speedX = when (style) { Style.WOVEN -> 122f; Style.CHECK -> 185f; Style.GOLD -> 149f; Style.PUZZLE -> 154f }
        if (style == Style.CHECK) {
            label(c, odo, 73f, 321f, 13f, 124f)
            label(c, speed?.let { "$it km/h" }, speedX, 322f, 20f, 104f)
            label(c, fuelText, 283f, 321f, 13f, 115f)
            label(c, frame.guidance?.trip, 505f, 321f, 13f, 134f)
            label(c, time, 862f, 321f, 13f, 67f)
            label(c, temp, 928f, 321f, 13f, 49f)
            fuelText?.let { drawFuelIcon(c,226f,312f,frame.fuelDoorLeft) }
        } else {
            val speedY = if (style == Style.GOLD) 162f else 181f
            label(c, speed, speedX, speedY, if (style == Style.GOLD) 64f else 77f, 184f)
            if (speed != null) label(c, "km/h", speedX, speedY+22f, 17f, 80f)
            val fuelY = if (style == Style.GOLD) 229f else 238f
            label(c,fuelText,speedX,fuelY,15f,147f)
            fuelText?.let { drawFuelIcon(c,speedX-72f,fuelY-9f,frame.fuelDoorLeft) }
            label(c,odo,speedX,if (style == Style.GOLD) 259f else 292f,14f,152f)
            if (style == Style.GOLD) {
                label(c,time,808f,29f,14f,78f)
                label(c,temp,904f,29f,14f,55f)
            } else {
                label(c,time,speedX-38f,326f,14f,78f)
                label(c,temp,speedX+47f,326f,14f,55f)
            }
            label(c,frame.guidance?.trip,480f,if (style == Style.GOLD) 306f else 324f,16f,207f)
        }
        frame.guidance?.let { g ->
            val destination = listOfNotNull(g.distance,g.road).joinToString(" · ")
            if (destination.isNotBlank() || arrow != null) {
                // Keep actual roadside guidance readable below the factory gear strip.
                c.drawRoundRect(320f,53f,640f,84f,8f,8f,shade)
                arrow?.invoke(c,RectF(333f,58f,354f,79f))
                label(c,destination,if (arrow == null) 480f else 493f,75f,17f,if (arrow == null) 289f else 263f, 0xfff7efe0.toInt())
            }
        }
        frame.media?.let { m ->
            var x=(mediaBox.left+mediaBox.right)*.5f
            var wMedia=mediaBox.right-mediaBox.left-12f
            val cover=m.cover?.takeUnless { it.isRecycled }
            if (cover != null && style != Style.CHECK) {
                albumBox.set(mediaBox.left+5f,mediaBox.top+12f,mediaBox.left+47f,mediaBox.top+54f)
                c.drawBitmap(cover,null,albumBox,art)
                x+=25f
                wMedia-=52f
            }
            if (style == Style.CHECK) {
                label(c,listOfNotNull(m.title,m.artist).joinToString(" · "),x,321f,13f,wMedia)
            } else {
                label(c,m.title,x,mediaBox.top+29f,17f,wMedia)
                label(c,m.artist,x,mediaBox.top+50f,14f,wMedia)
                m.progress?.takeIf(Float::isFinite)?.let { p ->
                    val l=mediaBox.left+13f; val r=mediaBox.right-13f; val y=mediaBox.top+69f
                    rule.color=0x66ffffff; rule.strokeWidth=2f; c.drawLine(l,y,r,y,rule)
                    rule.color=theme.accent; c.drawLine(l,y,l+(r-l)*p.coerceIn(0f,1f),y,rule)
                }
            }
        }
        c.restoreToCount(scaled)
    }

    private fun drawFuelIcon(c:Canvas,x:Float,y:Float,left:Boolean) {
        if (left) marker.drawLeftOfPump(c,x,y+4f,4f,theme.text)
        val save=c.save()
        c.translate(x,y)
        c.drawPath(pump,pumpInk)
        c.restoreToCount(save)
    }

    private fun label(c:Canvas,s:String?,x:Float,y:Float,size:Float,width:Float, colour:Int=theme.text) {
        if (s.isNullOrBlank()) return
        ink.color=colour; ink.textSize=size
        ink.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        ink.textAlign=Paint.Align.CENTER
        if (style == Style.CHECK && y > 285f) ink.clearShadowLayer()
        else ink.setShadowLayer(2f,0f,1f,0xf0000000.toInt())
        c.drawText(TextUtils.ellipsize(s,ink,width,TextUtils.TruncateAt.END).toString(),x,y,ink)
    }
}
