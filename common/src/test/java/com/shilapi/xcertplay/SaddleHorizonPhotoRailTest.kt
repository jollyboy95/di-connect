package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.shilapi.xcertplay.host.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33],manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SaddleHorizonPhotoRailTest {
    @Test fun photoPreservesProviderAndPaintsTheStitchExactlyOnce() {
        val app=RuntimeEnvironment.getApplication()
        val art=requireNotNull(BitmapFactory.decodeResource(app.resources,R.drawable.saddle_horizon_leather_rail))
        assertEquals(1920,art.width); assertEquals(720,art.height)
        val backdrop=Color.rgb(24,89,117)
        val sample=PanoramicHorizonDashboard.Frame()
        for(w in listOf(960,1920)){
            val h=w*3/8; val s=w/960
            fun blank()=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply{eraseColor(backdrop)}
            val direct=blank(); val applied=blank(); val fallback=blank()
            val c=Canvas(direct); c.scale(s.toFloat(),s.toFloat())
            c.drawBitmap(art,null,RectF(0f,0f,960f,360f),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            SaddleHorizonDashboard(app).draw(Canvas(applied),w.toFloat(),h.toFloat(),sample,0L,null)
            SaddleHorizonDashboard(app,false).draw(Canvas(fallback),w.toFloat(),h.toFloat(),sample,0L,null)
            for(y in 239*s until 262*s)for(x in 841*s until 948*s)
                assertEquals("provider at $w/$x/$y",backdrop,applied.getPixel(x,y))
            for(y in 219*s until 304*s)for(x in 203*s until 251*s)
                assertEquals("no extra vector seam at $w/$x/$y",direct.getPixel(x,y),applied.getPixel(x,y))
            assertNotEquals(backdrop,applied.getPixel(710*s,342*s))
            assertNotEquals(backdrop,fallback.getPixel(710*s,342*s))
            assertNotEquals(applied.getPixel(710*s,342*s),fallback.getPixel(710*s,342*s))
            listOf(direct,applied,fallback).forEach(Bitmap::recycle)
        }
        art.recycle()
    }
}
