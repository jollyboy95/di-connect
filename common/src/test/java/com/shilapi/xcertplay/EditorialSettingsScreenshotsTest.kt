package com.shilapi.xcertplay

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.Switch
import com.shilapi.xcertplay.host.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorialSettingsScreenshotsTest {
    @Test @Config(sdk = [29], qualifiers = "en-w1280dp-h720dp-land-mdpi")
    fun wideDark() = capture("wide-dark")

    @Test @Config(sdk = [29], qualifiers = "en-w1280dp-h720dp-land-mdpi")
    fun wideLight() = capture("wide-light", AppAppearance.LIGHT)

    @Test @Config(sdk = [29], qualifiers = "en-w1440dp-h900dp-land-mdpi")
    fun wideLargeAccent() = capture("wide-accent", scale = 1.5f, accent = 1)

    @Test @Config(sdk = [29], qualifiers = "en-w720dp-h450dp-land-mdpi")
    fun midsize() = capture("midsize", scale = 1.25f)

    @Test @Config(sdk = [29], qualifiers = "ar-ldrtl-w320dp-h700dp-xhdpi")
    fun compactArabic() = capture("compact-ar", scale = 1.5f)

    @Test @Config(sdk = [29], qualifiers = "en-w1920dp-h1080dp-land-mdpi")
    fun h7Settings() = capture("h7", fromConnect = true)

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-xhdpi")
    fun h7DenseSettings() = capture("dense", accent = 6, fromConnect = true)

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-xhdpi")
    fun h7DaySettings() = capture("day", AppAppearance.LIGHT, fromConnect = true)

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h400dp-land-mdpi")
    fun shortRail() = capture("short")

    @Test @Config(sdk = [29], qualifiers = "ar-ldrtl-w1440dp-h800dp-land-mdpi")
    fun rtlRail() = capture("rtl", scale = 1.5f)

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-xhdpi")
    fun settingsFooterRoutesWithoutStartingProjection() {
        for ((index, expected) in listOf(0 to "settings", 1 to "home", 2 to "themes", 3 to "settings")) {
            val app = RuntimeEnvironment.getApplication()
            val intent = Intent(app, DiPlayActivity::class.java).putExtra("page", "settings")
            val controller = Robolectric.buildActivity(DiPlayActivity::class.java, intent).setup()
            val activity = controller.get()
            try {
                val footer = activity.window.decorView.findViewWithTag<ViewGroup>("settings-navigation")
                assertTrue(footer.getChildAt(index).performClick())
                assertEquals(expected, ReflectionHelpers.getField<String>(activity, "page"))
                val started = org.robolectric.Shadows.shadowOf(activity).nextStartedActivity
                if (index == 0) {
                    assertEquals(Intent.ACTION_MAIN, started.action)
                    assertTrue(started.hasCategory(Intent.CATEGORY_HOME))
                } else org.junit.Assert.assertNull(started)
            } finally { controller.pause().stop().destroy() }
        }
    }

    private fun capture(name: String, appearance: AppAppearance = AppAppearance.DARK,
                        scale: Float = 1f, accent: Int = 0, fromConnect: Boolean = false) {
        RuntimeEnvironment.setFontScale(scale)
        val app = RuntimeEnvironment.getApplication()
        val oldAccent = DiConnectAccent.index(app)
        val oldAppearance = AirPlayPersistence.loadAppAppearance(app)
        DiConnectAccent.save(app, accent)
        AirPlayPersistence.saveAppAppearance(app, appearance)
        val intent = Intent(app, DiPlayActivity::class.java).putExtra("page", "settings")
        val controller = if (fromConnect) Robolectric.buildActivity(DiPlayActivity::class.java).setup()
            else Robolectric.buildActivity(DiPlayActivity::class.java, intent).setup()
        val activity = controller.get()
        try {
            if (fromConnect) {
                assertEquals("home", ReflectionHelpers.getField<String>(activity, "page"))
                val settings = descendants(activity.window.decorView).filterIsInstance<android.widget.Button>()
                    .single { it.text.toString() == activity.getString(R.string.settings) }
                assertTrue(settings.performClick())
                assertEquals("settings", ReflectionHelpers.getField<String>(activity, "page"))
            }
            val config = activity.resources.configuration
            val density = activity.resources.displayMetrics.density
            fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY)
            fun snapshot(state: String, heightDp: Int = config.screenHeightDp) {
                val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                root.measure(exact(config.screenWidthDp), exact(heightDp))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                val footer = root.findViewWithTag<ViewGroup>("settings-navigation")
                assertEquals(4, footer.childCount)
                assertTrue(footer.getChildAt(3).isSelected)
                assertEquals(root.height - root.paddingBottom, footer.bottom)
                for (pane in descendants(root).filterIsInstance<ScrollView>()) {
                    val bounds = Rect(0, 0, pane.width, pane.height)
                    (root as ViewGroup).offsetDescendantRectToMyCoords(pane, bounds)
                    assertTrue("$name $state $bounds footer ${footer.top}", bounds.bottom <= footer.top && pane.height > 0)
                }
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                try {
                    // In compact layouts the root itself scrolls. Supply the translation
                    // normally applied by the parent when drawing its child.
                    root.draw(Canvas(bitmap).apply { translate(0f, -root.scrollY.toFloat()) })
                    val file = File("build/reports/di-connect-home/settings-$name-$state.png")
                    file.parentFile.mkdirs()
                    file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                } finally { bitmap.recycle() }
            }
            snapshot("overview")
            val scroll = ReflectionHelpers.getField<ScrollView>(activity, "rootScroll")
            if (fromConnect) {
                val rail = ReflectionHelpers.getField<ScrollView>(activity, "settingsRailScroll")
                val list = (rail.getChildAt(0) as ViewGroup).getChildAt(0) as ViewGroup
                assertEquals(SettingsCategory.entries.size, list.childCount)
                for (i in 0 until list.childCount) {
                    val item = list.getChildAt(i)
                    assertTrue(item.isFocusable && item.isClickable)
                    rail.scrollTo(0, item.top)
                    val y = list.top + item.top - rail.scrollY
                    assertTrue(y >= 0 && y + item.height <= rail.height)
                    assertEquals(0, scroll.scrollY)
                }
                scroll.scrollTo(0, scroll.getChildAt(0).height)
                assertTrue(scroll.getChildAt(0).bottom - scroll.scrollY <= scroll.height)
                snapshot("last")
                rail.scrollTo(0, 0)
                scroll.scrollTo(0, 0)
            }
            fun reveal(view: View) {
                scroll.scrollTo(0, 0)
                val rect = Rect(0, 0, view.width, view.height)
                scroll.offsetDescendantRectToMyCoords(view, rect)
                scroll.scrollTo(0, (rect.top - scroll.height / 5).coerceAtLeast(0))
                assertTrue(scroll.scrollY > 0)
            }
            val language = activity.getString(R.string.settings_open_category,
                activity.getString(R.string.language_section_title))
            val cards = descendants(scroll).filter { it.contentDescription == language }.single()
            val auto = descendants(scroll).filterIsInstance<Switch>().single {
                it.contentDescription == activity.getString(R.string.connect_when_diplay_opens)
            }
            val saved = DiPlayPreferences.autoConnect(activity)
            assertEquals(saved, auto.isChecked)
            // Exercise only the view. Never invoke the preference or connection callback.
            auto.setOnCheckedChangeListener(null)
            auto.performClick()
            assertEquals(!saved, auto.isChecked)
            assertEquals(saved, DiPlayPreferences.autoConnect(activity))
            auto.isChecked = saved
            reveal(auto)
            snapshot("quick")
            reveal(cards)
            snapshot("categories")
            assertTrue(cards.performClick())
            assertEquals(SettingsCategory.LANGUAGE, ReflectionHelpers.getField<SettingsCategory>(activity, "settingsCategory"))
            snapshot("language")
            val languageButton = descendants(ReflectionHelpers.getField<ScrollView>(activity, "rootScroll"))
                .filterIsInstance<android.widget.Button>().single {
                    it.text.startsWith(activity.getString(R.string.language_app_language))
                }
            assertTrue(languageButton.layout.height <= languageButton.height -
                languageButton.compoundPaddingTop - languageButton.compoundPaddingBottom)
            if (fromConnect) {
                val search = activity.getString(R.string.settings_search)
                descendants(activity.window.decorView).single { it.contentDescription == search }.performClick()
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                val editor = descendants(activity.window.decorView).filterIsInstance<android.widget.EditText>()
                    .single { it.contentDescription == search }
                editor.setText("frame rate")
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                snapshot("search-reduced-height", config.screenHeightDp * 2 / 3)
                assertTrue(editor.hasFocus())
                assertEquals("frame rate", editor.text.toString())
                val popup = ReflectionHelpers.getField<android.widget.PopupWindow>(activity, "settingsSearchPopup")
                assertTrue(popup.isShowing)
                val results = popup.contentView
                results.layout(0, 0, results.measuredWidth, results.measuredHeight)
                val bitmap = Bitmap.createBitmap(results.width, results.height, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(bitmap)
                    popup.background?.apply {
                        setBounds(0, 0, bitmap.width, bitmap.height)
                        draw(canvas)
                    }
                    results.draw(canvas)
                    File("build/reports/di-connect-home/settings-$name-results.png").outputStream().use {
                        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                } finally { bitmap.recycle() }
                activity.onBackPressedDispatcher.onBackPressed()
                snapshot("search-closed")
                // Follow the same rail actions as a driver, without invoking any device controls.
                for (category in listOf(SettingsCategory.CONNECTION, SettingsCategory.DISPLAY,
                    SettingsCategory.AUDIO, SettingsCategory.APPEARANCE, SettingsCategory.DIAGNOSTICS)) {
                    val rail = ReflectionHelpers.getField<ScrollView>(activity, "settingsRailScroll")
                    val list = (rail.getChildAt(0) as ViewGroup).getChildAt(0) as ViewGroup
                    val item = list.getChildAt(category.ordinal)
                    rail.scrollTo(0, item.top)
                    assertTrue(item.performClick())
                    assertEquals(category, ReflectionHelpers.getField<SettingsCategory>(activity, "settingsCategory"))
                    val key = category.name.lowercase(java.util.Locale.ROOT)
                    snapshot(key)
                    val pane = ReflectionHelpers.getField<ScrollView>(activity, "rootScroll")
                    if (category == SettingsCategory.CONNECTION) {
                        fun actionBounds(id: Int): Rect {
                            val control = descendants(pane).filterIsInstance<android.widget.Button>()
                                .single { it.text.toString() == activity.getString(id) }
                            val bounds = Rect(0, 0, control.width, control.height)
                            pane.offsetDescendantRectToMyCoords(control, bounds)
                            assertTrue("$name $key ${control.text}: $bounds / ${pane.height}",
                                bounds.top >= 0 && bounds.bottom <= pane.height && bounds.height() >= 48 * density)
                            return bounds
                        }
                        val autoPanel = actionBounds(R.string.settings_di_connect_aa_advanced)
                        val setupPanel = actionBounds(R.string.open_connection_setup)
                        assertTrue(autoPanel.right < setupPanel.left)
                    }
                    if (category == SettingsCategory.APPEARANCE) {
                        for (index in DiConnectAccent.CHOICES.indices) {
                            val swatch = descendants(pane).single {
                                it.contentDescription == "${activity.getString(R.string.settings_accent)} ${index + 1}"
                            }
                            val bounds = Rect(0, 0, swatch.width, swatch.height)
                            pane.offsetDescendantRectToMyCoords(swatch, bounds)
                            assertTrue(bounds.left >= 0 && bounds.right <= pane.width &&
                                bounds.width() >= 48 * density && bounds.height() >= 48 * density)
                        }
                    }
                    val contents = pane.getChildAt(0)
                    pane.scrollTo(0, contents.height)
                    assertTrue(contents.bottom - pane.scrollY <= pane.height)
                    if (pane.scrollY > 0) snapshot("$key-end")
                }
            }
            activity.onBackPressedDispatcher.onBackPressed()
            val expanded = SettingsLayoutPolicy.isExpanded(config.screenWidthDp, config.screenHeightDp, config.fontScale)
            assertEquals(if (expanded) "home" else "settings", ReflectionHelpers.getField<String>(activity, "page"))
            if (!expanded) assertEquals(SettingsCategory.OVERVIEW,
                ReflectionHelpers.getField<SettingsCategory>(activity, "settingsCategory"))
        } finally {
            controller.pause().stop().destroy()
            DiConnectAccent.save(app, oldAccent)
            AirPlayPersistence.saveAppAppearance(app, oldAppearance)
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
    }
}
