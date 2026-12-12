package com.shilapi.xcertplay

import java.text.NumberFormat
import kotlin.math.roundToInt

/** Shared vehicle semantics. Artwork chooses a safe home for the readings, never their values. */
internal data class StandardClusterVehicleReadouts(
    val odometer: String?,
    val fuel: String?,
    val range: String?,
) {
    companion object {
        fun from(data: GwmVehicleData.Snapshot?) = StandardClusterVehicleReadouts(
            odometer = data?.odometerKm?.takeIf { it.isFinite() && it >= 0f }
                ?.let { "ODO ${NumberFormat.getIntegerInstance().format(it.roundToInt())} km" },
            fuel = data?.fuelPercent?.takeIf { it.isFinite() && it in 0f..100f }
                ?.let { "FUEL ${it.roundToInt()}%" },
            range = data?.rangeKm?.takeIf { it.isFinite() && it >= 0f }
                ?.let { "RANGE ${it.roundToInt()} km" },
        )
    }
}
