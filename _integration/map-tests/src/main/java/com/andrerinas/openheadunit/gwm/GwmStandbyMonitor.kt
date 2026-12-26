package com.andrerinas.openheadunit.gwm

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Per Android Auto session. Start and stop on the service's main thread. */
internal class GwmStandbyMonitor(
    context: Context,
    private val scope: CoroutineScope,
    private val onStandbyChanged: (Boolean) -> Unit,
) {
    private val app = context.applicationContext
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.Main) {
            val state = HavalPowerState()
            val keys = arrayOf("sys.basic.ivi_power_mode")
            while (isActive) {
                val mode = withContext(Dispatchers.IO) { GwmClimateBar.readKeys(app, keys)[keys[0]] }
                state.change(mode)?.let(onStandbyChanged)
                delay(500L)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

/** H7 factory modes observed across ignition off (local) and driver door open (standby). */
internal class HavalPowerState {
    private var lastStandby: Boolean? = null

    fun change(mode: Float?): Boolean? {
        val standby = when (mode) {
            2f -> true
            3f, 4f -> false
            else -> return null
        }
        if (standby == lastStandby) return null
        lastStandby = standby
        return standby
    }
}
