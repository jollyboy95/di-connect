package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.shilapi.xcertplay.host.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Approved Touring Chrono dial, with true speed movement over a calibrated 0–260 km/h scale. */
internal class TouringChronoDashboard(context: Context) {
    private val chrome=ArtworkThemeOverlay(context.resources,R.drawable.touring_chrono_reference_shell,
        RectF(0f,0f,STAGE.width,STAGE.height))
    private val fixedChrome=ArtworkThemeOverlay(context.resources,R.drawable.touring_chrono_fixed_chrome,
        RectF(0f,0f,STAGE.width,STAGE.height))
    private val roundDial=ArtworkThemeOverlay(context.resources,R.drawable.touring_chrono_round_dial,
        RectF(0f,0f,STAGE.width,STAGE.height))
    private val face=runCatching { ResourcesCompat.getFont(context,R.font.touring_chrono_rajdhani) }
        .getOrNull() ?: Typeface.create("sans-serif-condensed",Typeface.NORMAL)
    private val speedFace=Typeface.create(face,Typeface.ITALIC)
    private val ink=TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val roads=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface=face; textSize=15f; color=Color.rgb(232,230,224)
    }
    private val tick=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND }
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG)
    private val arc=RectF(CX-132f,CY-132f,CX+132f,CY+132f)
    private val wedge=Path().apply {
        moveTo(862f,126f); lineTo(1007f,126f); quadTo(1018f,127f,1018f,140f)
        lineTo(1018f,225f); lineTo(868f,225f); quadTo(856f,224f,861f,207f)
        lineTo(864f,140f); quadTo(869f,126f,862f,126f); close()
    }
    private val wedgeShade=LinearGradient(850f,126f,1008f,226f,
        0xed191e26.toInt(),0xdd10131a.toInt(),Shader.TileMode.CLAMP)
    private val arrowBox=RectF(878f,143f,915f,183f)
    private val amber=Color.rgb(249,182,82)
    private val white=Color.rgb(246,243,236)
    private val secondary=Color.rgb(212,211,208)
    private var lastRoad:String?=null
    private var wrapped:StaticLayout?=null

    fun draw(canvas:Canvas,width:Float,height:Float,speed:Float?,range:Float?,
        distance:String?,road:String?,hasArrow:Boolean,readings:StandardClusterVehicleReadouts?=null,arrow:(RectF)->Unit) {
        if(!chrome.available || width<=0f || height<=0f) return
        val fit=dialFit(width,height)
        val compensate=(fit.first<.995f || fit.second<.995f) && fixedChrome.available && roundDial.available
        // Keep the full-size approved shell, map opening and side cards. Only the
        // circular instrument is compensated, with a single identical transform on
        // its engraved bezel, live needle, numbers, and in-dial readouts.
        STAGE.draw(canvas,width,height,decorate={
            if(compensate) fixedChrome.draw(canvas) else chrome.draw(canvas)
        },live={_,_->
            val save=canvas.save()
            try {
                if(compensate) {
                    canvas.scale(fit.first,fit.second,CX,CY)
                    roundDial.draw(canvas)
                }
                dial(canvas,speed?.takeIf { it.isFinite() && it>=0f })
                readings?.odometer?.let { label(canvas,it,CX,226f,14f,132f,Paint.Align.CENTER,secondary) }
                readings?.fuel?.let { label(canvas,it,CX,245f,15f,98f,Paint.Align.CENTER,secondary) }
            } finally { canvas.restoreToCount(save) }
            if(range!=null) {
                // The photographed speed-limit / assist row begins around x83 in this artboard.
                // The left mini-readout gives actual generic vehicle range, not an invented EV value.
                label(canvas,"${range.roundToInt()} km",51f,273f,17f,59f,Paint.Align.CENTER,white)
            }
            if(hasArrow || distance!=null || road!=null) {
                fill.shader=wedgeShade
                canvas.drawPath(wedge,fill)
                fill.shader=null
                if(hasArrow) arrow(arrowBox)
                if(distance!=null) label(canvas,distance,924f,162f,24f,78f,Paint.Align.LEFT,white)
                if(road!=null) {
                    if(lastRoad!=road) {
                        lastRoad=road
                        wrapped=StaticLayout.Builder.obtain(road,0,road.length,roads,88)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2)
                            .setIncludePad(false).setEllipsize(TextUtils.TruncateAt.END).build()
                    }
                    val saved=canvas.save()
                    canvas.translate(917f,if(distance==null) 153f else 171f)
                    wrapped?.draw(canvas)
                    canvas.restoreToCount(saved)
                }
            }
        })
    }

    private fun dial(canvas:Canvas,speed:Float?) {
        // Angle and labels are calibrated against the same uniform scale, rather than
        // driving the mock artwork's uneven sample numbers or using a made-up reading.
        for(value in 0..260 step 10) {
            val theta=dialAngle(value.toFloat())
            val major=value%20==0
            tick.strokeWidth=if(major) 1.65f else .8f
            tick.color=if(major) 0xfff1eee7.toInt() else 0xff9d9b96.toInt()
            polarLine(canvas,theta,if(major) 115f else 122f,130f,tick)
            if(major) {
                val (x,y)=point(theta,104f)
                label(canvas,value.toString(),x,y+5f,17f,39f,Paint.Align.CENTER,white)
            }
        }
        if(speed!=null) {
            val theta=dialAngle(speed)
            tick.color=amber; tick.strokeWidth=3.8f; tick.style=Paint.Style.STROKE
            if(theta>START) canvas.drawArc(arc,START,theta-START,false,tick)
            tick.style=Paint.Style.FILL
            tick.strokeWidth=3f
            polarLine(canvas,theta,46f,116f,tick)
            val (x,y)=point(theta,116f)
            canvas.drawCircle(x,y,3.5f,tick)
        }
        // Numeric readout still represents the received speed if it exceeds the finite dial scale.
        val value=speed?.roundToInt()?.toString() ?: "—"
        ink.typeface=speedFace
        ink.textSize=65f
        ink.textAlign=Paint.Align.CENTER
        ink.color=white
        ink.fontFeatureSettings="'tnum'"
        ink.textSize*=minOf(1f,124f/ink.measureText(value).coerceAtLeast(1f))
        canvas.drawText(value,CX,183f,ink)
        ink.fontFeatureSettings=null
        label(canvas,"km/h",CX,205f,17f,60f,Paint.Align.CENTER,secondary)
    }

    private fun polarLine(canvas:Canvas,theta:Float,inner:Float,outer:Float,p:Paint) {
        val rad=theta*PI/180
        val x=cos(rad).toFloat()
        val y=sin(rad).toFloat()
        canvas.drawLine(CX+inner*x,CY+inner*y,CX+outer*x,CY+outer*y,p)
    }

    private fun point(theta:Float,radius:Float):Pair<Float,Float> {
        val rad=theta*PI/180
        return CX+radius*cos(rad).toFloat() to CY+radius*sin(rad).toFloat()
    }

    private fun label(canvas:Canvas,value:String,x:Float,y:Float,size:Float,width:Float,
        align:Paint.Align,colour:Int) {
        ink.typeface=face; ink.textSize=size; ink.textAlign=align; ink.color=colour
        val visible=TextUtils.ellipsize(value,ink,width,TextUtils.TruncateAt.END).toString()
        canvas.drawText(visible,x,y,ink)
    }

    companion object {
        val STAGE=ArtworkThemeStage(1024f,326f)
        const val CX=236f
        const val CY=162f
        fun dialFit(displayWidth:Float,displayHeight:Float):Pair<Float,Float> {
            val sx=displayWidth/STAGE.width
            val sy=displayHeight/STAGE.height
            if(sx<=0f || sy<=0f) return 1f to 1f
            val unit=minOf(sx,sy)
            return unit/sx to unit/sy
        }
        const val START=147f
        const val SWEEP=246f
        fun dialAngle(speed:Float):Float=START+SWEEP*(speed.coerceIn(0f,260f)/260f)
    }
}
