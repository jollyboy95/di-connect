package com.andrerinas.openheadunit.gwm

import android.app.Activity
import android.app.AlertDialog
import android.os.Handler
import android.os.Looper

/**
 * Parked slider window and lifecycle prototype. The host supplies observations and receives
 * an accepted proposal; this object has no access to any climate or vehicle service.
 */
internal class ClimateSliderPopover(
    private val activity: Activity,
    private val snapshot: () -> GwmVehicleData.Snapshot?,
    private val nowMillis: () -> Long,
    private val isProjectionVisible: () -> Boolean,
) {
    private val main = Handler(Looper.getMainLooper())
    private var active: AlertDialog? = null
    private var session: ParkedClimateSliderSession? = null
    private val checkVisibility = object : Runnable {
        override fun run() {
            if (session?.observe(snapshot(), nowMillis(), foreground()) == true) {
                main.postDelayed(this, 100)
            } else {
                close()
            }
        }
    }

    private fun foreground() = !activity.isFinishing && !activity.isDestroyed && isProjectionVisible()

    fun show(
        title: String,
        scale: ClimateSliderScale,
        initialValue: Float,
        format: (Float) -> String,
        onProposal: (Float) -> Unit,
    ): AlertDialog? {
        close()
        val initialPosition = scale.positionFor(initialValue) ?: return null
        val state = ParkedClimateSliderSession.open(scale, initialValue, snapshot(), nowMillis(), foreground()) ?: return null
        val panel = ClimateSliderPanel(activity, title, scale, initialPosition, format) { value ->
            scale.positionFor(value)?.let(state::preview)
            active?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = value != scale.valueAt(initialPosition)
        }
        val dialog = AlertDialog.Builder(activity)
            .setView(panel)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok, null)
            .create()
        dialog.setOnDismissListener {
            if (active === dialog) {
                state.close()
                session = null
                active = null
                main.removeCallbacks(checkVisibility)
            }
        }
        session = state
        active = dialog
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
            isEnabled = false
            setOnClickListener {
                val ticket = state.requestApply(snapshot(), nowMillis(), foreground())
                val proposal = ticket?.let {
                    state.takeForDispatch(it, snapshot(), nowMillis(), foreground())
                }
                close()
                if (proposal != null) onProposal(proposal)
            }
        }
        main.post(checkVisibility)
        return dialog
    }

    /** Call from the owning projection's pause, stop, and detach paths. */
    fun close() {
        main.removeCallbacks(checkVisibility)
        session?.close()
        session = null
        val previous = active
        active = null
        previous?.dismiss()
    }
}
