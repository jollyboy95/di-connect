package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import com.andrerinas.openheadunit.DiConnectViews
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClusterThemeFrameTest {
    @Test fun approvedRoadbookPaletteDoesNotInheritGlobalGreenOverride() {
        val app = RuntimeEnvironment.getApplication()
        ClusterThemeStore.saveTextColor(app, hud = false, color = Color.GREEN)
        val theme = requireNotNull(ClusterThemes.byId(ClusterThemes.ROADBOOK))
        val view = ThemedClusterView(app, theme, ClusterConnection.ANDROID_AUTO)
        view.layout(0, 0, 960, 360)
        view.setMapWindow(theme.projectionWindow)
        view.setSnapshot(GwmVehicleData.Snapshot(57f, "D", 68f, 400f, 20f, SystemClock.elapsedRealtime()))
        val bitmap = Bitmap.createBitmap(960, 360, Bitmap.Config.ARGB_8888)
        try {
            view.draw(Canvas(bitmap))
            val colours = (302 until 345).flatMap { y -> (236 until 307).map { x -> bitmap.getPixel(x, y) } }
            assertTrue(colours.contains(theme.text))
            assertTrue(!colours.contains(Color.GREEN))
            assertEquals(Color.GREEN, ClusterThemeStore.textColor(app, hud = false))
        } finally {
            bitmap.recycle()
            ClusterThemeStore.saveTextColor(app, hud = false, color = null)
        }
    }

    @Test fun pendingSelectionFollowsAttachedMapWithoutRecreatingTheFrame() {
        val app = RuntimeEnvironment.getApplication()
        val aa = ClusterConnection.ANDROID_AUTO
        ClusterThemeStore.select(app, aa, ClusterThemes.FORGED_TOURING)
        val frame = ClusterThemeFrame(app, aa)
        frame.setMapWindow(ClusterTheme.FORGED_WINDOW)
        assertEquals(ClusterThemes.FORGED_TOURING, frame.displayedThemeId)

        ClusterThemeStore.select(app, aa, ClusterThemes.ROADBOOK)
        frame.setMapWindow(ClusterTheme.FORGED_WINDOW)
        assertEquals(ClusterThemes.FORGED_TOURING, frame.displayedThemeId)
        frame.setMapWindow(ClusterTheme.ROADBOOK_WINDOW)
        assertEquals(ClusterThemes.ROADBOOK, frame.displayedThemeId)

        ClusterThemeStore.select(app, aa, ClusterThemes.MODERN)
        frame.setMapWindow(ClusterTheme.ROADBOOK_WINDOW)
        assertEquals(ClusterThemes.ROADBOOK, frame.displayedThemeId)
        frame.setMapWindow(DiConnectViews.MapWindow.FULL)
        assertEquals(ClusterThemes.MODERN, frame.displayedThemeId)
    }
}
