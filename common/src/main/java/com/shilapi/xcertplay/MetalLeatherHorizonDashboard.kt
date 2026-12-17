package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

internal class MetalLeatherHorizonDashboard(
    private val noir: Boolean,
    private val noirFinish: NoirHorizonMaterial.Finish = NoirHorizonMaterial.Finish.RESTRAINED,
    private val fuelDoorLeft: Boolean=false,
    private val noirCalfskin: Bitmap? = null,
) {
    private val a=PlatinumHorizonLayout
    private val n=NoirHorizonLayout
    private val aluminiumMaterial by lazy { PlatinumHorizonMaterial() }
    private val noirMaterial by lazy { NoirHorizonMaterial(noirCalfskin) }
    private val ink=TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val photo=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val backing=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=0xef171b22.toInt()}
    private val clock=SimpleDateFormat("h:mm a",Locale.ENGLISH)
    private var minute=Long.MIN_VALUE
    private var zoneId:String?=null
    private var time=""
    private val bright=0xfff0ede7.toInt()
    private val quiet=0xffc2c5cb.toInt()
    private val slot=RectF()
    private val fuelDoorMarker=FuelDoorMarker()
    private val pumpEdge=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=quiet; style=Paint.Style.STROKE; strokeWidth=1f
    }
    private val pump=android.graphics.Path().apply{
        addRoundRect(0f,0f,7f,10f,1f,1f,android.graphics.Path.Direction.CW)
        addRect(1.4f,1.5f,5.4f,4.3f,android.graphics.Path.Direction.CW)
        moveTo(-1f,11f); lineTo(8f,11f)
        moveTo(7f,5f); quadTo(9f,5f,9f,9f); quadTo(11f,10f,11f,8f); lineTo(11f,2f)
    }
    val mediaBox=if(noir) PlatinumHorizonLayout.Box(n.artwork.left,n.artwork.top,n.media.right,n.artwork.bottom)
        else PlatinumHorizonLayout.Box(a.mediaText.left,a.mediaArt.top,a.mediaText.right,a.mediaText.bottom)

    fun draw(c:Canvas,w:Float,h:Float,frame:PanoramicHorizonDashboard.Frame,now:Long,arrow:((Canvas,RectF)->Unit)?) {
        if(w<=0f || h<=0f) return
        if(noir)noirMaterial.draw(c,w,h,noirFinish) else aluminiumMaterial.draw(c,w,h)
        val zone=TimeZone.getDefault()
        if(minute!=now/60000L || zoneId!=zone.id){
            minute=now/60000L; zoneId=zone.id; clock.timeZone=zone
            time=clock.format(Date(now)).lowercase(Locale.ENGLISH)
        }
        val save=c.save(); c.scale(w/a.W,h/a.H)
        val speed=if(noir)n.speed else a.speed
        val value=frame.speedKph?.takeIf{it.isFinite() && it>=0f}?.roundToInt()?.toString() ?: "—"
        text(c,value,speed,speed.top+45f,43f,bold=true)
        text(c,"km/h",speed,speed.bottom-3f,13f,quiet)
        val fuel=if(noir)n.fuel else a.fuel
        val percent=frame.fuelPercent?.takeIf{it.isFinite() && it in 0f..100f}?.roundToInt()?.let{"$it%"}
        val range=frame.rangeKm?.takeIf{it.isFinite() && it>=0f}?.roundToInt()?.let{"$it km"}
        val status=listOfNotNull(percent,range).joinToString(" · ")
        if(status.isNotBlank()) {
            val x=fuel.left-if(noir)13f else 11f
            val y=fuel.top+11f
            if(fuelDoorLeft) fuelDoorMarker.drawLeftOfPump(c,x,y+5f,4f,quiet)
            val icon=c.save()
            c.translate(x,y); if(!noir)c.scale(.80f,1f)
            c.drawPath(pump,pumpEdge); c.restoreToCount(icon)
            text(c,status,fuel,fuel.top+22f,14f,fit=true)
        }
        val timeBox=if(noir)n.clock else a.clock
        val temp=frame.outsideTempC?.takeIf(Float::isFinite)?.roundToInt()?.let{"$it°C"}
        text(c,listOfNotNull(time,temp).joinToString(" · "),timeBox,timeBox.bottom-4f,12f,quiet,fit=true)
        frame.guidance?.let { nav ->
            val turn=if(noir)n.nextTurn else a.turn
            val label=listOfNotNull(nav.distance,nav.road).joinToString(" · ")
            if(label.isNotBlank() || arrow!=null){
                fill(c,turn,9f)
                val left=if(arrow!=null) {
                    slot.set(turn.left+10f,turn.top+8f,turn.left+30f,turn.bottom-8f)
                    arrow(c,slot); turn.left+38f
                } else turn.left+12f
                text(c,label,turn.copy(left=left,right=turn.right-9f),turn.top+24f,15f,bold=true)
            }
            nav.trip?.let {
                val eta=if(noir)n.arrival else a.arrival
                fill(c,eta,7f); text(c,it,eta.copy(left=eta.left+8f,right=eta.right-7f),eta.top+19f,13f)
            }
        }
        frame.media?.let { media ->
            val art=if(noir)n.artwork else a.mediaArt
            val labels=if(noir)n.media else a.mediaText
            media.cover?.takeUnless{it.isRecycled}?.let {slot.set(art.left,art.top,art.right,art.bottom);c.drawBitmap(it,null,slot,photo)}
            media.title?.let{text(c,it,labels,labels.top+16f,15f,bold=true)}
            media.artist?.let{text(c,it,labels,labels.top+34f,13f,quiet)}
        }
        c.restoreToCount(save)
    }

    private fun fill(c:Canvas,b:PlatinumHorizonLayout.Box,r:Float){
        slot.set(b.left,b.top,b.right,b.bottom); c.drawRoundRect(slot,r,r,backing)
    }

    private fun text(c:Canvas,label:String,b:PlatinumHorizonLayout.Box,y:Float,size:Float,
                     color:Int=bright,bold:Boolean=false,fit:Boolean=false){
        ink.textSize=size; ink.color=color; ink.typeface=if(bold)Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val width=b.right-b.left; val measured=if(fit)ink.measureText(label)else 0f
        if(measured>width)ink.textSize=(size*width/measured).coerceAtLeast(10f)
        c.drawText(TextUtils.ellipsize(label,ink,width,TextUtils.TruncateAt.END).toString(),b.left,y,ink)
    }
}
