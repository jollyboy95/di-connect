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
    // Trace the original borders in plate coordinates. Only the live surfaces move.
    private val turn = Path().apply {
        when (style) {
            Style.WOVEN -> {
                moveTo(292f,0f); lineTo(681f,0f); lineTo(663f,34f)
                quadTo(658f,44f,644f,44f); lineTo(328f,44f)
                quadTo(316f,44f,310f,34f)
            }
            Style.CHECK -> {
                moveTo(268f,0f); lineTo(678f,0f); lineTo(653f,43f)
                quadTo(651f,47f,644f,47f); lineTo(301f,47f)
                quadTo(295f,47f,292f,43f)
            }
            Style.GOLD -> {
                moveTo(319f,44f); lineTo(327f,31f); lineTo(635f,31f)
                lineTo(643f,44f); lineTo(629f,66f); lineTo(332f,66f)
            }
            Style.PUZZLE -> {
                moveTo(301f,0f); lineTo(674f,0f); lineTo(645f,45f); lineTo(329f,45f)
            }
        }
        close()
    }
    private val turnBounds = RectF().also { turn.computeBounds(it, true) }
    private val trip = Path().apply {
        when (style) {
            Style.WOVEN -> {
                moveTo(342f,340f); lineTo(351f,316f); quadTo(356f,304f,370f,304f)
                lineTo(590f,304f); quadTo(604f,304f,609f,316f); lineTo(618f,340f)
            }
            Style.GOLD -> {
                moveTo(338f,302f); lineTo(352f,279f); lineTo(608f,279f)
                lineTo(622f,302f); lineTo(616f,313f); lineTo(344f,313f)
            }
            Style.PUZZLE -> {
                moveTo(347f,337f); lineTo(362f,304f); quadTo(364f,299f,372f,299f)
                lineTo(604f,299f); quadTo(612f,299f,614f,305f); lineTo(628f,337f)
            }
            Style.CHECK -> Unit // Integrated into the checked rail.
        }
        close()
    }
    private val instrument = Path().apply {
        moveTo(45f,83f); lineTo(60f,67f); lineTo(235f,67f); lineTo(250f,82f)
        lineTo(250f,258f); lineTo(235f,273f); lineTo(60f,273f); lineTo(45f,258f); close()
    }

    private fun plate(c: Canvas, contour: Path, left: Float = 0f, top: Float = 0f,
                      sx: Float = 1f, sy: Float = 1f) {
        val saved = c.save()
        c.translate(left, top)
        c.scale(sx, sy)
        c.clipPath(contour)
        c.drawBitmap(bitmap, null, canvasBox, art)
        c.restoreToCount(saved)
    }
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
            }
            Style.CHECK -> {
                box(0f,289f,960f,360f)
                box(23f,10f,148f,47f)
            }
            Style.GOLD -> {
                moveTo(710f,83f); lineTo(725f,67f); lineTo(900f,67f); lineTo(915f,82f)
                lineTo(915f,258f); lineTo(900f,273f); lineTo(725f,273f); lineTo(710f,258f); close()
                box(95f,0f,187f,55f)
            }
            Style.PUZZLE -> {
                moveTo(0f,0f); lineTo(229f,0f); lineTo(335f,360f); lineTo(0f,360f); close()
                moveTo(960f,0f); lineTo(748f,0f); lineTo(644f,360f); lineTo(960f,360f); close()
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
        plate(c, mask)
        if (style == Style.GOLD) plate(c, instrument, left = 24f)
        val speed = frame.speedKph?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.toString()
        val fuel = frame.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }?.roundToInt()?.let { "$it%" }
        val range = frame.rangeKm?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.let { "$it km" }
        val fuelText = listOfNotNull(fuel,range).joinToString(" · ").takeIf(String::isNotBlank)
        val odo = StandardClusterVehicleReadouts.formatOdometer(frame.odometerKm)
        val temp = frame.outsideTempC?.takeIf(Float::isFinite)?.roundToInt()?.let { "$it°C" }
        val speedX = when (style) { Style.WOVEN -> 122f; Style.CHECK -> 210f; Style.GOLD -> 180f; Style.PUZZLE -> 154f }
        if (style == Style.CHECK) {
            label(c, odo, 73f, 321f, 13f, 124f)
            label(c, speed?.let { "$it km/h" }, speedX, 322f, 20f, 104f)
            label(c, fuelText, 369f, 321f, 13f, 119f)
            label(c, frame.guidance?.trip, 509f, 321f, 13f, 132f)
            label(c, time, 862f, 321f, 13f, 67f)
            label(c, temp, 928f, 321f, 13f, 49f)
            fuelText?.let { drawFuelIcon(c,295f,312f,frame.fuelDoorLeft) }
        } else {
            val speedY = if (style == Style.GOLD) 162f else 181f
            label(c, speed, speedX, speedY, if (style == Style.GOLD) 64f else 77f, 168f,
                if (style == Style.WOVEN) theme.accent else theme.text)
            if (speed != null) label(c, "km/h", speedX, speedY+22f, 17f, 80f)
            val fuelY = if (style == Style.GOLD) 229f else 238f
            label(c,fuelText,speedX,fuelY,15f,147f)
            fuelText?.let { drawFuelIcon(c,speedX-72f,fuelY-9f,frame.fuelDoorLeft) }
            if (style == Style.WOVEN && fuel != null) {
                val filled = (requireNotNull(frame.fuelPercent) / 5f).roundToInt()
                for (i in 0 until 20) {
                    rule.color = if (i < filled) theme.accent else 0x55ffffff
                    val x = 66f + i * 6f
                    c.drawRect(x, 246f, x + 4f, 252f, rule)
                }
            }
            if (style == Style.GOLD) {
                label(c,odo,speedX,257f,14f,152f)
                label(c,time,808f,29f,14f,78f)
                label(c,temp,904f,29f,14f,55f)
            } else {
                val inset = if (style == Style.PUZZLE) 29f else 0f
                label(c,time,41f + inset,326f,13f,74f)
                label(c,odo,135f + inset,326f,13f,108f)
                label(c,temp,220f + inset,326f,13f,48f)
            }
            frame.guidance?.trip?.takeIf { it.isNotBlank() }?.let {
                plate(c, trip)
                val baseline = when (style) {
                    Style.GOLD -> 302f
                    Style.PUZZLE -> 324f
                    else -> 328f
                }
                label(c,it,if (style == Style.PUZZLE) 488f else 480f,baseline,16f,207f)
            }
        }
        frame.guidance?.let { g ->
            val destination = listOfNotNull(g.distance,g.road).joinToString(" · ")
            if (destination.isNotBlank() || arrow != null) {
                // Keep actual roadside guidance readable below the factory gear strip.
                val sx = 320f / turnBounds.width()
                val sy = 31f / turnBounds.height()
                plate(c, turn, 320f - turnBounds.left * sx, 53f - turnBounds.top * sy, sx, sy)
                if (style == Style.CHECK && arrow != null) {
                    rule.color = theme.text
                    c.drawCircle(348f,68.5f,12f,rule)
                }
                arrow?.invoke(c,RectF(338f,58f,358f,79f))
                label(c,destination,if (arrow == null) 480f else 493f,75f,17f,if (arrow == null) 264f else 232f,
                    if (style == Style.CHECK) theme.text else 0xfff7efe0.toInt())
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
            }
            m.progress?.takeIf { it in 0f..1f }?.let { p ->
                val l = mediaBox.left + 13f
                val r = mediaBox.right - 13f
                val y = if (style == Style.CHECK) 330f else mediaBox.top + 69f
                rule.strokeWidth = 2f
                rule.color = if (style == Style.CHECK) 0x55302016 else 0x66ffffff
                c.drawLine(l,y,r,y,rule)
                rule.color = if (style == Style.CHECK) theme.text else theme.accent
                c.drawLine(l,y,l+(r-l)*p,y,rule)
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
        if (style == Style.CHECK) ink.clearShadowLayer()
        else ink.setShadowLayer(2f,0f,1f,0xf0000000.toInt())
        c.drawText(TextUtils.ellipsize(s,ink,width,TextUtils.TruncateAt.END).toString(),x,y,ink)
    }
}
