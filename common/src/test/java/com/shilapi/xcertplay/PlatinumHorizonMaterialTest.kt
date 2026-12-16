package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlatinumHorizonMaterialTest {
    @Test fun keepsProviderAreaTransparentAndBacksLiveValuesAtBothScales() {
        for (scale in listOf(1, 2)) {
            val background = Color.rgb(41, 91, 137)
            val bitmap = Bitmap.createBitmap(960 * scale, 360 * scale, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(background)
            PlatinumHorizonMaterial().draw(Canvas(bitmap), bitmap.width.toFloat(), bitmap.height.toFloat())
            for ((x, y) in listOf(80 to 160, 417 to 120, 522 to 329, 490 to 22))
                assertEquals(background, bitmap.getPixel(x * scale, y * scale))
            for ((x, y) in listOf(620 to 100, 760 to 210, 945 to 190))
                assertNotEquals(background, bitmap.getPixel(x * scale, y * scale))
        }
    }

    @Test fun distinctLiveSlotsAvoidProviderAndGear() {
        with(PlatinumHorizonLayout) {
            val slots = listOf(speed, fuel, clock, mediaArt, mediaText, arrival, turn)
            for ((index, slot) in slots.withIndex()) {
                assertFalse(slot.overlaps(providerCredit))
                assertFalse(slot.overlaps(gearClearance))
                slots.drop(index + 1).forEach { assertFalse(slot.overlaps(it)) }
                assertEquals(slot.left * 2, slot.at(1920f, 720f).left)
            }
        }
    }
}
