package com.shilapi.xcertplay

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import com.shilapi.xcertplay.adb.AdbKeys
import com.shilapi.xcertplay.adb.LocalAdb
import java.util.concurrent.atomic.AtomicBoolean

/** A bounded, explicitly requested, parked read-only probe of the Android 9 car-power state.
 * The OEM can blank the centre LCD while Display.getState() continues returning ON. Nothing
 * reported here is an action trigger. In particular these numeric values are raw observations,
 * not confirmed H7 display-off or occupancy signals. No vehicle/session/settings writes.
 */
internal object H7DisplayPowerEvidence {
    private const val PREFS = "h7_display_power_evidence"
    private const val KEY = "last_capture"
    private const val SAMPLE_LIMIT = 8
    private const val INTERVAL_MS = 6_000L
    private const val DEADLINE_MS = 45_000L
    private val running = AtomicBoolean(false)

    // Android 9's CarPowerManagementService.dump() prints this line. Filter on the head unit;
    // never collect the complete car-service dump or preserve the following timing fields.
    internal const val COMMAND = "dumpsys car_service | grep -E '^[[:space:]]*mCurrentState:PowerState' | head -n 2"
    private val powerLine = Regex("^\\s*mCurrentState:PowerState state:([0-9]{1,3}), param:([0-9]{1,3})(?:,mProcessingStartTime:-?[0-9]{1,19},mLastSleepEntryTime:-?[0-9]{1,19})?$")
    internal data class RawPower(val state: Int, val param: Int)
    internal fun parsePower(output: String?): RawPower? {
        val lines = output?.lineSequence()?.filter { it.isNotBlank() }?.toList().orEmpty()
        val match = lines.singleOrNull()?.let(powerLine::matchEntire) ?: return null
        val state = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
        val param = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
        return RawPower(state, param)
    }

    internal fun parked(speed: Float?, gear: String?) = speed?.isFinite() == true && speed == 0f && gear == "P"
    internal fun freshPark(speed: String?, status: String?, ageMs: Long): Boolean {
        // Don't let a partial number or truncated gear status confirm Park.
        if (ageMs !in 0L..GwmVehicleData.STALE_MILLIS) return false
        val gear = status?.trim()?.takeIf { it.matches(Regex("""[0-9]+(?:\.0+)?""")) }
            ?.substringBefore('.')?.toIntOrNull() ?: return false
        val value = speed?.trim()?.removeSuffix("km/h")?.trim() ?: return false
        return value.matches(Regex("""0+(?:\.0+)?""")) &&
            parked(value.toFloatOrNull(), GwmVehicleData.gearLabel(gear, null))
    }

    private fun confirmedPark(app: Context): Boolean {
        val before = SystemClock.elapsedRealtime()
        val values = GwmVehicleData.read(app, arrayOf(GwmVehicleData.SPEED, GwmVehicleData.GEAR_STATUS))
        return freshPark(values[GwmVehicleData.SPEED], values[GwmVehicleData.GEAR_STATUS],
            SystemClock.elapsedRealtime() - before)
    }

    internal fun timeout(elapsedMs: Long): Int =
        if (elapsedMs in 0L until DEADLINE_MS) minOf(3_000L, DEADLINE_MS - elapsedMs).toInt() else 0

    fun isRunning() = running.get()
    fun report(context: Context): String {
        val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: "not captured"
        return "H7 display power (observations only): " +
            if (!running.get() && text.startsWith("running")) text.replaceFirst("running", "interrupted") else text
    }

    fun start(context: Context): Boolean {
        if (!H7FuelDoorSide.leftForBuild() || !running.compareAndSet(false, true)) return false
        val app = context.applicationContext
        return try {
            Thread({
                try { capture(app) } finally { running.set(false) }
            }, "h7-display-power-diagnostic").apply { isDaemon = true }.start()
            true
        } catch (_: Exception) {
            running.set(false)
            false
        }
    }

    private fun capture(app: Context) {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val samples = mutableListOf<String>()
        var access = "not attempted"
        var result = "unavailable"
        var adb: LocalAdb? = null
        fun publish(status: String) {
            // Only a small number of relative-time, display, interactive and raw power observations.
            prefs.edit().putString(KEY, "$status; localAdb=$access; " + samples.joinToString(" | ")).apply()
        }
        val start = SystemClock.elapsedRealtime()
        fun elapsed() = SystemClock.elapsedRealtime() - start
        val timer = java.util.Timer("h7-display-power-timeout", true)
        try {
            publish("running")
            if (!confirmedPark(app)) {
                result = "not started: Park and zero speed not confirmed"
                return
            }
            val key = AdbKeys.loadExisting(app)
            if (timeout(elapsed()) == 0) return
            if (key != null) {
                val candidate = LocalAdb(key)
                adb = candidate
                // A per-read socket timeout alone doesn't bound a slowly streaming response.
                timer.schedule(object : java.util.TimerTask() {
                    override fun run() = candidate.cancelPendingOperations()
                }, (DEADLINE_MS - elapsed()).coerceAtLeast(0L))
                access = candidate.connect(mayAsk = false).name
            } else access = "no existing key"
            val displayManager = app.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
            for (index in 0 until SAMPLE_LIMIT) {
                if (timeout(elapsed()) == 0) break
                if (!confirmedPark(app)) {
                    result = "stopped: Park and zero speed not confirmed"
                    return
                }
                val at = elapsed()
                if (timeout(at) == 0) break
                val display = runCatching { displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.state }.getOrNull()
                val interactive = runCatching { power?.isInteractive }.getOrNull()
                val remaining = timeout(elapsed())
                if (remaining == 0) break
                val raw = if (access == LocalAdb.Access.READY.name)
                    parsePower(adb?.shell(COMMAND, remaining)) else null
                if (elapsed() > DEADLINE_MS) break
                samples += "+${at}ms display=${display ?: "unknown"} interactive=${interactive ?: "unknown"} " +
                    if (raw == null) "carPower=unavailable" else "carPower=${raw.state},${raw.param}"
                publish("running")
                if (index + 1 < SAMPLE_LIMIT && elapsed() + INTERVAL_MS < DEADLINE_MS)
                    Thread.sleep(INTERVAL_MS) else break
            }
            result = if (samples.size == SAMPLE_LIMIT) "complete" else "time limit"
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            result = "interrupted"
        } catch (_: Exception) {
            result = "unavailable"
        } finally {
            timer.cancel()
            runCatching { adb?.close() }
            runCatching { publish(result) }
        }
    }
}
