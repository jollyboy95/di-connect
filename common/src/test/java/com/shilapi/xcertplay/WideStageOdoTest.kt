package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WideStageOdoTest {
    @Test fun importedWideStageKeepsLiveTotalReadableAcrossMapColours() {
        val app = RuntimeEnvironment.getApplication()
        val theme = ThemePacks.parse("""{"themes":[{"id":"wide-test","name":"Wide","layout":"WIDE_STAGE"}]}""").single()
        assertTrue(theme.availableFor(ClusterConnection.ANDROID_AUTO))
        assertFalse(theme.availableFor(ClusterConnection.CARPLAY))
        val old = ClusterThemeStore.textColor(app, false)
        val outline = ClusterThemeStore.textOutline(app, false)
        val gradient = ClusterThemeStore.textGradient(app, false)
        try {
            ClusterThemeStore.saveTextFinish(app, false, 0, false)
            for (s in 1..2) {
                val w = 960*s
                val h = 360*s
                val view = ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO, preview = true)
                view.layout(0, 0, w, h)
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                for (ink in listOf(null, Color.WHITE, Color.BLACK)) {
                    ClusterThemeStore.saveTextColor(app, false, ink)
                    val background = ink ?: Color.WHITE
                    fun draw(odo: Float?): IntArray {
                        bitmap.eraseColor(background)
                        view.setSnapshot(GwmVehicleData.Snapshot(64f, "D", 72f, 480f, 22f,
                            SystemClock.elapsedRealtime(), odo))
                        view.draw(Canvas(bitmap))
                        return IntArray(w*h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
                    }
                    val empty = draw(null)
                    assertArrayEquals(empty, draw(Float.NaN))
                    val normal = draw(35500f)
                    val high = draw(1987654f)
                    assertFalse(normal.contentEquals(high))
                    var contrasting = 0
                    var face = 0
                    var outside = 0
                    for (i in normal.indices) {
                        if (normal[i] != empty[i]) {
                            if (kotlin.math.abs(Color.red(normal[i]) - Color.red(background)) > 150) contrasting++
                        }
                        // With matching ink and map, fully covered glyph pixels equal the background.
                        if (i % w / s in 242..282 && i / w / s in 313..318) {
                            if (normal[i] == (ink ?: Color.rgb(196, 211, 228))) face++
                        }
                        if (normal[i] != empty[i] || high[i] != empty[i]) {
                            if (i % w / s !in 234..370 || i / w / s !in 307..322) outside++
                        }
                    }
                    assertTrue("contrast on matching map", contrasting > 80*s*s)
                    assertTrue("ink retained", face > 0)
                    assertEquals("outside slot", 0, outside)
                }
                bitmap.recycle()
            }
        } finally {
            ClusterThemeStore.saveTextColor(app, false, old)
            ClusterThemeStore.saveTextFinish(app, false, outline, gradient)
        }
    }
}
