package com.shilapi.xcertplay

import android.content.Context
import android.content.SharedPreferences

/** Presentation preference only; never restarts the projection session or changes CarPlay. */
internal object AndroidAutoHudLayout {
    const val SHOW_REMAINING_DISTANCE = "show_remaining_distance"

    fun preferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("android_auto_hud_layout", Context.MODE_PRIVATE)

    fun showRemainingDistance(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(SHOW_REMAINING_DISTANCE, true)

    fun saveShowRemainingDistance(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(SHOW_REMAINING_DISTANCE, enabled).apply()
    }
}
