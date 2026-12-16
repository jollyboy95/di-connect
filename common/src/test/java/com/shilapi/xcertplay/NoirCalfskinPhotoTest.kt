package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import com.shilapi.xcertplay.host.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoirCalfskinPhotoTest {
    @Test fun photoFollowsOnlyExistingHousingsAtBothSizes() {
        val skin = BitmapFactory.decodeResource(RuntimeEnvironment.getApplication().resources, R.drawable.noir_calfskin)
        val report = File("build/reports/noir-calfskin").apply { mkdirs() }
        for (scale in listOf(1, 2)) for (finish in NoirHorizonMaterial.Finish.entries) {
            fun render(photo: Bitmap?): Bitmap {
                val target = Bitmap.createBitmap(960 * scale, 360 * scale, Bitmap.Config.ARGB_8888)
                NoirHorizonMaterial(photo).draw(Canvas(target), target.width.toFloat(), target.height.toFloat(), finish)
                return target
            }
            val before = render(null)
            val after = render(skin)
            var changes = 0
            val left = NoirHorizonLayout.map.left.toInt() * scale
            val right = NoirHorizonLayout.map.right.toInt() * scale
            val top = NoirHorizonLayout.map.top.toInt() * scale
            val bottom = NoirHorizonLayout.map.bottom.toInt() * scale
            for (y in 0 until before.height) for (x in 0 until before.width) {
                val a = before.getPixel(x,y)
                val b = after.getPixel(x,y)
                if (a == b) continue
                assertEquals(Color.alpha(a), Color.alpha(b))
                assertTrue(!(x in left until right && y in top until bottom))
                changes++
            }
            assertTrue(changes > 12000 * scale * scale)
            fun save(bitmap: Bitmap, label: String) {
                File(report, "${finish.name.lowercase()}-${960 * scale}-$label.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            save(before, "before")
            save(after, "photo")
        }
    }
}
