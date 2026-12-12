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
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.shilapi.xcertplay.host.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Exact Opal Tourer twin champagne cases; dial graphics and data are independent of the map. */
internal class OpalTourerDashboard(context: Context) {
    data class Media(val title:String?,val artist:String?,val artwork:Bitmap?,val progress:Float?)
    private val chrome=ArtworkThemeOverlay(context.resources,R.drawable.opal_tourer_reference_shell,
        RectF(0f,0f,STAGE.width,STAGE.height))
    private val face=runCatching { ResourcesCompat.getFont(context,R.font.opal_fraunces_roman) }
        .getOrNull() ?: Typeface.create("serif",Typeface.NORMAL)
    private val italic=runCatching { ResourcesCompat.getFont(context,R.font.opal_fraunces_italic) }
        .getOrNull() ?: Typeface.create(face,Typeface.ITALIC)
    private val ink=TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val metallic=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND }
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG)
    private val filteredBitmap=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fuelArc=RectF(829f,110f,955f,236f)
    private val glyph=RectF(842f,178f,864f,199f)
    private val cover=RectF(826f,243f,853f,271f)
    private val coverClip=Path().apply { addRoundRect(cover,4f,4f,Path.Direction.CW) }
    private val destination=RectF()
    private val primary=Color.rgb(251,234,206)
    private val muted=Color.rgb(225,208,181)
    private val gold=Color.rgb(255,216,152)
    private val green=Color.rgb(197,239,157)

    fun draw(canvas:Canvas,width:Float,height:Float,speed:Float?,fuel:Float?,range:Int?,
        distance:String?,road:String?,hasArrow:Boolean,media:Media?,odometer:String?=null,arrow:(RectF)->Unit) {
        if(!chrome.available) return
        STAGE.draw(canvas,width,height,decorate={chrome.draw(canvas)},live={_,_->
            drawSpeed(canvas,speed)
            if(fuel!=null) drawFuel(canvas,fuel)
            if(hasArrow) arrow(glyph)
            // Keep the next-turn distance readable without squeezing the street into its tail.
            distance?.takeIf { it.isNotBlank() }?.let {
                label(canvas,it,868f,190f,14f,72f,Paint.Align.LEFT,primary,540)
            }
            road?.takeIf { it.isNotBlank() }?.let {
                val baseline=if(distance.isNullOrBlank() && !hasArrow) 193f else 206f
                label(canvas,it,892f,baseline,12.5f,103f,Paint.Align.CENTER,muted,500)
            }
            if(range!=null) label(canvas,"$range km",892f,232f,22f,130f,Paint.Align.CENTER,primary,570,true)
            if(media!=null) drawMedia(canvas,media)
            drawFooter(canvas,fuel,range)
            odometer?.let { label(canvas,it,339f,302f,14f,139f,Paint.Align.LEFT,muted,540) }
        })
    }

    private fun drawSpeed(canvas:Canvas,speed:Float?) {
        // Preserve the shipped 0–180 km/h calibration; condensed angular endpoints keep
        // live needle/ticks out of the real stock speed-limit and assistance marks.
        for(value in 0..180 step 5) {
            val angle=dialAngle(value.toFloat())
            val major=value%30==0
            metallic.color=if(major) muted else Color.rgb(119,110,96)
            metallic.strokeWidth=if(major) 1.45f else .65f
            radial(canvas,angle,if(major) 116f else 123f,131f)
            if(major) label(canvas,value.toString(),171f+x(angle,106f),170f+y(angle,106f)+5f,
                16f,36f,Paint.Align.CENTER,muted,500,true)
        }
        if(speed!=null) {
            val angle=dialAngle(speed)
            metallic.color=gold
            metallic.strokeWidth=2.6f
            radial(canvas,angle,70f,121f)
            canvas.drawCircle(171f+x(angle,121f),170f+y(angle,121f),2.2f,metallic)
        }
        label(canvas,speed?.roundToInt()?.toString() ?: "—",168f,195f,78f,144f,
            Paint.Align.CENTER,primary,590,true,shrink=true)
        label(canvas,"km/h",169f,222f,20f,75f,Paint.Align.CENTER,primary,500,true)
    }

    private fun drawFuel(canvas:Canvas,fuel:Float) {
        // This is fuel percentage, never the unsupported sample EV battery percentage.
        metallic.style=Paint.Style.STROKE
        metallic.color=Color.rgb(68,79,63)
        metallic.strokeWidth=4.5f
        canvas.drawArc(fuelArc,196f,146f,false,metallic)
        if(fuel>0f) {
            metallic.color=green
            canvas.drawArc(fuelArc,196f,146f*fuel/100f,false,metallic)
        }
        metallic.style=Paint.Style.FILL
        label(canvas,"FUEL",892f,143f,15f,70f,Paint.Align.CENTER,muted,500)
        label(canvas,"${fuel.roundToInt()}%",892f,166f,26f,78f,Paint.Align.CENTER,primary,600,true)
    }

    private fun drawFooter(canvas:Canvas,fuel:Float?,range:Int?) {
        // Never reproduce the source's fixed READY/battery icons. Existing vehicle indicators
        // remain owned by the car; the right footer echoes only genuine fuel/range.
        if(fuel!=null) for(i in 0..3) {
            val left=606f+i*17f
            fill.color=Color.rgb(49,45,41)
            canvas.drawRoundRect(left,295f,left+13f,301f,1.5f,1.5f,fill)
            val fraction=(fuel/25f-i).coerceIn(0f,1f)
            if(fraction>0f) {
                fill.color=gold
                canvas.drawRoundRect(left,295f,left+13f*fraction,301f,1.5f,1.5f,fill)
            }
        }
        if(range!=null) label(canvas,"$range km",687f,303f,13f,72f,Paint.Align.LEFT,muted,510)
    }

    /** Retain the shipped optional music information without filling the stock-status edge. */
    private fun drawMedia(canvas:Canvas,media:Media) {
        media.artwork?.takeUnless { it.isRecycled }?.let { b ->
            val s=maxOf(cover.width()/b.width,cover.height()/b.height)
            destination.set(cover.centerX()-b.width*s/2,cover.centerY()-b.height*s/2,
                cover.centerX()+b.width*s/2,cover.centerY()+b.height*s/2)
            val save=canvas.save()
            canvas.clipPath(coverClip)
            canvas.drawBitmap(b,null,destination,filteredBitmap)
            canvas.restoreToCount(save)
        }
        media.title?.let { label(canvas,it,860f,255f,12f,87f,Paint.Align.LEFT,primary,570) }
        media.artist?.let { label(canvas,it,860f,271f,11f,87f,Paint.Align.LEFT,muted,470) }
        media.progress?.takeIf { it.isFinite() }?.coerceIn(0f,1f)?.let { done ->
            fill.color=Color.rgb(65,59,51)
            canvas.drawRoundRect(861f,276f,938f,278f,1f,1f,fill)
            fill.color=gold
            if(done>0f) canvas.drawRoundRect(861f,276f,861f+77f*done,278f,1f,1f,fill)
        }
    }

    private fun label(canvas:Canvas,v:String,x:Float,baseline:Float,size:Float,width:Float,
        align:Paint.Align,color:Int,weight:Int,slanted:Boolean=false,shrink:Boolean=false) {
        ink.typeface=if(slanted) italic else face
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) ink.setFontVariationSettings("'wght' $weight")
        ink.textSize=size; ink.textAlign=align; ink.color=color
        if(shrink) ink.textSize*=minOf(1f,width/ink.measureText(v).coerceAtLeast(1f))
        val fitted=if(shrink) v else TextUtils.ellipsize(v,ink,width,TextUtils.TruncateAt.END).toString()
        canvas.drawText(fitted,x,baseline,ink)
    }

    private fun radial(canvas:Canvas,angle:Float,inner:Float,outer:Float) {
        canvas.drawLine(171f+x(angle,inner),170f+y(angle,inner),171f+x(angle,outer),
            170f+y(angle,outer),metallic)
    }

    private fun x(angle:Float,radius:Float)=cos(angle*PI/180).toFloat()*radius
    private fun y(angle:Float,radius:Float)=sin(angle*PI/180).toFloat()*radius

    companion object {
        val STAGE=ArtworkThemeStage(1024f,331f)
        fun dialAngle(speed:Float)=149f+242f*(speed.coerceIn(0f,180f)/180f)
    }
}
