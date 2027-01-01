package com.shilapi.xcertplay

import com.andrerinas.openheadunit.DiConnectViews
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class ClusterThemeSwitchPreviewTest {
    @Test fun waitsOnlyForLocalMapFitThenShowsThemeInTheSameFrame() {
        val app = RuntimeEnvironment.getApplication()
        val aa = ClusterConnection.ANDROID_AUTO
        ClusterThemeStore.select(app, aa, ClusterThemes.FORGED_TOURING)
        val frame = ClusterThemeFrame(app, aa)
        frame.setMapWindow(DiConnectViews.MapWindow.FULL)
        var canPreview = false
        var requested: DiConnectViews.MapWindow? = null
        frame.setMapPreviewRequest {
            requested = it
            canPreview
        }
        assertNull(requested)
        ClusterThemeStore.select(app, aa, ClusterThemes.ROADBOOK)
        frame.onMapPreviewReady()
        assertEquals(ClusterThemes.FORGED_TOURING, frame.displayedThemeId)
        assertEquals(ClusterTheme.ROADBOOK_WINDOW, requested)
        canPreview = true
        frame.onMapPreviewReady()
        assertEquals(ClusterThemes.ROADBOOK, frame.displayedThemeId)

        ClusterThemeStore.select(app, aa, ClusterThemes.MODERN)
        frame.onMapPreviewReady()
        assertEquals(DiConnectViews.MapWindow.FULL, requested)
        assertEquals(ClusterThemes.MODERN, frame.displayedThemeId)
    }
}
