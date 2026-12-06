package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader

/** Draw only app-owned glyphs; never touch the vehicle warning layer. */
internal object ProjectedTextFinish {
    private const val DARK_EDGE_LUMINANCE = .18f
    private const val OUTLINE_BASE_SCALE = .025f
    private const val OUTLINE_LEVEL_SCALE = .018f

    fun edge(color: Int, hud: Boolean): Int =
        if (hud || Color.luminance(color) < DARK_EDGE_LUMINANCE) Color.WHITE else Color.BLACK

    fun highlight(color: Int): Int = Color.rgb(
        (Color.red(color) + 255) / 2,
        (Color.green(color) + 255) / 2,
        (Color.blue(color) + 255) / 2,
    )

    fun draw(context: Context, hud: Boolean, canvas: Canvas, value: String, x: Float, y: Float, paint: Paint) {
        val selectedColor = ClusterThemeStore.textColor(context, hud)
        val displayColor = selectedColor?.let { if (hud) HudThemeStyle.lift(it) else it }
        // Other text colors and glyphs with an existing shader belong to their original renderer.
        if (displayColor == null || paint.color != displayColor || paint.shader != null) {
            canvas.drawText(value, x, y, paint)
            return
        }
        val outline = ClusterThemeStore.textOutline(context, hud)
        val gradient = ClusterThemeStore.textGradient(context, hud)
        if (outline == 0 && !gradient) {
            canvas.drawText(value, x, y, paint)
            return
        }
        // The renderer reuses its Paint between labels; never leave custom effects on it.
        val styled = Paint(paint)
        if (outline > 0) {
            styled.style = Paint.Style.STROKE
            styled.strokeJoin = Paint.Join.ROUND
            styled.strokeWidth = (paint.textSize * (OUTLINE_BASE_SCALE + outline * OUTLINE_LEVEL_SCALE)).coerceAtLeast(1f)
            styled.color = edge(displayColor, hud)
            canvas.drawText(value, x, y, styled)
        }
        styled.style = Paint.Style.FILL
        styled.color = displayColor
        if (gradient) {
            styled.shader = LinearGradient(
                0f, y + paint.ascent(), 0f, y,
                highlight(displayColor), displayColor, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawText(value, x, y, styled)
    }
}
