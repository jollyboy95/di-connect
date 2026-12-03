package com.andrerinas.openheadunit.gwm

import kotlin.math.roundToInt

/** The expanded control requires affirmative, recent Park and zero-speed readings. */
internal object ClimateSliderParkGuard {
    private const val FRESH_WINDOW_MS = 750L

    fun permits(snapshot: GwmVehicleData.Snapshot?, nowMillis: Long): Boolean =
        snapshot != null && snapshot.gear == "P" && snapshot.speedKph == 0f &&
            nowMillis - snapshot.atMillis in 0L..FRESH_WINDOW_MS
}

/** Presentation ranges mirror Home and the existing strip; changes still use the strip's handlers. */
internal enum class ClimateSliderScale(val min: Float, val max: Float, private val step: Float) {
    TEMPERATURE(16f, 32f, .5f),
    FAN(1f, 7f, 1f);

    val lastPosition: Int get() = ((max - min) / step).roundToInt()

    fun positionFor(value: Float): Int? =
        value.takeIf { it.isFinite() && it in min..max }
            ?.let { ((it - min) / step).roundToInt() }

    fun valueAt(position: Int): Float =
        min + position.coerceIn(0, lastPosition) * step
}
