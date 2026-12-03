package com.shilapi.xcertplay

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class ClusterTextColorTest {
    @Test fun hudAndClusterColorsAreIndependent() {
        val context = RuntimeEnvironment.getApplication()
        try {
            ClusterThemeStore.saveTextColor(context, true, Color.CYAN)
            ClusterThemeStore.saveTextColor(context, false, Color.MAGENTA)
            assertEquals(Color.CYAN, HudThemeStyle.of(context, ClusterConnection.CARPLAY).text)
            assertEquals(Color.MAGENTA, ClusterThemeStore.projectedTextColor(context, Color.WHITE))
            ClusterThemeStore.saveTextColor(context, false, null)
            assertNull(ClusterThemeStore.textColor(context, false))
            assertEquals(Color.WHITE, ClusterThemeStore.projectedTextColor(context, Color.WHITE))
            assertEquals(Color.CYAN, HudThemeStyle.of(context, ClusterConnection.CARPLAY).text)
        } finally {
            ClusterThemeStore.saveTextColor(context, true, null)
            ClusterThemeStore.saveTextColor(context, false, null)
        }
    }
}
