package com.andrerinas.openheadunit.gwm

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.core.graphics.ColorUtils
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.R
import java.util.Locale
import kotlin.math.max

/** The Home climate shelf. Rendering and hit geometry only; the host owns all vehicle actions. */
class HomeClimateShelf(private val context: Context) {
    enum class Action {
        PASSENGER, PASSENGER_DOWN, PASSENGER_UP, PASSENGER_SEAT, DRIVER, DRIVER_DOWN, DRIVER_UP,
        DRIVER_SEAT, FAN, FAN_DOWN, FAN_UP, AC, RECIRCULATION, AUTO, DEMIST, REAR
    }
    enum class Recirculation { FRESH, RECIRCULATE, AUTO }

    data class State(
        val night: Boolean, val rightHandDrive: Boolean = true, val passengerTemp: Float? = null,
        val driverTemp: Float? = null, val passengerSeat: Int? = null, val driverSeat: Int? = null,
        val fan: Int? = null, val ac: Boolean? = null, val recirculation: Recirculation? = null,
        val auto: Boolean? = null, val frontDemist: Boolean? = null, val rearDemist: Boolean? = null,
        val sync: Boolean? = null, val climateOn: Boolean? = null, val open: Action? = null,
        val brandAccent: Int = if (night) NIGHT_ACCENT else COBALT,
        val brandFill: Int = COBALT,
    )

    private var night = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val valueFace = Typeface.create("sans-serif-medium", Typeface.BOLD)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val r = RectF()
    private val path = Path()
    private val icons = HashMap<Int, Drawable?>()
    private val ink get() = if (night) Color.rgb(242, 247, 255) else Color.rgb(22, 36, 54)
    private val quiet get() = if (night) Color.rgb(175, 191, 218) else Color.rgb(48, 67, 91)
    private var accent = COBALT
    private var fill = COBALT
    private val base get() = if (night) 0xFF050615.toInt() else 0xFFF6F7FB.toInt()
    private val panel get() = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(base, fill, if (night) .18f else .09f), 255)
    private fun inactive(onPanel: Boolean) = when {
        night -> 0xFF69768C.toInt()
        onPanel -> 0xFF768498.toInt() // Keep at least 3:1 against the tinted day panel.
        else -> 0xFF78869A.toInt()
    }
    private fun mx(x: Float, state: State) = if (state.rightHandDrive) x else WIDTH - x
    private var register: ((RectF, Action) -> Unit)? = null
    private fun hit(bounds: RectF, action: Action) { register?.invoke(bounds, action) }

    fun draw(c: Canvas, barRect: RectF, state: State, registerTarget: (RectF, Action) -> Unit) {
        this.register = registerTarget
        night = state.night
        accent = state.brandAccent
        fill = state.brandFill
        p.style = Paint.Style.FILL
        p.color = base
        path.reset()
        path.addRoundRect(barRect, floatArrayOf(28f, 28f, 28f, 28f, 0f, 0f, 0f, 0f), Path.Direction.CW)
        c.drawPath(path, p)
        p.strokeWidth = 2f
        p.color = fill
        c.drawLine(barRect.left + 28f, barRect.top + 1f, barRect.right - 28f, barRect.top + 1f, p)
        val cy = barRect.centerY()
        // Passenger on the left and driver on the right in a right-hand-drive car; mirrored otherwise.
        tempGroup(c, barRect, state, mx(146f, state), cy, false)
        tempGroup(c, barRect, state, mx(1140f, state), cy, true)
        seat(c, barRect, state, mx(298f, state), cy, false)
        seat(c, barRect, state, mx(996f, state), cy, true)
        // Fan: − and + change it at once; the middle opens the slider.
        state.fan?.let { level ->
            circleButton(c, 370f, cy, 16f, "−", Action.FAN_DOWN, 28f)
            r.set(400f, cy - 24f, 578f, cy + 24f)
            if (state.open == Action.FAN) activePanel(c, r, 20f)
            icon(c, R.drawable.dc_home_climate_fan, 428f, cy, 22f, ink)
            for (i in 1..7) {
                p.color = if (i <= level) accent else inactive(state.open == Action.FAN)
                val bx = 438f + i * 17f; val bh = 6f + i * 2.6f
                c.drawRoundRect(bx, cy + 11f - bh, bx + 8f, cy + 11f, 3f, 3f, p)
            }
            hit(RectF(r), Action.FAN)
            circleButton(c, 608f, cy, 16f, "+", Action.FAN_UP, 28f)
        }
        var x = 646f
        fun toggle(label: String, on: Boolean?, action: Action) {
            val state = on ?: return
            t.textSize = 15f; t.typeface = medium
            val w = max(52f, t.measureText(label) + 24f)
            r.set(x, cy - 17f, x + w, cy + 17f)
            if (state) activePanel(c, r, 24f)
            text(c, label, r.centerX(), cy + 5.5f, 15f, if (state) ink else quiet, medium, Paint.Align.CENTER)
            hit(RectF(x, barRect.top, x + w, barRect.bottom), action)
            x += w + 6f
        }
        toggle("A/C", state.ac, Action.AC)
        state.recirculation?.let { mode ->
            val width = 48f
            r.set(x, cy - 17f, x + width, cy + 17f)
            if (mode != Recirculation.FRESH) activePanel(c, r, 25f)
            drawRecirculationIcon(c, r.centerX(), cy, mode)
            hit(RectF(x, barRect.top, x + width, barRect.bottom), Action.RECIRCULATION)
            x += width + 6f
        }
        toggle("AUTO", state.auto, Action.AUTO)
        toggle("Demist", state.frontDemist, Action.DEMIST)
        toggle("Rear", state.rearDemist, Action.REAR)
        register = null
    }

    private fun drawRecirculationIcon(c: Canvas, cx: Float, cy: Float, mode: Recirculation) {
        c.save()
        c.translate(cx, cy)
        p.color = if (mode == Recirculation.RECIRCULATE) accent else ink
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.8f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        path.reset()
        path.moveTo(-13f, 6f)
        path.lineTo(-15f, 4f)
        path.lineTo(-15f, 0f)
        path.quadTo(-14f, -5f, -9f, -5f)
        path.quadTo(-1f, -14f, 8f, -9f)
        path.quadTo(15f, -7f, 15f, -2f)
        path.lineTo(15f, 5f)
        path.lineTo(11f, 7f)
        path.moveTo(-9f, 7f)
        path.lineTo(7f, 7f)
        c.drawPath(path, p)
        if (mode == Recirculation.AUTO) {
            text(c, "A", 1f, 4f, 11f, quiet, medium, Paint.Align.CENTER)
        } else {
            c.drawArc(-6f, -5f, 7f, 4f, 30f, 277f, false, p)
            c.drawLine(5f, -4f, 7f, -1f, p)
            c.drawLine(7f, -1f, 3f, 0f, p)
        }
        p.style = Paint.Style.FILL
        c.restore()
    }

    private fun tempGroup(c: Canvas, barRect: RectF, state: State, cx: Float, cy: Float, driver: Boolean) {
        val v = (if (driver) state.driverTemp else state.passengerTemp) ?: return
        circleButton(c, cx - 86f, cy, 17f, "−", if (driver) Action.DRIVER_DOWN else Action.PASSENGER_DOWN, 28f)
        circleButton(c, cx + 86f, cy, 17f, "+", if (driver) Action.DRIVER_UP else Action.PASSENGER_UP, 28f)
        r.set(cx - 56f, barRect.top, cx + 56f, barRect.bottom)
        val target = if (driver) Action.DRIVER else Action.PASSENGER
        val open = state.open == target
        if (open) activePanel(c, r, 20f)
        val zone = if (driver) "DRIVER" else "PASSENGER"
        val label = if (!driver && state.sync == true) "$zone · SYNC" else zone
        text(c, label, cx, cy - 7f, 10.5f, quiet, medium, Paint.Align.CENTER)
        if (state.climateOn == false) text(c, "Off", cx, cy + 17f, 23f, quiet, valueFace, Paint.Align.CENTER)
        else text(c, tempLabel(v), cx, cy + 17f, 25f, tempColor(v), valueFace, Paint.Align.CENTER)
        hit(RectF(r), target)
    }

    private fun seat(c: Canvas, barRect: RectF, state: State, cx: Float, cy: Float, driver: Boolean) {
        val level = (if (driver) state.driverSeat else state.passengerSeat) ?: return
        r.set(cx - 30f, barRect.top, cx + 30f, barRect.bottom)
        c.save()
        c.scale(.76f, .76f, cx, cy)
        if (level > 0) activePanel(c, r, 18f)
        // A seat, drawn as its back and cushion.
        p.style = Paint.Style.FILL; p.color = ink
        c.save(); c.rotate(-12f, cx - 6f, cy - 2f)
        c.drawRoundRect(cx - 11f, cy - 18f, cx - 2f, cy + 6f, 4.5f, 4.5f, p)
        c.restore()
        c.drawRoundRect(cx - 7f, cy + 1f, cx + 13f, cy + 9f, 4f, 4f, p)
        c.drawRoundRect(cx - 14f, cy - 22f, cx - 6f, cy - 16f, 3f, 3f, p)
        for (i in 1..3) {
            p.color = when {
                i > level -> inactive(level > 0)
                night -> 0xFF8CC8FF.toInt()
                else -> 0xFF2658AA.toInt()
            }
            c.drawRoundRect(cx - 12f + (i - 1) * 9f, cy + 13f, cx - 5f + (i - 1) * 9f, cy + 17f, 2f, 2f, p)
        }
        c.restore()
        hit(RectF(r), if (driver) Action.DRIVER_SEAT else Action.PASSENGER_SEAT)
    }

    /** Cool blue at 16°, near white at 22°, warm amber at 26°, a muted red at 32°. */
    private fun tempColor(v: Float): Int {
        fun mix(a: Int, b: Int, f: Float): Int {
            val k = f.coerceIn(0f, 1f)
            return Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
                (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
                (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())
        }
        val blue = if (night) Color.rgb(130, 186, 255) else Color.rgb(28, 84, 163); val white = ink
        val amber = if (night) Color.rgb(255, 190, 120) else Color.rgb(137, 73, 27)
        val red = if (night) Color.rgb(250, 128, 110) else Color.rgb(164, 47, 48)
        return when {
            v <= 22f -> mix(blue, white, (v - 16f) / 6f)
            v <= 26f -> mix(white, amber, (v - 22f) / 4f)
            else -> mix(amber, red, (v - 26f) / 6f)
        }
    }

    /** As the car's own climate screen shows it: LO at the bottom of the range, HI at the top. */
    private fun tempLabel(v: Float): String = when {
        v <= 16f -> "LO"
        v >= 32f -> "HI"
        else -> String.format(Locale.US, "%.1f°", v)
    }

    private fun activePanel(c: Canvas, rect: RectF, radius: Float) {
        p.style = Paint.Style.FILL
        p.color = panel
        c.drawRoundRect(rect, radius, radius, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.6f
        p.color = accent
        c.drawRoundRect(rect, radius, radius, p)
        p.style = Paint.Style.FILL
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int = ink, face: Typeface? = null,
                     align: Paint.Align = Paint.Align.LEFT, maxWidth: Float = 0f) {
        t.textSize = size; t.color = color; t.typeface = face ?: Typeface.DEFAULT; t.textAlign = align
        var shown = s
        if (maxWidth > 0f && t.measureText(shown) > maxWidth) {
            while (shown.isNotEmpty() && t.measureText("$shown…") > maxWidth) shown = shown.dropLast(1)
            shown = "$shown…"
        }
        c.drawText(shown, x, y, t)
    }

    private fun icon(c: Canvas, res: Int, cx: Float, cy: Float, size: Float, color: Int = ink) {
        val d = icons.getOrPut(res) { runCatching { ContextCompat.getDrawable(context, res)?.mutate() }.getOrNull() } ?: return
        d.setTint(color)
        d.setBounds((cx - size / 2).toInt(), (cy - size / 2).toInt(), (cx + size / 2).toInt(), (cy + size / 2).toInt())
        d.draw(c)
    }

    private fun circleButton(c: Canvas, cx: Float, cy: Float, radius: Float, label: String, action: Action, touchRadius: Float = radius + 6f) {
        p.style = Paint.Style.FILL
        p.color = if (night) 0xFF171A2A.toInt() else 0xFFE6EAF2.toInt()
        c.drawCircle(cx, cy, radius, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f; p.color = if (night) 0xFF667085.toInt() else 0xFF78869A.toInt()
        c.drawCircle(cx, cy, radius, p); p.style = Paint.Style.FILL
        text(c, label, cx, cy + radius * .36f, radius * 1.05f, ink, valueFace, Paint.Align.CENTER)
        hit(RectF(cx - touchRadius, cy - touchRadius, cx + touchRadius, cy + touchRadius), action)
    }

    companion object {
        val NIGHT_ACCENT = 0xFF5CA4FF.toInt()
        val COBALT = 0xFF2645F6.toInt()
        const val WIDTH = 1280f
        const val HEIGHT = 56f
    }
}
