package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33],manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class H7FuelDoorSideTest {
    @Test fun leftRequiresRecognisedMakeAndExactH7FamilyIdentifier() {
        assertTrue(H7FuelDoorSide.leftForIdentity("Haval","H7 Vanta","AU"))
        assertTrue(H7FuelDoorSide.leftForIdentity("gwm/b11_au/b11:11"))
        assertTrue(H7FuelDoorSide.leftForIdentity("gwm_b11"))
        assertTrue(H7FuelDoorSide.leftForIdentity("GWM","HAVAL","GW35OVBPU1G091203B11"))
        assertFalse(H7FuelDoorSide.leftForIdentity("GWM","HAVAL","unverifiedModelB11"))
        assertFalse(H7FuelDoorSide.leftForIdentity("unknown","GW35OVBPU1G091203B11"))
        assertFalse(H7FuelDoorSide.leftForIdentity("GWM","H6","AU"))
        assertFalse(H7FuelDoorSide.leftForIdentity("Haval","Jolion"))
        assertFalse(H7FuelDoorSide.leftForIdentity("unknown","B11"))
        assertFalse(H7FuelDoorSide.leftForIdentity("Haval","B110","AH7"))
        assertFalse(H7FuelDoorSide.leftForIdentity(null,"generic","forced GWM"))
    }

    @Test fun markerIsALeftFacingTriangleWithGapBeforePumpAtBothScales() {
        val marker=FuelDoorMarker()
        for(scale in listOf(1,2)) {
            val bmp=Bitmap.createBitmap(32*scale,24*scale,Bitmap.Config.ARGB_8888)
            val c=Canvas(bmp)
            c.scale(scale.toFloat(),scale.toFloat())
            marker.drawLeftOfPump(c,21f,12f,5f,Color.WHITE)
            val bounds=(0 until bmp.width).filter{ x -> (0 until bmp.height).any{ y -> Color.alpha(bmp.getPixel(x,y))>120 } }
            assertTrue(bounds.first()>=13*scale)
            assertTrue(bounds.last()<20*scale)
            fun rise(x:Int)=(0 until bmp.height).count{y->Color.alpha(bmp.getPixel(x*scale,y))>120}
            assertTrue(rise(18)>rise(15))
            assertEquals(0,rise(21))
            bmp.recycle()
        }
    }
}
