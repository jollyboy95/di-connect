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

    private fun capture(name: String, appearance: AppAppearance = AppAppearance.DARK,
                        scale: Float = 1f, accent: Int = 0) {
        RuntimeEnvironment.setFontScale(scale)
        val app = RuntimeEnvironment.getApplication()
        val oldAccent = DiConnectAccent.index(app)
        val oldAppearance = AirPlayPersistence.loadAppAppearance(app)
        DiConnectAccent.save(app, accent)
        AirPlayPersistence.saveAppAppearance(app, appearance)
        val intent = Intent(app, DiPlayActivity::class.java).putExtra("page", "settings")
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java, intent).setup()
        val activity = controller.get()
        try {
            val config = activity.resources.configuration
            val density = activity.resources.displayMetrics.density
            fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY)
            fun snapshot(state: String) {
                val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                root.measure(exact(config.screenWidthDp), exact(config.screenHeightDp))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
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
