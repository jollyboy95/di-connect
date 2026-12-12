package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.shilapi.xcertplay.host.R
import java.util.Locale
import kotlin.math.abs

/** One gallery family, two distinct authored finishes, with no palette-only substitution. */
internal class NocturneGtDashboard(context: Context, private val green: Boolean) {
    data class Media(val title:String?,val artist:String?,val artwork:Bitmap?,val progress:Float?,val duration:Long?)
    private val stage=if(green) GREEN_STAGE else LAVENDER_STAGE
    private val chrome=ArtworkThemeOverlay(context.resources,if(green) R.drawable.nocturne_racing_green_reference_shell
        else R.drawable.nocturne_smoked_lavender_reference_shell,RectF(0f,0f,stage.width,stage.height))
    private val standard=runCatching { ResourcesCompat.getFont(context,R.font.nocturne_chakra_regular) }
        .getOrNull() ?: Typeface.create("sans-serif",Typeface.NORMAL)
    private val italic=runCatching { ResourcesCompat.getFont(context,R.font.nocturne_chakra_medium_italic) }
        .getOrNull() ?: Typeface.create(standard,Typeface.ITALIC)
    private val text=TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val inkBounds=Rect()
    private val roads=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface=standard; textSize=16f; color=Color.rgb(237,239,234)
    }
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG)
    private val imagePaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val greenArrow=RectF(748f,91f,790f,134f)
    private val lavenderArrow=RectF(53f,52f,102f,101f)
    private val lavenderCard=Path().apply {
        addRoundRect(RectF(18f,38f,250f,127f),22f,22f,Path.Direction.CW)
    }
    private val lavenderGradient=LinearGradient(24f,34f,250f,127f,
        0xe923243d.toInt(),0x9623233c.toInt(),Shader.TileMode.CLAMP)
    private val album=RectF(763f,189f,826f,253f)
    private val albumClip=Path().apply { addRoundRect(album,5f,5f,Path.Direction.CW) }
    private val destination=RectF()
    private val segmentPath=Path()
    private var lastRoad:String?=null
    private var wrapped:StaticLayout?=null
    private val white=if(green) Color.rgb(247,251,248) else Color.rgb(248,243,255)
    private val secondary=if(green) Color.rgb(218,235,222) else Color.rgb(216,205,231)

    fun draw(canvas:Canvas,width:Float,height:Float,speed:String,distance:String?,road:String?,
        hasArrow:Boolean,flow:Float?,media:Media?,readings:StandardClusterVehicleReadouts?=null,arrow:(RectF)->Unit) {
        if(!chrome.available) return
        stage.draw(canvas,width,height,decorate={chrome.draw(canvas)},live={_,_->
            // Upper-right factory warning regions end at 38.3% of display height in the
            // parked photo. Keep both live speeds below them without moving stock indicators.
            drawSpeed(canvas,speed)
            if(distance!=null || road!=null || hasArrow) {
                if(!green) {
                    fill.shader=lavenderGradient
                    canvas.drawPath(lavenderCard,fill)
                    fill.shader=null
                }
                if(hasArrow) arrow(if(green) greenArrow else lavenderArrow)
                val x=if(green) 800f else 107f
                if(distance!=null) label(canvas,distance,x,if(green) 114f else 77f,24f,
                    if(green) 88f else 128f,Paint.Align.LEFT,white)
                if(road!=null) drawRoad(canvas,road,hasDistance=distance!=null)
            }
            // Two different authored status shelves; neither competes with music or hybrid flow.
            if(green) {
                readings?.odometer?.let { label(canvas,it,870f,250f,13f,150f,Paint.Align.LEFT,secondary) }
                readings?.fuel?.let { label(canvas,it,870f,263f,11f,66f,Paint.Align.LEFT,secondary) }
                readings?.range?.let { label(canvas,it,939f,263f,11f,77f,Paint.Align.LEFT,secondary) }
            } else {
                readings?.odometer?.let { label(canvas,it,764f,184f,11.5f,92f,Paint.Align.LEFT,secondary) }
                readings?.fuel?.let { label(canvas,it,861f,184f,11.5f,59f,Paint.Align.LEFT,secondary) }
                readings?.range?.let { label(canvas,it,926f,184f,11.5f,89f,Paint.Align.LEFT,secondary) }
            }
            if(green && flow!=null) drawSegments(canvas,flow)
            if(!green && media!=null) drawMedia(canvas,media)
        })
    }

    private fun drawSpeed(canvas:Canvas,speed:String) {
        val x=if(green) 980f else 952f
        val baseline=if(green) 157f else 157f
        val minY=if(green) 108f else 115f
        text.typeface=if(green) italic else standard
        text.textSize=83f
        text.textAlign=Paint.Align.CENTER
        text.fontFeatureSettings="'tnum'"
        text.color=white
        text.getTextBounds(speed,0,speed.length,inkBounds)
        text.textSize*=minOf(1f,(baseline-minY-1f)/inkBounds.height().coerceAtLeast(1),
            134f/text.measureText(speed).coerceAtLeast(1f))
        val save=canvas.save()
        try {
            canvas.clipRect(x-74f,minY,x+74f,baseline+3f)
            canvas.drawText(speed,x,baseline,text)
        } finally { canvas.restoreToCount(save) }
        text.fontFeatureSettings=null
        label(canvas,"km/h",x,if(green) 175f else 168f,18f,68f,Paint.Align.CENTER,secondary)
    }

    private fun drawRoad(canvas:Canvas,road:String,hasDistance:Boolean) {
        if(lastRoad!=road) {
            lastRoad=road
            wrapped=StaticLayout.Builder.obtain(road,0,road.length,roads,if(green) 89 else 130)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2)
                .setIncludePad(false).setEllipsize(TextUtils.TruncateAt.END).build()
        }
        val save=canvas.save()
        canvas.translate(if(green) 778f else 107f, if(green) {
            if(hasDistance) 126f else 114f
        } else {
            if(hasDistance) 84f else 69f
        })
        wrapped?.draw(canvas)
        canvas.restoreToCount(save)
    }

    private fun drawSegments(canvas:Canvas,flow:Float) {
        val regen=flow<0f
        val progress=abs(flow).coerceIn(0f,1f)*6f
        label(canvas,if(regen) "BATTERY REGEN" else "BATTERY POWER",811f,233f,12f,102f,Paint.Align.LEFT,secondary)
        for(i in 0..5) {
            val x=916f+i*15.8f
            segmentPath.reset()
            segmentPath.moveTo(x+5f,226f); segmentPath.lineTo(x+16f,226f)
            segmentPath.lineTo(x+11f,234f); segmentPath.lineTo(x,234f); segmentPath.close()
            fill.color=Color.rgb(54,68,62)
            canvas.drawPath(segmentPath,fill)
            val share=(progress-i).coerceIn(0f,1f)
            if(share>0f) {
                val saved=canvas.save()
                canvas.clipRect(x,225f,x+16f*share,235f)
                fill.color=if(regen) Color.rgb(137,218,211) else Color.rgb(153,227,188)
                canvas.drawPath(segmentPath,fill)
                canvas.restoreToCount(saved)
            }
        }
    }

    private fun drawMedia(canvas:Canvas,media:Media) {
        media.artwork?.takeUnless { it.isRecycled }?.let { img ->
            val fit=maxOf(album.width()/img.width,album.height()/img.height)
            destination.set(album.centerX()-img.width*fit/2,album.centerY()-img.height*fit/2,
                album.centerX()+img.width*fit/2,album.centerY()+img.height*fit/2)
            val saved=canvas.save()
            canvas.clipPath(albumClip)
            canvas.drawBitmap(img,null,destination,imagePaint)
            canvas.restoreToCount(saved)
        }
        media.title?.let { label(canvas,it,841f,207f,17f,162f,Paint.Align.LEFT,white) }
        media.artist?.let { label(canvas,it,841f,226f,14f,162f,Paint.Align.LEFT,secondary) }
        media.progress?.takeIf { it.isFinite() }?.coerceIn(0f,1f)?.let { progress ->
            val start=841f
            val end=973f
            fill.color=Color.rgb(74,65,101)
            canvas.drawRoundRect(start,240f,end,243f,1.5f,1.5f,fill)
            fill.color=Color.rgb(218,186,248)
            val cursor=start+(end-start)*progress
            if(progress>0f) canvas.drawRoundRect(start,240f,cursor,243f,1.5f,1.5f,fill)
            canvas.drawCircle(cursor,241.5f,3.5f,fill)
            media.duration?.takeIf { it>0L }?.let { length ->
                fun clock(ms:Long):String {
                    val seconds=ms/1000L
                    return String.format(Locale.getDefault(),"%d:%02d",seconds/60L,seconds%60L)
                }
                label(canvas,"${clock((progress*length).toLong())}/${clock(length)}",1015f,246f,
                    10f,40f,Paint.Align.RIGHT,secondary)
            }
        }
    }

    private fun label(canvas:Canvas,v:String,x:Float,y:Float,size:Float,width:Float,
        align:Paint.Align,colour:Int) {
        text.typeface=standard; text.textSize=size; text.textAlign=align; text.color=colour
        val fitted=TextUtils.ellipsize(v,text,width,TextUtils.TruncateAt.END).toString()
        canvas.drawText(fitted,x,y,text)
    }

    companion object {
        val GREEN_STAGE=ArtworkThemeStage(1086f,279f)
        val LAVENDER_STAGE=ArtworkThemeStage(1086f,298f)
    }
}
