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

/** A single panel lifetime. This class emits proposals only; it has no vehicle access. */
internal class ParkedClimateSliderSession private constructor(
    private val scale: ClimateSliderScale,
    private val initialPosition: Int,
) {
    class ApplyTicket internal constructor(internal val proposedValue: Float, internal val issuedAt: Long)

    private var open = true
    private var position = initialPosition
    private var queued: ApplyTicket? = null

    @Synchronized
    fun observe(snapshot: GwmVehicleData.Snapshot?, now: Long, foreground: Boolean): Boolean {
        if (!foreground || !ClimateSliderParkGuard.permits(snapshot, now)) close()
        return open
    }

    @Synchronized
    fun preview(position: Int) {
        if (open && queued == null && position in 0..scale.lastPosition) this.position = position
    }

    @Synchronized
    fun requestApply(snapshot: GwmVehicleData.Snapshot?, now: Long, foreground: Boolean): ApplyTicket? {
        if (!observe(snapshot, now, foreground) || queued != null || position == initialPosition) return null
        return ApplyTicket(scale.valueAt(position), now).also { queued = it }
    }

    @Synchronized
    fun takeForDispatch(
        request: ApplyTicket,
        snapshot: GwmVehicleData.Snapshot?,
        now: Long,
        foreground: Boolean,
    ): Float? {
        if (!observe(snapshot, now, foreground) || queued !== request) return null
        close()
        return request.proposedValue.takeIf { now - request.issuedAt in 0L..750L }
    }

    @Synchronized
    fun close() {
        open = false
        queued = null
    }

    companion object {
        fun open(
            scale: ClimateSliderScale,
            initial: Float,
            snapshot: GwmVehicleData.Snapshot?,
            now: Long,
            foreground: Boolean,
        ): ParkedClimateSliderSession? {
            if (!foreground || !ClimateSliderParkGuard.permits(snapshot, now)) return null
            return scale.positionFor(initial)?.let { ParkedClimateSliderSession(scale, it) }
        }
    }
}
