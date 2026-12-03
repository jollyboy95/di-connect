package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader

/** Draw only app-owned glyphs; never touch the vehicle warning layer. */
internal object ProjectedTextFinish {
    fun edge(color: Int, hud: Boolean): Int =
        if (hud || Color.luminance(color) < .18f) Color.WHITE else Color.BLACK

    fun highlight(color: Int): Int = Color.rgb(
        (Color.red(color) + 255) / 2, (Color.green(color) + 255) / 2, (Color.blue(color) + 255) / 2)

    fun draw(context: Context, hud: Boolean, canvas: Canvas, value: String, x: Float, y: Float, paint: Paint) {
        val custom = ClusterThemeStore.textColor(context, hud)
        val actual = custom?.let { if (hud) HudThemeStyle.lift(it) else it }
        if (actual == null || paint.color != actual || paint.shader != null) {
            canvas.drawText(value, x, y, paint)
            return
        }
        val outline = ClusterThemeStore.textOutline(context, hud)
        val gradient = ClusterThemeStore.textGradient(context, hud)
        if (outline == 0 && !gradient) {
            canvas.drawText(value, x, y, paint)
            return
        }
        val styled = Paint(paint)
        if (outline > 0) {
            styled.style = Paint.Style.STROKE
            styled.strokeJoin = Paint.Join.ROUND
            styled.strokeWidth = (paint.textSize * (.025f + outline * .018f)).coerceAtLeast(1f)
            styled.color = edge(actual, hud)
            canvas.drawText(value, x, y, styled)
        }
        styled.style = Paint.Style.FILL
        styled.color = actual
        if (gradient) styled.shader = LinearGradient(0f, y + paint.ascent(), 0f, y,
            highlight(actual), actual, Shader.TileMode.CLAMP)
        canvas.drawText(value, x, y, styled)
    }
}
