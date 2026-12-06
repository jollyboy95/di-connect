package com.andrerinas.openheadunit.gwm

import java.util.Locale
import kotlin.math.roundToInt

/** Integer slider steps mapped to the existing Home/strip climate values. No airflow keys. */
internal enum class ProjectionClimateControl(
    val key: String, val minimum: Int, val maximum: Int, private val stepsPerUnit: Int = 1,
) {
    PASSENGER("car.hvac.pass_temperature", 32, 64, 2),
    DRIVER("car.hvac.driver_temperature", 32, 64, 2),
    FAN("car.hvac.fan_speed", 1, 7),
    PASSENGER_SEAT("car.comfort_setting.passenger_seat_ventilation_level_nine", 0, 3),
    DRIVER_SEAT("car.comfort_setting.driver_seat_ventilation_level_nine", 0, 3),
    AC("car.hvac.ac_enable", 0, 1),
    AUTO("car.hvac.auto_enable", 0, 1),
    DEMIST("car.hvac.front_defrost_enable", 0, 1),
    REAR_DEMIST("car.hvac.rear_defrost_enable", 0, 1);

    fun stepValue(value: Float?): Int? {
        if (value == null || !value.isFinite()) return null
        val raw = value * stepsPerUnit
        return raw.roundToInt().takeIf { it in minimum..maximum && it.toFloat() == raw }
    }

    fun validTarget(current: Float?, requested: Int): Float? {
        val currentStep = stepValue(current) ?: return null
        if (requested !in minimum..maximum || requested == currentStep) return null
        return requested.toFloat() / stepsPerUnit
    }

    companion object {
        val extraKeys = arrayOf(AUTO.key, DEMIST.key, REAR_DEMIST.key)
    }
}

internal fun climateWire(value: Float): String =
    if (value % 1f == 0f) value.toInt().toString() else String.format(Locale.US, "%.1f", value)

internal fun projectionClimateInset(videoHeight: Int, marginHeight: Int, windowHeight: Int, stripHeight: Int): Int {
    if (windowHeight <= 0 || stripHeight <= 0) return 0
    val available = (videoHeight.toLong() - 2L * marginHeight.coerceAtLeast(0)).coerceAtLeast(0)
    return (available * stripHeight.coerceAtMost(windowHeight) / windowHeight).toInt()
}
