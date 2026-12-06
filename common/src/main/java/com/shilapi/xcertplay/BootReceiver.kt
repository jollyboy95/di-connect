package com.shilapi.xcertplay

import com.shilapi.xcertplay.diagnostics.ConnectionTimeline
import com.shilapi.xcertplay.diagnostics.ConnectionTimeline.Source
import com.shilapi.xcertplay.diagnostics.ConnectionTimeline.State
import com.shilapi.xcertplay.diagnostics.ConnectionTimeline.Reason
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.shilapi.xcertplay.telecom.PhoneAudioRoute

/** Starts the CarPlay host after boot when the user has enabled the startup option. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        ConnectionTimeline.current.record(Source.BOOT, State.RECEIVED)
        // Starts the watcher for other apps' calls when that setting is on, even without opening DiPlay.
        PhoneAudioRoute.attach(context)
        AdbSwitch.keepOn(context)
        val launchEnabled = AirPlayPersistence.loadAutoStartOnBoot(context)
        StartupDiagnosticSnapshot.received(context, launchEnabled)
        if (!launchEnabled) {
            ConnectionTimeline.current.record(Source.BOOT, State.DISABLED)
            return
        }

        val launch = Intent(context, DiPlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        }
        try {
            context.startActivity(launch)
            ConnectionTimeline.current.record(Source.BOOT, State.LAUNCH_REQUESTED)
            StartupDiagnosticSnapshot.launchResult(context)
        } catch (error: RuntimeException) {
            ConnectionTimeline.current.record(Source.BOOT, State.FAILED, Reason.START_REJECTED)
            StartupDiagnosticSnapshot.launchResult(context, error)
            Log.w(TAG, "Boot auto-start could not launch DiPlayActivity", error)
        }
    }

    private companion object {
        const val TAG = "xcertplay-boot"
    }
}
