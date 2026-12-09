package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import java.io.ByteArrayOutputStream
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
@Config(sdk = [33], manifest = Config.NONE, qualifiers = "en")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GwmAndroidAutoHudRenderTest {
    @Test fun roundaboutUsesItsExitNumberAndNormalTurnsKeepTheirDirections() {
        val view = GwmAndroidAutoHeadUpView(RuntimeEnvironment.getApplication())
        view.setAnchor(GwmAndroidAutoHeadUpView.Anchor.CENTRE)
        view.setArrivalText("10:31 AM")
        view.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 480, 240)
        fun render(icon: Int, exit: Int): Bitmap {
            view.setGuidance(ClusterTurnGuidance(icon, exit, 300, "Next road"))
            return Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        val first = render(17, 1)
        val second = render(17, 2)
        var changed = 0
        for (y in 96 until 160) for (x in 0 until 60) {
            if (first.getPixel(x, y) != second.getPixel(x, y)) changed++
        }
        assertTrue("Exit 1 and exit 2 must not share a fixed right-turn symbol", changed > 0)
        for (y in 0 until 240) for (x in 0 until 480) {
            if (x >= 120 || y < 100 || y >= 188) assertEquals(0, Color.alpha(second.getPixel(x, y)))
        }
        val output = File("build/reports/gwm-cluster").apply { mkdirs() }
        File(output, "android-auto-hud-roundabout-exit2.png").outputStream().use {
            second.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        render(2, 0).recycle()
        assertEquals(com.shilapi.xcertplay.host.R.drawable.ic_turn_card_turn_left,
            org.robolectric.util.ReflectionHelpers.getField<Int>(view, "glyphRes").toInt())
        render(3, 0).recycle()
        assertEquals(com.shilapi.xcertplay.host.R.drawable.ic_turn_card_turn_right,
            org.robolectric.util.ReflectionHelpers.getField<Int>(view, "glyphRes").toInt())
        first.recycle()
        second.recycle()
    }

    @Test fun fallbackHasNoInventedDirectionAndReturnsWhenProviderArtClears() {
        val view = GwmAndroidAutoHeadUpView(RuntimeEnvironment.getApplication()).apply {
            setAnchor(GwmAndroidAutoHeadUpView.Anchor.LEFT)
            setArrivalText("10:31 AM")
            measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY))
            layout(0, 0, 480, 240)
        }
        fun render(icon: Int, exit: Int): Bitmap {
            view.setGuidance(ClusterTurnGuidance(icon, exit, 300, "Next road"))
            return Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        val first = render(17, 1)
        val reversed = render(18, 1)
        val unknown = render(17, 0)
        val tenth = render(17, 10)
        val sourceArt = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        sourceArt.eraseColor(Color.MAGENTA)
        val bytes = ByteArrayOutputStream().use {
            assertTrue(sourceArt.compress(Bitmap.CompressFormat.PNG, 100, it))
            it.toByteArray()
        }
        sourceArt.recycle()
        view.setRoundaboutImage(bytes)
        val supplied = render(17, 1)
        view.setRoundaboutImage(null)
        val cleared = render(17, 0)
        try {
            assertTrue("Neither circulation direction is inferred by the neutral fallback", first.sameAs(reversed))
            assertTrue("Missing exit number differs from a numbered exit", !first.sameAs(unknown))
            assertTrue("A two-digit exit remains distinct from an unknown number", !tenth.sameAs(unknown))
            assertEquals("Provider art takes precedence", Color.MAGENTA, supplied.getPixel(27, 132))
            assertTrue("Reroute with no art restores the neutral cue", cleared.sameAs(unknown))
            for (bitmap in listOf(first, unknown, tenth, supplied)) {
                for (y in 0 until 240) for (x in 0 until 480) {
                    if (x >= 120 || y < 100 || y >= 188) {
                        assertEquals("Outside navigation aperture at $x,$y", 0, Color.alpha(bitmap.getPixel(x, y)))
                    }
                }
            }
            val output = File("build/reports/gwm-cluster").apply { mkdirs() }
            for ((suffix, image) in listOf("exit1" to first, "unknown" to unknown, "exit10" to tenth)) {
                File(output, "android-auto-hud-roundabout-$suffix.png").outputStream().use {
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
        } finally {
            listOf(first, reversed, unknown, tenth, supplied, cleared).forEach(Bitmap::recycle)
        }
    }

    @Test fun formattedArrivalFitsTheMeasuredCarPlayHudWindow() {
        val view = GwmAndroidAutoHeadUpView(RuntimeEnvironment.getApplication())
        view.setAnchor(GwmAndroidAutoHeadUpView.Anchor.LEFT)
        view.setArrivalText("10:31 AM")
        view.setGuidance(ClusterTurnGuidance(3, 0, 300, "Next road"))
        view.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 480, 240)
        val bitmap = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        view.draw(Canvas(bitmap))
        var arrivalPixels = 0
        for (y in 0 until 240) for (x in 0 until 480) {
            val alpha = Color.alpha(bitmap.getPixel(x, y))
            if (x >= 120 || y < 100 || y >= 188) assertEquals("Outside HUD aperture $x,$y", 0, alpha)
            if (y in 160..191 && alpha > 0) arrivalPixels++
        }
        assertTrue("Formatted ETA must draw the second row", arrivalPixels > 30)
        val output = File("build/reports/gwm-cluster").apply { mkdirs() }
        File(output, "android-auto-hud-480x240.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        view.setArrivalText(null)
        view.setGuidance(null)
        bitmap.eraseColor(Color.TRANSPARENT)
        view.draw(Canvas(bitmap))
        assertEquals(0, Color.alpha(bitmap.getPixel(60, 170)))
        bitmap.recycle()
    }

    @Test fun missingTripKilometresUseTheSameArrivalLayoutAsWhenTheSettingIsOff() {
        val context = RuntimeEnvironment.getApplication()
        val original = AndroidAutoHudLayout.showRemainingDistance(AndroidAutoHudLayout.preferences(context))
        val view = GwmAndroidAutoHeadUpView(context).apply {
            setAnchor(GwmAndroidAutoHeadUpView.Anchor.LEFT)
            setArrivalText("10:31 AM")
            layout(0, 0, 480, 240)
        }
        fun render(show: Boolean, remaining: Long?): Bitmap {
            AndroidAutoHudLayout.saveShowRemainingDistance(context, show)
            view.setGuidance(ClusterTurnGuidance(3, 0, 300, "Next road", remainingMeters = remaining))
            return Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        val captures = mutableListOf<Bitmap>()
        try {
            fun capture(show: Boolean, remaining: Long?) = render(show, remaining).also { captures.add(it) }
            val clean = capture(false, 16_000L)
            assertTrue(clean.sameAs(capture(true, null)))
            assertTrue(clean.sameAs(capture(true, 0L)))
            assertTrue(clean.sameAs(capture(true, -1L)))
            assertTrue(!clean.sameAs(capture(true, 16_000L)))
        } finally {
            AndroidAutoHudLayout.saveShowRemainingDistance(context, original)
            captures.forEach(Bitmap::recycle)
        }
    }

    @Test fun cleanAndTouringKeepTheirTextInsideTheH7Aperture() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = AndroidAutoHudLayout.preferences(context)
        // Simulate an installation upgrading from a version without this preference.
        prefs.edit().clear().commit()
        fun createHud() = GwmAndroidAutoHeadUpView(context).apply {
            setAnchor(GwmAndroidAutoHeadUpView.Anchor.LEFT)
            setArrivalText("10:31 AM")
            setGuidance(ClusterTurnGuidance(3, 0, 300, "Test road", remainingMeters = 18_400L))
            measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY))
            layout(0, 0, 480, 240)
        }
        var view = createHud()
        val output = File("build/reports/gwm-cluster").apply { mkdirs() }
        fun render(name: String): Bitmap {
            val bitmap = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            for (y in 0 until 240) for (x in 0 until 480) {
                if (x >= 120 || y < 100 || y >= 188) assertEquals("Outside $name HUD aperture $x,$y", 0, Color.alpha(bitmap.getPixel(x, y)))
            }
            File(output, "android-auto-hud-$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            return bitmap
        }
        // The default matches the existing Touring layout.
        val touring = render("touring")
        AndroidAutoHudLayout.saveShowRemainingDistance(context, false)
        val clean = render("clean")
        try {
            var footerDifferences = 0
            for (y in 100 until 162) for (x in 0 until 120) {
                assertEquals("The next-turn cue must not change", touring.getPixel(x, y), clean.getPixel(x, y))
            }
            for (y in 162 until 188) for (x in 0 until 120) {
                if (touring.getPixel(x, y) != clean.getPixel(x, y)) footerDifferences++
            }
            assertTrue("The clean footer should differ from Touring", footerDifferences > 20)
            // A freshly-created HUD should pick up the saved preference without a new maneuver.
            view = createHud()
            val reopened = render("clean-reopened")
            try {
                assertTrue("Reopened HUD should retain Clean", reopened.sameAs(clean))
            } finally {
                reopened.recycle()
            }
            AndroidAutoHudLayout.saveShowRemainingDistance(context, true)
            val restored = render("touring-restored")
            try {
                assertTrue("Turning the setting back on should restore Touring", restored.sameAs(touring))
            } finally {
                restored.recycle()
            }
        } finally {
            touring.recycle()
            clean.recycle()
            prefs.edit().clear().commit()
        }
    }

    @Test fun withoutArrivalTheArrowAndDistanceFillTheWindow() {
        val view = GwmAndroidAutoHeadUpView(RuntimeEnvironment.getApplication())
        view.setAnchor(GwmAndroidAutoHeadUpView.Anchor.LEFT)
        view.setGuidance(ClusterTurnGuidance(3, 0, 300, ""))
        view.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 480, 240)
        val bitmap = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        view.draw(Canvas(bitmap))
        var top = 240; var bottom = 0
        for (y in 0 until 240) for (x in 0 until 480) {
            val alpha = Color.alpha(bitmap.getPixel(x, y))
            if (x >= 120 || y < 100 || y >= 188) assertEquals("Outside HUD aperture $x,$y", 0, alpha)
            if (alpha > 0) { top = minOf(top, y); bottom = maxOf(bottom, y) }
        }
        assertTrue("arrow and distance should use most of the window height, used ${bottom - top}", bottom - top > 60)
        bitmap.recycle()
    }
}

