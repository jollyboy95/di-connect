package com.andrerinas.openheadunit.gwm

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.andrerinas.openheadunit.R
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Presentation only: children consume their own touches; the projection still receives taps
 * everywhere outside the strip and open panel. All commands use an injected, typed callback.
 */
internal class ProjectionClimateStrip(
    context: Context,
    initialCollapsed: Boolean,
    nightOverride: Boolean?,
    private val onControl: (ProjectionClimateControl, Int) -> Unit,
    private val onVolume: (Int) -> Unit,
    private val onCollapse: (Boolean) -> Unit,
    private val onStripSizeChanged: () -> Unit,
) : FrameLayout(context) {
    private enum class Page { DRIVER, PASSENGER, FAN, MORE }
    private enum class Icon { FAN, TEMP, SEAT, AIRCON, MORE }
    private data class Palette(
        val bar: Int, val bottom: Int, val card: Int, val active: Int, val edge: Int,
        val ink: Int, val quiet: Int, val cool: Int, val warm: Int,
    )
    private var night = nightOverride ?: (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES)
    private val palette get() = if (night) Palette(
        0xff142237.toInt(), 0xff101b2d.toInt(), 0xff20354d.toInt(), 0xff304e72.toInt(), 0xff526d8d.toInt(),
        0xfff1f6ff.toInt(), 0xffbacbde.toInt(), 0xffa3d1ff.toInt(), 0xffffada9.toInt(),
    ) else Palette(
        0xfff8fbff.toInt(), 0xffedf5fd.toInt(), 0xffe7f0fb.toInt(), 0xffcadff8.toInt(), 0xffa7bed6.toInt(),
        0xff122743.toInt(), 0xff405b77.toInt(), 0xff1959b3.toInt(), 0xffa83437.toInt(),
    )
    var collapsed = initialCollapsed
        private set
    val stripHeightPx get() = dp(64)

    private val strip = LinearLayout(context)
    private var panel: ScrollView? = null
    private var screen: Page? = null
    val hasOpenPanel get() = panel != null
    private var reading: (String) -> Float? = { null }
    private val stripUpdates = ArrayList<() -> Unit>()
    private val panelUpdates = ArrayList<() -> Unit>()
    private val updates: List<() -> Unit> get() = stripUpdates + panelUpdates
    private var wide = false
    private var inlineSeats = false
    private var inlineSteps = false

    init {
        isClickable = false
        isFocusable = false
        // This is physical placement, not the copy direction. Driver stays at the right edge.
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        buildStrip()
    }

    fun refresh(readings: (String) -> Float?) {
        reading = readings
        updates.forEach { it() }
    }

    fun setNightMode(value: Boolean) {
        if (night == value) return
        night = value
        val activePage = screen
        dismissPanel()
        buildStrip()
        activePage?.let(::open)
    }

    fun dismissPanel(): Boolean {
        val current = panel ?: return false
        screen = null
        panel = null
        removeView(current)
        panelUpdates.clear()
        refresh(reading)
        return true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // A host can measure more than once before layout, for example when projection
        // returns from Home. Pick the controls from this pass, not a posted callback
        // that can miss the final width and leave narrow buttons on the strip.
        val availableWidth = View.MeasureSpec.getSize(widthMeasureSpec)
        val fontScale = resources.configuration.fontScale.coerceAtLeast(1f)
        val nextWide = availableWidth >= dp((640 * fontScale).roundToInt())
        val nextSeats = availableWidth >= dp((510 * fontScale).roundToInt())
        val nextSteps = availableWidth >= dp((800 * fontScale).roundToInt())
        if (nextWide != wide || nextSeats != inlineSeats || nextSteps != inlineSteps) {
            dismissPanel()
            wide = nextWide
            inlineSeats = nextSeats
            inlineSteps = nextSteps
            buildStrip()
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        post {
            if (screen != null && (w != oldw || h != oldh)) dismissPanel()
            onStripSizeChanged()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
    private fun label(id: Int, vararg args: Any): String = context.getString(id, *args)
    private fun rounded(fill: Int, radius: Int, border: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(radius).toFloat()
        if (border != Color.TRANSPARENT) setStroke(dp(1), border)
    }
    private fun panelBackground() = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(palette.bar, palette.bottom),
    ).apply {
        cornerRadius = dp(19).toFloat()
        setStroke(dp(1), palette.edge)
    }

    private fun chip(text: String, description: String = text, icon: Icon? = null, action: () -> Unit) =
        TextView(context).apply {
            gravity = Gravity.CENTER
            textSize = 14f
            this.text = text
            contentDescription = description
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = android.widget.Button::class.java.name
                }
            }
            minHeight = dp(48)
            minWidth = dp(48)
            isFocusable = true
            maxLines = 2
            includeFontPadding = false
            setPadding(dp(4), 0, dp(4), 0)
            icon?.let {
                setCompoundDrawablesWithIntrinsicBounds(ClimateIcon(it, palette.cool, dp(16)), null, null, null)
                compoundDrawablePadding = dp(2)
            }
            setOnClickListener { action() }
            style(this)
        }

    private fun style(view: TextView, active: Boolean = false, ink: Int = palette.ink) {
        view.background = RippleDrawable(
            ColorStateList.valueOf(0x406394c9), rounded(if (active) palette.active else palette.card, 12, palette.edge), null,
        )
        view.setTextColor(if (view.isEnabled) ink else palette.quiet)
        view.isSelected = active
    }

    private fun LinearLayout.addWeighted(view: View, weight: Float = 1f) {
        addView(view, LinearLayout.LayoutParams(0, -1, weight).apply { marginEnd = dp(4) })
    }

    private fun buildStrip() {
        removeView(strip)
        strip.removeAllViews()
        stripUpdates.clear()
        strip.orientation = LinearLayout.HORIZONTAL
        if (collapsed) {
            // A right-edge chip above the separate Return to Home affordance and the AA taskbar.
            strip.background = null
            strip.setPadding(0, 0, 0, 0)
            strip.addView(chip(label(R.string.dc_aa_aircon), label(R.string.dc_aa_climate_restore), Icon.AIRCON) {
                changeCollapse(false)
            }, LinearLayout.LayoutParams(dp(92), dp(48)))
            addView(strip, LayoutParams(-2, -2, Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply {
                rightMargin = dp(6)
            })
            return
        }
        strip.background = panelBackground()
        strip.setPadding(dp(8), dp(7), dp(4), dp(7))
        if (inlineSeats) strip.addWeighted(seat(
            ProjectionClimateControl.PASSENGER_SEAT, R.string.dc_aa_climate_passenger_seat,
            R.string.dc_aa_climate_passenger_seat_short, stripUpdates,
        ), 1.05f)
        stripSummary(ProjectionClimateControl.PASSENGER, R.string.dc_aa_climate_passenger,
            R.string.dc_aa_climate_passenger_temp, Page.PASSENGER, Icon.TEMP, 1.4f)
        stripSummary(ProjectionClimateControl.FAN, R.string.dc_aa_climate_fan,
            R.string.dc_aa_climate_fan, Page.FAN, Icon.FAN, 1.1f)
        strip.addWeighted(chip(label(R.string.dc_aa_climate_more), icon = Icon.MORE.takeIf { wide }) { open(Page.MORE) })
        stripSummary(ProjectionClimateControl.DRIVER, R.string.dc_aa_climate_driver,
            R.string.dc_aa_climate_driver_temp, Page.DRIVER, Icon.TEMP, 1.4f)
        if (inlineSeats) strip.addWeighted(seat(
            ProjectionClimateControl.DRIVER_SEAT, R.string.dc_aa_climate_driver_seat,
            R.string.dc_aa_climate_driver_seat_short, stripUpdates,
        ), 1.05f)
        strip.addView(chip("⌄", label(R.string.dc_aa_climate_collapse)) { changeCollapse(true) },
            LinearLayout.LayoutParams(dp(48), -1))
        addView(strip, LayoutParams(-1, stripHeightPx, Gravity.BOTTOM))
        refresh(reading)
    }

    private fun stripSummary(
        control: ProjectionClimateControl, title: Int, stepTitle: Int, page: Page, icon: Icon, weight: Float,
    ) {
        if (inlineSteps) stripStep(control, stepTitle, -1)
        strip.addWeighted(summary(control, title, page, icon), weight)
        if (inlineSteps) stripStep(control, stepTitle, 1)
    }

    private fun stripStep(control: ProjectionClimateControl, title: Int, delta: Int) {
        val fan = control == ProjectionClimateControl.FAN
        val glyph = if (fan) { if (delta > 0) "▲" else "▼" } else { if (delta > 0) "+" else "−" }
        val description = label(
            if (delta > 0) R.string.dc_aa_climate_increase else R.string.dc_aa_climate_decrease, label(title),
        )
        fun target() = control.stepValue(reading(control.key))
            ?.let { it + delta }
            ?.takeIf { it in control.minimum..control.maximum }
        val view = chip(glyph, description) { target()?.let { onControl(control, it) } }
        strip.addView(view, LinearLayout.LayoutParams(dp(48), -1).apply { marginEnd = dp(4) })
        stripUpdates += {
            view.isEnabled = target() != null
            style(view, ink = if (!fan && delta > 0) palette.warm else palette.cool)
        }
    }

    private fun changeCollapse(value: Boolean) {
        dismissPanel()
        collapsed = value
        buildStrip()
        announceForAccessibility(label(if (value) R.string.dc_aa_climate_collapse else R.string.dc_aa_climate_restore))
        onCollapse(value)
    }

    private fun summary(control: ProjectionClimateControl, title: Int, page: Page, icon: Icon): TextView {
        val name = label(title)
        val view = chip(name, icon = icon.takeIf { wide && !inlineSteps }) { open(page) }
        stripUpdates += {
            val current = reading(control.key)
            val step = control.stepValue(current)
            val display = when {
                step == null -> "—"
                control == ProjectionClimateControl.FAN -> label(R.string.dc_aa_climate_fan_level, step)
                else -> formatTemp(step)
            }
            val ac = if (control == ProjectionClimateControl.FAN &&
                ProjectionClimateControl.AC.stepValue(reading(ProjectionClimateControl.AC.key)) == 1)
                "\n" + label(R.string.dc_aa_climate_ac) + " " + label(R.string.dc_aa_climate_on) else ""
            view.text = "$name  $display$ac"
            view.contentDescription = if (step == null) "$name. ${label(R.string.dc_aa_climate_unavailable)}" else "$name, $display"
            style(view, screen == page, if (current != null && step != null && control != ProjectionClimateControl.FAN &&
                current >= 24f) palette.warm else palette.cool)
        }
        return view
    }

    private fun formatTemp(step: Int) = label(R.string.dc_aa_climate_degrees, String.format(Locale.UK, "%.1f", step / 2f))

    private fun open(page: Page) {
        val current = screen
        dismissPanel()
        if (current == page || collapsed) return
        screen = page
        val stack = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(5), dp(12), dp(9))
            isClickable = true // Avoid a tap through panel padding into the projection.
        }
        val bar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val heading = when (page) {
            Page.DRIVER -> R.string.dc_aa_climate_driver_temp
            Page.PASSENGER -> R.string.dc_aa_climate_passenger_temp
            Page.FAN -> R.string.dc_aa_climate_fan
            Page.MORE -> R.string.dc_aa_climate_more_title
        }
        val title = TextView(context).apply { text = label(heading); textSize = 18f; setTextColor(palette.ink) }
        bar.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(chip("×", label(R.string.dc_aa_climate_close)) { dismissPanel() }, LinearLayout.LayoutParams(dp(48), dp(48)))
        stack.addView(bar)
        when (page) {
            Page.DRIVER -> slider(stack, ProjectionClimateControl.DRIVER, R.string.dc_aa_climate_driver_temp)
            Page.PASSENGER -> slider(stack, ProjectionClimateControl.PASSENGER, R.string.dc_aa_climate_passenger_temp)
            Page.FAN -> slider(stack, ProjectionClimateControl.FAN, R.string.dc_aa_climate_fan)
            Page.MORE -> {
                val toggles = LinearLayout(context)
                toggle(toggles, ProjectionClimateControl.AC, R.string.dc_aa_climate_ac)
                toggle(toggles, ProjectionClimateControl.AUTO, R.string.dc_aa_climate_auto)
                stack.addView(toggles, LinearLayout.LayoutParams(-1, dp(52)))
                val demist = LinearLayout(context)
                toggle(demist, ProjectionClimateControl.DEMIST, R.string.dc_aa_climate_demist)
                toggle(demist, ProjectionClimateControl.REAR_DEMIST, R.string.dc_aa_climate_rear)
                stack.addView(demist, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(4) })
                if (!inlineSeats) {
                    val seats = LinearLayout(context)
                    seats.addWeighted(seat(ProjectionClimateControl.PASSENGER_SEAT,
                        R.string.dc_aa_climate_passenger_seat, null, panelUpdates))
                    seats.addWeighted(seat(ProjectionClimateControl.DRIVER_SEAT,
                        R.string.dc_aa_climate_driver_seat, null, panelUpdates))
                    stack.addView(seats, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(4) })
                }
                val extra = LinearLayout(context)
                extra.addWeighted(chip(label(R.string.dc_aa_climate_volume_minus), label(R.string.dc_aa_climate_volume_down)) { onVolume(-1) })
                extra.addWeighted(chip(label(R.string.dc_aa_climate_volume_plus), label(R.string.dc_aa_climate_volume_up)) { onVolume(1) })
                stack.addView(extra, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(6) })
            }
        }
        val scroller = ScrollView(context).apply {
            background = panelBackground()
            isFillViewport = true
            addView(stack, LayoutParams(-1, -2))
        }
        val availableW = (width - dp(12)).takeIf { it > 0 } ?: dp(350)
        // Keep the top-left guidance banner clear on short displays. More stays scrollable.
        val topClearance = if (height in 1..dp(399)) dp(80) else dp(12)
        val availableH = (height - stripHeightPx - dp(6) - topClearance).takeIf { it > 0 } ?: dp(225)
        val targetH = dp(if (page == Page.MORE) { if (inlineSeats) 229 else 285 } else 161)
        panel = scroller
        addView(scroller, LayoutParams(minOf(dp(370), availableW), minOf(availableH, targetH), Gravity.RIGHT or Gravity.BOTTOM).apply {
            rightMargin = dp(6); bottomMargin = stripHeightPx + dp(6)
        })
        refresh(reading)
        title.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
    }

    private fun slider(parent: LinearLayout, control: ProjectionClimateControl, title: Int) {
        var tracking = false
        var changedByDrag = false
        val number = TextView(context).apply { textSize = 16f; gravity = Gravity.CENTER }
        var cancelled = false
        val seek = object : SeekBar(context) {
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) cancelled = false
                if (event.actionMasked == MotionEvent.ACTION_CANCEL) cancelled = true
                return super.onTouchEvent(event)
            }
        }.apply {
            max = control.maximum - control.minimum
            contentDescription = label(title)
            progressTintList = ColorStateList.valueOf(palette.cool)
            thumbTintList = ColorStateList.valueOf(palette.cool)
        }
        fun show(step: Int?) {
            number.text = if (step == null) label(R.string.dc_aa_climate_unavailable)
                else if (control == ProjectionClimateControl.FAN) label(R.string.dc_aa_climate_fan_level, step)
                else formatTemp(step)
            number.setTextColor(if (control != ProjectionClimateControl.FAN && step != null && step >= 48) palette.warm else palette.cool)
            if (android.os.Build.VERSION.SDK_INT >= 30) seek.stateDescription = number.text
        }
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val minus = chip("−", label(R.string.dc_aa_climate_decrease, label(title))) {
            control.stepValue(reading(control.key))?.let { onControl(control, it - 1) }
        }
        val plus = chip("+", label(R.string.dc_aa_climate_increase, label(title))) {
            control.stepValue(reading(control.key))?.let { onControl(control, it + 1) }
        }
        row.addView(minus, LinearLayout.LayoutParams(dp(48), dp(48)))
        row.addView(number, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(plus, LinearLayout.LayoutParams(dp(48), dp(48)))
        parent.addView(row)
        parent.addView(seek, LinearLayout.LayoutParams(-1, dp(48)))
        panelUpdates += {
            val step = control.stepValue(reading(control.key))
            seek.isEnabled = step != null
            minus.isEnabled = step != null && step > control.minimum
            plus.isEnabled = step != null && step < control.maximum
            style(minus, ink = palette.cool); style(plus, ink = palette.warm)
            if (!tracking) {
                if (step != null) seek.progress = step - control.minimum
                show(step)
            }
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(view: SeekBar) { tracking = true; changedByDrag = false }
            override fun onProgressChanged(view: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val target = progress + control.minimum
                show(target)
                if (tracking) changedByDrag = true else onControl(control, target)
            }
            override fun onStopTrackingTouch(view: SeekBar) {
                tracking = false
                if (changedByDrag && !cancelled && view.isEnabled && hasOpenPanel) onControl(control, view.progress + control.minimum)
                changedByDrag = false
                if (cancelled) refresh(reading)
            }
        })
    }

    private fun seat(
        control: ProjectionClimateControl, title: Int, shortTitle: Int?, updates: MutableList<() -> Unit>,
    ): TextView {
        val name = label(title)
        val view = chip(name, icon = Icon.SEAT.takeIf { shortTitle == null || (wide && !inlineSteps) }) {
            val step = control.stepValue(reading(control.key)) ?: return@chip
            onControl(control, if (step == control.maximum) control.minimum else step + 1)
        }
        updates += {
            val step = control.stepValue(reading(control.key))
            val status = if (step == null) label(R.string.dc_aa_climate_unavailable)
                else if (step == 0) label(R.string.dc_aa_climate_off)
                else label(R.string.dc_aa_climate_level, step)
            view.text = if (shortTitle == null) "$name · $status"
                else "${label(shortTitle)}\n${if (step == null) "—" else status}"
            view.contentDescription = "$name, $status"
            view.isEnabled = step != null
            style(view, step != null && step > 0)
        }
        return view
    }

    private fun toggle(row: LinearLayout, control: ProjectionClimateControl, title: Int) {
        val name = label(title)
        val view = chip(name) {
            val value = control.stepValue(reading(control.key)) ?: return@chip
            onControl(control, 1 - value)
        }
        row.addWeighted(view)
        panelUpdates += {
            val value = control.stepValue(reading(control.key))
            val status = label(when (value) {
                1 -> R.string.dc_aa_climate_on
                0 -> R.string.dc_aa_climate_off
                else -> R.string.dc_aa_climate_unavailable
            })
            view.text = "$name · $status"
            view.contentDescription = "$name, $status"
            view.isEnabled = value != null
            style(view, value == 1)
        }
    }

    private class ClimateIcon(private val icon: Icon, tint: Int, private val size: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint; style = Paint.Style.STROKE; strokeWidth = 1.6f; strokeCap = Paint.Cap.ROUND
        }
        override fun getIntrinsicWidth() = size
        override fun getIntrinsicHeight() = size
        override fun draw(canvas: Canvas) {
            canvas.save()
            canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
            canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
            when (icon) {
                Icon.TEMP -> {
                    canvas.drawRoundRect(10f, 2f, 14f, 16f, 2f, 2f, paint)
                    canvas.drawCircle(12f, 18f, 4f, paint)
                    canvas.drawLine(12f, 8f, 12f, 18f, paint)
                }
                Icon.FAN -> {
                    canvas.drawCircle(12f, 12f, 2f, paint)
                    repeat(3) {
                        canvas.drawOval(10f, 3f, 16f, 10f, paint)
                        canvas.rotate(120f, 12f, 12f)
                    }
                }
                Icon.SEAT -> {
                    canvas.drawLine(5f, 4f, 8f, 14f, paint)
                    canvas.drawLine(8f, 14f, 19f, 14f, paint)
                    canvas.drawLine(8f, 18f, 20f, 18f, paint)
                    canvas.drawLine(18f, 18f, 20f, 21f, paint)
                }
                Icon.AIRCON -> {
                    canvas.drawCircle(12f, 12f, 8f, paint)
                    repeat(3) {
                        canvas.drawLine(7f, 12f, 17f, 12f, paint)
                        canvas.rotate(60f, 12f, 12f)
                    }
                }
                Icon.MORE -> for (x in 5..19 step 7) canvas.drawCircle(x.toFloat(), 12f, 1f, paint)
            }
            canvas.restore()
        }
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
