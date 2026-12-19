package com.shilapi.xcertplay

import android.content.Context
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.shilapi.xcertplay.host.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** Recovery of the native, unbranded rail; live projection is outside this drawable. */
internal class SaddleHorizonDashboard(context: Context, usePhotoRail: Boolean = true, private val fuelDoorLeft:Boolean = false) {
    private val fuelDoorMarker=FuelDoorMarker()
    private val materialResources = context.resources
    private val materialPhoto by lazy {
        if (!usePhotoRail) null else try {
            BitmapFactory.decodeResource(materialResources,R.drawable.saddle_horizon_leather_rail)
        } catch (_: Resources.NotFoundException) { null }
    }
    private val l = SaddleHorizonLayout
    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader=LinearGradient(0f,224f,0f,360f,0xff92502c.toInt(),0xff27170e.toInt(),Shader.TileMode.CLAMP)
    }
    private val trim=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style=Paint.Style.STROKE; strokeWidth=1.4f; color=0xffd6ad76.toInt()
    }
    private val stitches=Paint(trim).apply {
        strokeWidth=1.1f; strokeCap=Paint.Cap.ROUND
        pathEffect=DashPathEffect(floatArrayOf(5f,3f),0f); color=0xffebbd8a.toInt()
    }
    private val seam=Path().apply {
        moveTo(0f,l.raisedSeamY); lineTo(l.flatLedgeEnd,l.raisedSeamY)
        cubicTo(l.transitionC1X,l.raisedSeamY,l.transitionC2X,l.lowerSeamY,l.transitionEnd,l.lowerSeamY)
        lineTo(l.DESIGN_W,l.lowerSeamY)
    }
    private val rail=Path(seam).apply { lineTo(l.DESIGN_W,l.DESIGN_H); lineTo(0f,l.DESIGN_H); close() }
    private val grain=Paint().apply { color=0x175c301c }
    private val grainPoints=FloatArray(3200).also { p ->
        val random=java.util.Random(154L)
        for (i in p.indices step 2) {
            p[i]=random.nextFloat()*l.DESIGN_W
            p[i+1]=l.raisedSeamY+random.nextFloat()*(l.DESIGN_H-l.raisedSeamY)
        }
    }
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0xed241c15.toInt() }
    private val ink=TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val photo=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val slot=RectF()
    private val cream=0xfff5dfba.toInt()
    private val muted=0xffe0bc91.toInt()
    private val fine=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xffd5ac7b.toInt(); style=Paint.Style.STROKE; strokeWidth=1f
    }
    private val pump=Path().apply {
        addRoundRect(0f,0f,12f,17f,2f,2f,Path.Direction.CW)
        addRect(2.5f,3f,9.5f,8f,Path.Direction.CW)
        moveTo(-2f,18f); lineTo(14f,18f)
        moveTo(12f,12f); cubicTo(17f,12f,14f,19f,18f,17f)
        lineTo(18f,6f); lineTo(15f,3f)
    }
    private val clock=SimpleDateFormat("h:mm a",Locale.ENGLISH)
    private var minute=Long.MIN_VALUE
    private var clockZone: TimeZone?=null
    private var clockText=""

    fun draw(c:Canvas,w:Float,h:Float,data:PanoramicHorizonDashboard.Frame,now:Long,
             arrow:((Canvas,RectF)->Unit)?) {
        if(w<=0 || h<=0) return
        val zone=TimeZone.getDefault()
        if(minute!=now/60_000L || zone!=clockZone) {
            minute=now/60_000L; clockZone=zone; clock.timeZone=zone
            clockText=clock.format(Date(now)).lowercase(Locale.ENGLISH)
        }
        val save=c.save()
        c.scale(w/l.DESIGN_W,h/l.DESIGN_H)
        val railArt=materialPhoto
        if (railArt != null && !railArt.isRecycled) {
            // No second seam: the bitmap already includes the rim and stitches.
            slot.set(0f,0f,l.DESIGN_W,l.DESIGN_H)
            c.drawBitmap(railArt,null,slot,photo)
        } else {
            c.drawPath(rail,railPaint)
            val clipped=c.save()
            c.clipPath(rail); c.drawPoints(grainPoints,grain); c.restoreToCount(clipped)
            c.drawPath(seam,trim)
            val stitch=c.save()
            c.translate(0f,7f); c.drawPath(seam,stitches); c.restoreToCount(stitch)
        }
        val speed=data.speedKph?.takeIf{it.isFinite() && it>=0}?.roundToInt()?.toString() ?: "—"
        text(c,speed,l.speed.left,279f,49f,110f,cream,true)
        text(c,"km/h",l.speed.left+13f,298f,16f,90f,muted)
        val temp=data.outsideTempC?.takeIf(Float::isFinite)?.roundToInt()?.let{"$it°C"}
        text(c,listOfNotNull(clockText,temp).joinToString("   │   "),l.clockAndTemp.left,329f,14f,143f,cream)
        val fuel=data.fuelPercent?.takeIf{it.isFinite() && it in 0f..100f}?.roundToInt()?.let{"$it%"}
        val range=data.rangeKm?.takeIf{it.isFinite() && it>=0f}?.roundToInt()?.let{"$it km"}
        val fuelValue=listOfNotNull(fuel,range).joinToString(" · ")
        if(fuelValue.isNotEmpty()) {
            if(fuelDoorLeft) fuelDoorMarker.drawLeftOfPump(c,l.fuel.left,297f,5f,cream)
            val icon=c.save(); c.translate(l.fuel.left,288f); c.drawPath(pump,fine); c.restoreToCount(icon)
            text(c,fuelValue,l.fuel.left+28f,305f,21f,141f,cream)
        }
        fine.alpha=130
        c.drawLine(463f,286f,463f,314f,fine)
        c.drawLine(657f,286f,657f,314f,fine)
        fine.alpha=255
        data.guidance?.let { n ->
            val label=listOfNotNull(n.distance,n.road).joinToString(" · ")
            if(label.isNotBlank() || arrow!=null) {
                val box=l.guidance
                slot.set(box.left,box.top,box.right,box.bottom)
                c.drawRoundRect(slot,11f,11f,paint); c.drawRoundRect(slot,11f,11f,trim)
                val x=if(arrow!=null) {
                    slot.set(box.left+13f,box.top+8f,box.left+38f,box.bottom-8f); arrow(c,slot); box.left+50f
                } else box.left+12f
                text(c,label,x,box.top+27f,18f,box.right-x-9f,cream)
            }
            n.trip?.let{text(c,it,l.arrival.left,304f,19f,147f,cream)}
        }
        StandardClusterVehicleReadouts.formatOdometer(data.odometerKm)?.let { odo ->
            text(c, odo, l.arrival.left, 329f, 13f, 147f, cream)
        }
        data.media?.let { media ->
            val cover=media.cover?.takeUnless{it.isRecycled}
            if(cover!=null) { slot.set(863f,281f,905f,323f); c.drawBitmap(cover,null,slot,photo) }
            val width=if(cover!=null)174f else 222f
            media.title?.let{text(c,it,l.media.left,296f,16f,width,cream)}
            media.artist?.let{text(c,it,l.media.left,315f,13f,width,muted)}
        }
        c.restoreToCount(save)
    }
    private fun text(c:Canvas,label:String,x:Float,y:Float,size:Float,width:Float,color:Int,bold:Boolean=false){
        ink.textSize=size; ink.color=color; ink.typeface=if(bold)Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(TextUtils.ellipsize(label,ink,width,TextUtils.TruncateAt.END).toString(),x,y,ink)
    }
}
