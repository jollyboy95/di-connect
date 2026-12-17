package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoirHorizonMaterialTest {
    @Test fun keepsProviderAreaTransparentAndBacksLiveValuesAtBothScales() {
        for (scale in listOf(1, 2)) {
            val background = Color.rgb(41, 91, 137)
            val bitmap = Bitmap.createBitmap(960 * scale, 360 * scale, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(background)
            NoirHorizonMaterial().draw(Canvas(bitmap), bitmap.width.toFloat(), bitmap.height.toFloat())
            for ((x, y) in listOf(230 to 160, 417 to 120, 610 to 301, 490 to 22))
                assertEquals(background, bitmap.getPixel(x * scale, y * scale))
            for ((x, y) in listOf(60 to 100, 760 to 210, 945 to 190))
                assertNotEquals(background, bitmap.getPixel(x * scale, y * scale))
        }
    }

    @Test fun chromaticChangesMaterialOnlyAndDefaultIsRestrained() {
        for (scale in listOf(1, 2)) {
            fun render(finish: NoirHorizonMaterial.Finish?): Bitmap {
                val bitmap = Bitmap.createBitmap(960 * scale, 360 * scale, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.rgb(41, 91, 137))
                val canvas = Canvas(bitmap)
                val material = NoirHorizonMaterial()
                if (finish == null) material.draw(canvas, bitmap.width.toFloat(), bitmap.height.toFloat())
                else material.draw(canvas, bitmap.width.toFloat(), bitmap.height.toFloat(), finish)
                return bitmap
            }
            val plain = render(null)
            val explicit = render(NoirHorizonMaterial.Finish.RESTRAINED)
            val chromatic = render(NoirHorizonMaterial.Finish.CHROMATIC)
            assertTrue(plain.sameAs(explicit))
            assertFalse(plain.sameAs(chromatic))
            with(NoirHorizonLayout) {
                val protected = listOf(map, fixedGearClearance, nextTurn, arrival, speed, fuel, clock, artwork, media)
                for (box in protected) {
                    for (y in (box.top.toInt() * scale) until (box.bottom.toInt() * scale))
                        for (x in (box.left.toInt() * scale) until (box.right.toInt() * scale))
                            assertEquals(plain.getPixel(x,y), chromatic.getPixel(x,y))
                }
            }
            for ((x,y) in listOf(119 to 86, 896 to 89, 869 to 115))
                assertNotEquals(plain.getPixel(x * scale,y * scale), chromatic.getPixel(x * scale,y * scale))
        }
    }

    @Test fun distinctLiveSlotsAvoidProviderAndGear() {
        with(NoirHorizonLayout) {
            val slots = listOf(speed, fuel, clock, artwork, media, arrival, nextTurn)
            for ((index, slot) in slots.withIndex()) {
                assertFalse(slot.overlaps(providerCredit))
                assertFalse(slot.overlaps(fixedGearClearance))
                slots.drop(index + 1).forEach { assertFalse(slot.overlaps(it)) }
                assertEquals(slot.left * 2, slot.at(1920f, 720f).left)
            }
        }
    }
}
