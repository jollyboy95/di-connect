package com.shilapi.xcertplay

import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.shilapi.xcertplay.host.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "en-w1000dp-h700dp")
class DiConnectThemesScreenTest {
    private fun views(activity: DiPlayActivity): Sequence<View> {
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        fun walk(v: View): Sequence<View> = sequence { yield(v); if (v is ViewGroup) for (i in 0 until v.childCount) yieldAll(walk(v.getChildAt(i))) }
        return walk(root)
    }

    private fun texts(activity: DiPlayActivity) =
        views(activity).filterIsInstance<TextView>().map { it.text.toString() }.toList()

    @Test fun hotspotCardOffersSettingsAlongsideTheReadOnlyBandCheck() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            val card = LinearLayout(activity)
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "gwmHotspotControls",
                ReflectionHelpers.ClassParameter.from(LinearLayout::class.java, card))
            val actions = (0 until card.childCount).mapNotNull { card.getChildAt(it) as? TextView }
                .filter { it.isClickable }.map { it.text.toString() }
            val check = actions.indexOf(activity.getString(R.string.settings_gwm_hotspot_5ghz_now))
            assertTrue(check >= 0)
            assertEquals(activity.getString(R.string.open_car_hotspot_settings), actions.getOrNull(check + 1))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun homeHasThemesAndRestartAndTheTabsSwitchTheGallery() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ReflectionHelpers.setField(activity, "page", "home")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            val home = texts(activity)
            assertTrue(activity.getString(R.string.di_connect_themes) in home)
            assertTrue(activity.getString(R.string.di_connect_restart) in home)

            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            var shown = texts(activity)
            assertTrue(activity.getString(R.string.di_connect_android_auto) in shown)
            assertTrue(activity.getString(R.string.di_connect_carplay) in shown)
            assertTrue(activity.getString(R.string.di_connect_theme_modern) in shown)

            ReflectionHelpers.setField(activity, "themesTab", 1)
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            shown = texts(activity)
            assertTrue(activity.getString(R.string.di_connect_theme_glass) in shown)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    @Config(qualifiers = "en-w480dp-h320dp-land-xhdpi")
    fun newSwatchesAreReachableAndKeepProjectionChoicesIndependent() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, ClusterConnection.ANDROID_AUTO, ClusterThemes.MODERN)
            ClusterThemeStore.select(activity, ClusterConnection.CARPLAY, ClusterThemes.GLASS)
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")

            fun swatch(name: String) = views(activity).filterIsInstance<TextView>()
                .first { it.contentDescription?.toString() == name && it.parent.parent is HorizontalScrollView }
            assertTrue(swatch("Eucalypt Tour").performClick())
            assertTrue(swatch("Eucalypt Tour").isSelected)
            assertEquals("eucalypt-tour", ClusterThemeStore.selected(activity, ClusterConnection.ANDROID_AUTO).id)

            val carPlayTab = activity.getString(R.string.di_connect_carplay)
            views(activity).filterIsInstance<TextView>().first { it.text.toString() == carPlayTab }.performClick()
            // Grand Tourer leads the twin-dial tile, including its Midnight Sapphire variant.
            val luxuryCategory = activity.getString(R.string.di_connect_theme_category_luxury)
            views(activity).filterIsInstance<TextView>().first { it.text.toString() == luxuryCategory }.performClick()
            assertTrue(swatch("Midnight Sapphire").performClick())
            ReflectionHelpers.setField(activity, "themesCategory", null as ThemeCategory?)
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            assertTrue(swatch("Midnight Sapphire").isSelected)
            assertEquals("midnight-sapphire", ClusterThemeStore.selected(activity, ClusterConnection.CARPLAY).id)
            assertEquals("eucalypt-tour", ClusterThemeStore.selected(activity, ClusterConnection.ANDROID_AUTO).id)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
