package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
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
    private val exactChromaticArt: Bitmap? = null,
    private val chromaticRoseInlay: Bitmap? = null,
    private val exactQuietArt: ArtworkThemeOverlay? = null,
) {
    // Only clip the two restrained photo plates. Carry the credit clearances
    // out to the lower edge and keep the live overlay outside this clip.
    private val quietContour by lazy {
        Path().apply {
            moveTo(0f,0f)
            lineTo(960f,0f)
            lineTo(960f,222f)
            cubicTo(949f,248f,901f,239f,898f,267f)
            cubicTo(895f,295f,838f,323f,742f,360f)
            if (noir) {
                lineTo(131f,360f)
                cubicTo(62f,339f,80f,267f,67f,252f)
                lineTo(0f,252f)
            } else lineTo(0f,360f)
            close()
        }
    }

    private val a=PlatinumHorizonLayout
    private val n=NoirHorizonLayout
    private val aluminiumMaterial by lazy { PlatinumHorizonMaterial() }
    private val noirMaterial by lazy { NoirHorizonMaterial(noirCalfskin) }
    private val ink=TextPaint(Paint.ANTI_ALIAS_FLAG)
    // Preserve the approved plate bytes. Mask only the leftover matte above the
    // two finished shoulders, with the original badge as an island over the map.
    private val chromaticArtContour by lazy {
        Path().apply {
            fillType=Path.FillType.EVEN_ODD
            addRect(-2f,-3f,1922f,722f,Path.Direction.CW)
            moveTo(-1f,-2f)
            lineTo(1921f,-2f)
            lineTo(1921f,70f)
            cubicTo(1801f,84f,1650f,100f,1580f,113f)
            cubicTo(1530f,122f,1490f,145f,1463f,179f)
            // Follow the top of the original silver shoulder, retaining a
            // narrow dark lip which rejoins the untouched aperture below it.
            lineTo(400f,179f)
            lineTo(400f,244f)
            lineTo(373f,244f)
            cubicTo(358f,216f,345f,201f,322f,176f)
            cubicTo(278f,132f,234f,113f,169f,115f)
            cubicTo(116f,112f,53f,116f,-1f,119f)
            close()
            addRoundRect(25f,14f,394f,101f,9f,9f,Path.Direction.CW)
        }
    }
    private val chromaticArtPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader=BitmapShader(requireNotNull(exactChromaticArt),Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
        }
    }
    private val chromaticManeuver = PlatinumHorizonLayout.Box(301f,12f,412f,40f)
    private val chromaticStreet = PlatinumHorizonLayout.Box(548f,12f,782f,40f)
    // Straight along the direction of the marked edge; no bending of the text or bar.
    private val chromaticArrivalPath = Path().apply {
        moveTo(658f,254f)
        lineTo(695f,146f)
    }
    private val chromaticArrivalLength = android.graphics.PathMeasure(chromaticArrivalPath,false).length
    private val chromaticArrivalFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xef171b22.toInt(); style=Paint.Style.STROKE; strokeWidth=18f; strokeCap=Paint.Cap.ROUND
    }
    private val chromaticArrivalRim = Paint(chromaticArrivalFill).apply {
        color=0xff8c755c.toInt(); strokeWidth=19.5f
    }
    private val chromaticNavEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xff8c755c.toInt(); style=Paint.Style.STROKE; strokeWidth=.7f
    }
    private val chromaticNavInlay = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xffb99c79.toInt(); strokeWidth=.8f
    }
    private val chromaticInlaySlot=RectF(1746f,195f,1804f,252f)
    private val chromaticCoverClip=android.graphics.Path()
    private val chromaticClockDivider=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xff55575a.toInt(); strokeWidth=.85f
    }
    private val progressInk=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth=3.5f; strokeCap=Paint.Cap.ROUND }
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
        val exact = noir && noirFinish == NoirHorizonMaterial.Finish.CHROMATIC &&
            exactChromaticArt?.isRecycled == false
        val quietPhoto = !exact && exactQuietArt?.available == true
        if (exact) {
            val layer=c.save()
            c.scale(w/1920f,h/720f)
            c.drawPath(chromaticArtContour,chromaticArtPaint)
            chromaticRoseInlay?.takeUnless { it.isRecycled }?.let { c.drawBitmap(it,null,chromaticInlaySlot,photo) }
            c.restoreToCount(layer)
        } else if (quietPhoto) {
            val layer=c.save()
            c.scale(w/960f,h/360f)
            c.clipPath(quietContour)
            requireNotNull(exactQuietArt).draw(c)
            c.restoreToCount(layer)
        } else if(noir) noirMaterial.draw(c,w,h,noirFinish) else aluminiumMaterial.draw(c,w,h)
        val zone=TimeZone.getDefault()
        if(minute!=now/60000L || zoneId!=zone.id){
            minute=now/60000L; zoneId=zone.id; clock.timeZone=zone
            time=clock.format(Date(now)).lowercase(Locale.ENGLISH)
        }
        val save=c.save(); c.scale(w/a.W,h/a.H)
        val speed=if(noir)n.speed else a.speed
        val value=frame.speedKph?.takeIf{it.isFinite() && it>=0f}?.roundToInt()?.toString() ?: "—"
        if (exact) {
            text(c,value,speed.copy(left=54f,right=148f),163f,56f,fit=true)
            text(c,"km/h",speed.copy(left=73f),185f,14f,quiet)
        } else if (quietPhoto) {
            val speedFace = if (noir) speed.copy(left=49f,right=142f) else speed.copy(left=581f,right=668f)
            centerText(c,value,speedFace,if (noir) 163f else 115f,58f)
            centerText(c,"km/h",speedFace,if (noir) 185f else 135f,14f,quiet)
        } else {
            text(c,value,speed,speed.top+45f,43f,bold=true)
            text(c,"km/h",speed,speed.bottom-3f,13f,quiet)
        }
        val fuel=if(noir)n.fuel else a.fuel
        val percent=frame.fuelPercent?.takeIf{it.isFinite() && it in 0f..100f}?.roundToInt()?.let{"$it%"}
        val range=frame.rangeKm?.takeIf{it.isFinite() && it>=0f}?.roundToInt()?.let{"$it km"}
        val status=listOfNotNull(percent,range).joinToString(" · ")
        if(status.isNotBlank()) {
            val x = when {
                quietPhoto && noir -> fuel.left - 15f
                quietPhoto -> 577f
                else -> fuel.left - if (noir) 13f else 11f
            }
            val y=when {
                exact || (quietPhoto && noir) -> 240f
                quietPhoto -> 194f
                else -> fuel.top+11f
            }
            if(fuelDoorLeft) fuelDoorMarker.drawLeftOfPump(c,x,y+5f,4f,quiet)
            val icon=c.save()
            c.translate(x,y); if(!noir)c.scale(.80f,1f)
            c.drawPath(pump,pumpEdge); c.restoreToCount(icon)
            if (exact) {
                text(c,"FUEL:",fuel,232f,12f,quiet)
                text(c,status,fuel,249f,13.5f,fit=true)
            } else if (quietPhoto) {
                val statusBox=if (noir) fuel.copy(left=43f,right=148f) else fuel.copy(left=598f,right=671f)
                text(c,"FUEL:",statusBox,if (noir) 232f else 199f,if (noir) 12f else 9.5f,quiet)
                text(c,status,statusBox,if (noir) 249f else 212f,if (noir) 13.5f else 11f,fit=true)
            } else text(c,status,fuel,fuel.top+22f,14f,fit=true)
        }
        StandardClusterVehicleReadouts.formatOdometer(frame.odometerKm)?.let { odometer ->
            // Keep mileage in the fuel panel, off the map and below the fuel value.
            val odometerBox = if (quietPhoto && noir) fuel.copy(left=84f,right=170f) else fuel.copy(right = fuel.right + 8f)
            val baseline = if (exact) 265f else fuel.top + 44f
            text(c, odometer, odometerBox, baseline, 12f, quiet, fit = true)
        }
        val timeBox=if(noir)n.clock else a.clock
        val temp=frame.outsideTempC?.takeIf(Float::isFinite)?.roundToInt()?.let{"$it°C"}
        if (exact) {
            val baseline=286f // Preserve clearance above the H7's stock speed-limit sign.
            text(c,time,timeBox.copy(left=42f,right=98f),baseline,12f,quiet,fit=true)
            if (temp != null) {
                c.drawLine(102f,275f,102f,288f,chromaticClockDivider)
                text(c,temp,timeBox.copy(left=114f,right=152f),baseline,12f,quiet,fit=true)
            }
        } else if (quietPhoto) {
            val baseline=286f
            val clock=if (noir) timeBox.copy(left=70f,right=119f) else timeBox.copy(left=576f,right=624f)
            val tempBox=if (noir) timeBox.copy(left=127f,right=170f) else timeBox.copy(left=640f,right=668f)
            centerText(c,time,clock,baseline,12f,quiet)
            if (temp != null) {
                val rule=if (noir) 122f else 629f
                c.drawLine(rule,276f,rule,289f,chromaticClockDivider)
                centerText(c,temp,tempBox,baseline,12f,quiet)
            }
        } else text(c,listOfNotNull(time,temp).joinToString(" · "),timeBox,timeBox.bottom-4f,12f,quiet,fit=true)
        frame.guidance?.let { nav ->
            if (exact) {
                val move=nav.distance?.takeIf { it.isNotBlank() }
                val road=nav.road?.takeIf { it.isNotBlank() }
                if (move != null || arrow != null) {
                    val b=chromaticManeuver
                    chromaticNavFrame(c,b,7f)
                    if (arrow != null) {
                        slot.set(b.left+9f,b.top+5f,b.left+27f,b.bottom-5f)
                        arrow(c,slot)
                    }
                    if (move != null) {
                        if (arrow != null) c.drawLine(b.left+31f,b.top+6f,b.left+31f,b.bottom-6f,chromaticNavInlay)
                        text(c,move,b.copy(left=b.left+(if(arrow!=null)39f else 11f),right=b.right-8f),
                            b.top+19f,14f,fit=true)
                    }
                }
                if (road != null) {
                    val b=chromaticStreet
                    chromaticNavFrame(c,b,7f)
                    text(c,road,b.copy(left=b.left+11f,right=b.right-10f),b.top+19f,14f,fit=true)
                }
            } else {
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
            }
            nav.trip?.let {
                if (exact) {
                    c.drawPath(chromaticArrivalPath,chromaticArrivalRim)
                    c.drawPath(chromaticArrivalPath,chromaticArrivalFill)
                    ink.textSize=12f; ink.color=bright; ink.typeface=Typeface.DEFAULT
                    val label = TextUtils.ellipsize(it,ink,chromaticArrivalLength-10f,TextUtils.TruncateAt.END).toString()
                    val offset=(chromaticArrivalLength-ink.measureText(label))/2f
                    c.drawTextOnPath(label,chromaticArrivalPath,offset,4f,ink)
                } else {
                    val eta=if(noir)n.arrival else a.arrival
                    fill(c,eta,7f)
                    text(c,it,eta.copy(left=eta.left+8f,right=eta.right-7f),eta.top+19f,13f)
                }
            }
        }
        frame.media?.let { media ->
            val art=if(noir)n.artwork else a.mediaArt
            val labels=if(noir)n.media else a.mediaText
            media.cover?.takeUnless{it.isRecycled}?.let {
                slot.set(art.left,art.top,art.right,art.bottom)
                if (exact || quietPhoto) {
                    val clip=c.save()
                    chromaticCoverClip.rewind()
                    chromaticCoverClip.addRoundRect(slot,11f,11f,android.graphics.Path.Direction.CW)
                    c.clipPath(chromaticCoverClip)
                    c.drawBitmap(it,null,slot,photo)
                    c.restoreToCount(clip)
                } else c.drawBitmap(it,null,slot,photo)
            }
            if (quietPhoto && !noir) {
                media.title?.let { centerText(c,it,labels.copy(left=716f,right=880f),218f,15f) }
                media.artist?.let { centerText(c,it,labels.copy(left=716f,right=880f),237f,13f,quiet) }
            } else {
                val light=exact || quietPhoto
                media.title?.let{text(c,it,labels,labels.top+(if (light) 19f else 16f),if (light) 14f else 15f,bold=!light)}
                media.artist?.let{text(c,it,labels,labels.top+(if (light) 37f else 34f),13f,quiet)}
            }
            if (exact) media.progress?.takeIf { it.isFinite() && it in 0f..1f }?.let { progress ->
                progressInk.color=0xff30343a.toInt()
                c.drawLine(732f,272f,932f,272f,progressInk)
                if (progress > 0f) {
                    progressInk.color=0xffe8d2af.toInt()
                    c.drawLine(732f,272f,732f+200f*progress,272f,progressInk)
                }
            }
            if (quietPhoto) media.progress?.takeIf { it.isFinite() && it in 0f..1f }?.let { progress ->
                val from=if (noir) 732f else 714f
                val to=if (noir) 890f else 880f
                val y=if (noir) 272f else 259f
                progressInk.color=0xff30343a.toInt()
                c.drawLine(from,y,to,y,progressInk)
                if (progress > 0f) {
                    progressInk.color=0xffe8d2af.toInt()
                    c.drawLine(from,y,from+(to-from)*progress,y,progressInk)
                }
            }
        }
        c.restoreToCount(save)
    }

    private fun chromaticNavFrame(c:Canvas,b:PlatinumHorizonLayout.Box,r:Float){
        slot.set(b.left,b.top,b.right,b.bottom)
        c.drawRoundRect(slot,r,r,backing)
        c.drawRoundRect(slot,r,r,chromaticNavEdge)
    }

    private fun centerText(c: Canvas,label: String,b: PlatinumHorizonLayout.Box,y: Float,size: Float,
                           color: Int = bright) {
        ink.textSize=size
        ink.color=color
        ink.typeface=Typeface.DEFAULT
        val width=b.right-b.left
        val measured=ink.measureText(label)
        if(measured>width)ink.textSize=(size*width/measured).coerceAtLeast(10f)
        val rendered=TextUtils.ellipsize(label,ink,width,TextUtils.TruncateAt.END).toString()
        c.drawText(rendered,b.left+(width-ink.measureText(rendered))/2f,y,ink)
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
