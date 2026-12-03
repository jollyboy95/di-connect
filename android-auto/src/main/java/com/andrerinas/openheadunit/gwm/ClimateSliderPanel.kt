package com.andrerinas.openheadunit.gwm

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Presentation only: changing the thumb previews a value. The caller owns the Park guard,
 * panel lifetime and any explicit apply action.
 */
internal class ClimateSliderPanel(
    context: Context,
    title: String,
    scale: ClimateSliderScale,
    initialPosition: Int,
    private val format: (Float) -> String,
    private val onPreview: (Float) -> Unit,
) : LinearLayout(context) {
    private val foreground = Color.rgb(239, 244, 253)
    private val secondary = Color.rgb(180, 196, 219)
    private val accent = Color.rgb(136, 184, 255)
    private val readout = text("", 36f, foreground, bold = true)
    private val slider: SeekBar

    init {
        orientation = VERTICAL
        setPadding(dp(24), dp(20), dp(24), dp(16))
        background = GradientDrawable().apply {
            setColor(Color.rgb(20, 30, 46))
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), Color.rgb(61, 84, 118))
        }
        addView(text(title, 16f, secondary, bold = true))
        addView(readout)
        slider = SeekBar(context).apply {
            max = scale.lastPosition
            progress = initialPosition.coerceIn(0, max)
            minimumHeight = dp(56)
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            progressBackgroundTintList = ColorStateList.valueOf(Color.rgb(65, 83, 111))
            contentDescription = title
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, position: Int, fromUser: Boolean) {
                    val value = scale.valueAt(position)
                    readout.text = format(value)
                    if (fromUser) onPreview(value)
                }

                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        readout.text = format(scale.valueAt(slider.progress))
        addView(slider, LayoutParams(LayoutParams.MATCH_PARENT, dp(56)))
        addView(LinearLayout(context).apply {
            addView(text(format(scale.min), 14f, secondary), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(text(format(scale.max), 14f, secondary).apply { gravity = Gravity.END },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun text(value: String, size: Float, colour: Int, bold: Boolean = false) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(colour)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}
