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
import java.util.Locale

/** Panorama's continuous original surround and broad map, with separate live lower instruments. */
internal class PanoramaGtDashboard(context: Context) {
    data class Media(val title:String?,val artist:String?,val artwork:Bitmap?,val progress:Float?,val duration:Long?)
    private val chrome=ArtworkThemeOverlay(context.resources,R.drawable.panorama_gt_reference_shell,
        RectF(0f,0f,STAGE.width,STAGE.height))
    private val face=runCatching { ResourcesCompat.getFont(context,R.font.panorama_rubik_regular) }
        .getOrNull() ?: Typeface.create("sans-serif",Typeface.NORMAL)
    private val italic=runCatching { ResourcesCompat.getFont(context,R.font.panorama_rubik_italic) }
        .getOrNull() ?: Typeface.create(face,Typeface.ITALIC)
    private val text=TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val image=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG)
    private val cover=RectF(194f,211f,260f,279f)
    private val path=Path().apply { addRoundRect(cover,6f,6f,Path.Direction.CW) }
    private val target=RectF()
    private val arrowBox=RectF(692f,204f,717f,226f)
    private val pale=Color.rgb(253,243,221)
    private val muted=Color.rgb(219,210,193)
    private val warm=Color.rgb(243,218,168)

    fun draw(canvas:Canvas,width:Float,height:Float,speed:String,distance:String?,road:String?,
        hasArrow:Boolean,fuel:Int?,range:Int?,media:Media?,odometer:String?=null,fuelSymbol:()->Unit,arrow:(RectF)->Unit) {
        if(!chrome.available) return
        STAGE.draw(canvas,width,height,decorate={chrome.draw(canvas)},live={sx,sy->
            // Keep the OEM lower centre READY territory and upper lamp/gear rail clear.
            canvas.withUniformInstrumentScale(sx,sy,514f,268f) {
                label(canvas,speed,514f,268f,77f,169f,Paint.Align.CENTER,pale,650,true,true)
                label(canvas,"km/h",513f,283f,17f,85f,Paint.Align.CENTER,pale,500,true)
            }
            if (hasArrow) arrow(arrowBox)
            val cue=listOfNotNull(distance,road).joinToString("  ·  ")
            if(cue.isNotBlank()) label(canvas,cue,725f,222f,14f,221f,Paint.Align.LEFT,pale,520)
            // The artwork depicts EV state of charge. H7's verified data here is fuel percentage
            // and generic estimated range; never label fuel as EV or infer SOC from battery amps.
            if(fuel!=null) {
                label(canvas,"FUEL",744f,246f,15f,75f,Paint.Align.CENTER,muted,500)
                label(canvas,"$fuel%",744f,270f,23f,87f,Paint.Align.CENTER,pale,620)
            }
            if(range!=null) {
                fuelSymbol()
                label(canvas,"$range km",891f,270f,23f,112f,Paint.Align.CENTER,pale,620)
            }
            if(media!=null) drawMedia(canvas,media)
            odometer?.let { label(canvas,it,269f,288f,14f,150f,Paint.Align.LEFT,muted,530) }
        })
    }

    private fun drawMedia(canvas:Canvas,media:Media) {
        // The original left cover would overlay the lower-left speed-limit/assist pair.
        // Keep the real media as a contained tray, shifted only beyond their padded area.
        media.artwork?.takeUnless { it.isRecycled }?.let { bitmap ->
            val s=maxOf(cover.width()/bitmap.width,cover.height()/bitmap.height)
            target.set(cover.centerX()-bitmap.width*s/2,cover.centerY()-bitmap.height*s/2,
                cover.centerX()+bitmap.width*s/2,cover.centerY()+bitmap.height*s/2)
            val state=canvas.save()
            canvas.clipPath(path)
            canvas.drawBitmap(bitmap,null,target,image)
            canvas.restoreToCount(state)
        }
        media.title?.let { label(canvas,it,269f,230f,17f,142f,Paint.Align.LEFT,pale,620) }
        media.artist?.let { label(canvas,it,269f,251f,14f,140f,Paint.Align.LEFT,muted,400) }
        media.progress?.takeIf { it.isFinite() }?.coerceIn(0f,1f)?.let { done ->
            fill.color=Color.rgb(73,69,65)
            canvas.drawRoundRect(270f,267f,343f,270f,1.5f,1.5f,fill)
            fill.color=warm
            if(done>0f) canvas.drawRoundRect(270f,267f,270f+73f*done,270f,1.5f,1.5f,fill)
            media.duration?.takeIf { it>0L }?.let { duration ->
                fun clock(ms:Long):String {
                    val secs=ms/1000L
                    return String.format(Locale.getDefault(),"%d:%02d",secs/60,secs%60)
                }
                label(canvas,"${clock((duration*done).toLong())} / ${clock(duration)}",351f,271f,11f,
                    60f,Paint.Align.LEFT,muted,450)
            }
        }
    }

    private fun label(canvas:Canvas,value:String,x:Float,base:Float,size:Float,maxWidth:Float,
        align:Paint.Align,colour:Int,weight:Int,slanted:Boolean=false,shrink:Boolean=false) {
        text.typeface=if(slanted) italic else face
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) text.setFontVariationSettings("'wght' $weight")
        text.textSize=size; text.textAlign=align; text.color=colour
        if(shrink) text.textSize*=minOf(1f,maxWidth / text.measureText(value).coerceAtLeast(1f))
        val rendered=if(shrink) value else TextUtils.ellipsize(value,text,maxWidth,TextUtils.TruncateAt.END).toString()
        canvas.drawText(rendered,x,base,text)
    }

    companion object { val STAGE=ArtworkThemeStage(1024f,320f) }
}
