package com.shilapi.xcertplay
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import android.graphics.*
@RunWith(RobolectricTestRunner::class) @Config(sdk=[33],manifest=Config.NONE) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassFuelTest {
    @Test fun onlyConfirmedH7WithLiveFuelGetsAnArrowClearOfStockSigns() {
        val app = RuntimeEnvironment.getApplication()
        val maker = android.os.Build.MANUFACTURER
        val model = android.os.Build.MODEL
        try {
            for (s in 1..2) {
                val w = 960 * s
                val h = 360 * s
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val glass = requireNotNull(ClusterThemes.byId("glass"))
                for (known in listOf(true, false)) {
                    org.robolectric.shadows.ShadowBuild.setManufacturer(if (known) "Haval" else "Unknown")
                    org.robolectric.shadows.ShadowBuild.setModel(if (known) "H7" else "Other")
                    val view = ClusterThemeFrame.create(app, glass, ClusterConnection.CARPLAY) as GwmClusterHudView
                    view.layout(0, 0, w, h)
                    fun draw(level: Float?): IntArray {
                        view.setSnapshot(GwmVehicleData.Snapshot(388f, "D", level, 3000f, 22f,
                            android.os.SystemClock.elapsedRealtime(), 1987654f))
                        bmp.eraseColor(Color.BLACK)
                        view.draw(Canvas(bmp))
                        return IntArray(w*h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
                    }
                    val blank = draw(null)
                    for (level in listOf(0f, 100f, Float.NaN, -1f, 101f)) {
                        val actual = draw(level)
                        if (level !in 0f..100f) {
                            assertArrayEquals(blank, actual)
                            continue
                        }
                        var marker = 0
                        var pump = 0
                        for (i in actual.indices) if (actual[i] != blank[i]) {
                            val x = i % w / s
                            val y = i / w / s
                            assertTrue("fuel bounds $x,$y", y in 298..318 && x in 228..339)
                            if (known) {
                                assertTrue("stock sign zone", x > 233)
                                if (x in 240..247) marker++
                                if (x in 249..263) pump++
                            } else {
                                if (x in 219..227) marker++
                                if (x in 229..244) pump++
                            }
                        }
                        assertTrue(pump > 12*s*s)
                        if (known) assertTrue(marker > 8*s*s) else assertEquals(0, marker)
                    }
                }
                bmp.recycle()
            }
        } finally {
            org.robolectric.shadows.ShadowBuild.setManufacturer(maker)
            org.robolectric.shadows.ShadowBuild.setModel(model)
        }
    }
}
