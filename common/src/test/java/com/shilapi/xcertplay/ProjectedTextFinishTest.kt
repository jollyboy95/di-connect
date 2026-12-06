package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProjectedTextFinishTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val clusterColor = Color.rgb(28, 96, 160)

    @Test fun settingsOnlyStyleMatchingTextOnTheChosenDisplay() {
        ClusterThemeStore.saveTextColor(context, hud = false, color = clusterColor)
        ClusterThemeStore.saveTextFinish(context, hud = false, outline = 3, gradient = true)
        val cluster = textPaint(clusterColor)
        assertFalse(plain(cluster).sameAs(styled(cluster, hud = false)))
        assertTrue(plain(cluster).sameAs(styled(cluster, hud = true)))

        val differentGlyphColor = textPaint(Color.MAGENTA)
        assertTrue(plain(differentGlyphColor).sameAs(styled(differentGlyphColor, hud = false)))

        ClusterThemeStore.saveTextColor(context, hud = true, color = Color.rgb(18, 52, 84))
        ClusterThemeStore.saveTextFinish(context, hud = true, outline = 0, gradient = true)
        val liftedHudColor = textPaint(HudThemeStyle.lift(Color.rgb(18, 52, 84)))
        assertFalse(plain(liftedHudColor).sameAs(styled(liftedHudColor, hud = true)))
        assertTrue(plain(liftedHudColor).sameAs(styled(liftedHudColor, hud = false)))
    }

    @Test fun disabledFinishAndExistingShadersKeepTheirOriginalRendering() {
        ClusterThemeStore.saveTextColor(context, hud = false, color = clusterColor)
        ClusterThemeStore.saveTextFinish(context, hud = false, outline = 0, gradient = false)
        val paint = textPaint(clusterColor)
        assertTrue(plain(paint).sameAs(styled(paint, hud = false)))

        ClusterThemeStore.saveTextFinish(context, hud = false, outline = 3, gradient = true)
        val shader = LinearGradient(0f, 0f, 0f, BASELINE, Color.RED, Color.GREEN, Shader.TileMode.CLAMP)
        paint.shader = shader
        assertTrue(plain(paint).sameAs(styled(paint, hud = false)))
        assertSame(shader, paint.shader)
    }

    @Test fun outlineAndGradientCanBeUsedSeparatelyWithoutMutatingTheSharedPaint() {
        ClusterThemeStore.saveTextColor(context, hud = false, color = clusterColor)
        val paint = textPaint(clusterColor)
        val plain = plain(paint)

        ClusterThemeStore.saveTextFinish(context, hud = false, outline = 3, gradient = false)
        val outlined = styled(paint, hud = false)
        assertFalse(plain.sameAs(outlined))

        ClusterThemeStore.saveTextFinish(context, hud = false, outline = 0, gradient = true)
        val shaded = styled(paint, hud = false)
        assertFalse(plain.sameAs(shaded))
        assertFalse(outlined.sameAs(shaded))

        assertEquals(clusterColor, paint.color)
        assertEquals(Paint.Style.FILL, paint.style)
        assertEquals(Paint.Join.BEVEL, paint.strokeJoin)
        assertEquals(2f, paint.strokeWidth, 0f)
        assertNull(paint.shader)
    }

    private fun plain(paint: Paint): Bitmap = render { it.drawText("84", 14f, BASELINE, paint) }

    private fun styled(paint: Paint, hud: Boolean): Bitmap = render {
        ProjectedTextFinish.draw(context, hud, it, "84", 14f, BASELINE, paint)
    }

    private fun render(draw: (Canvas) -> Unit): Bitmap =
        Bitmap.createBitmap(160, 96, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private fun textPaint(textColor: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textSize = 52f
        typeface = Typeface.DEFAULT_BOLD
        strokeJoin = Paint.Join.BEVEL
        strokeWidth = 2f
    }

    private companion object {
        const val BASELINE = 74f
    }
}
