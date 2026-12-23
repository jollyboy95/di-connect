package com.shilapi.xcertplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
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
class DiConnectHomeScreenshotsTest {
    @Test @Config(sdk = [29], qualifiers = "en-w320dp-h700dp")
    fun compactHomeAtLargeFont() = capture("compact-en")

    @Test @Config(sdk = [29], qualifiers = "en-w1000dp-h700dp")
    fun fullHomeAtLargeFont() = capture("full-en")

    @Test @Config(sdk = [29], qualifiers = "ar-ldrtl-w320dp-h700dp")
    fun compactRtlHomeAtLargeFont() = capture("compact-ar")

    @Test @Config(sdk = [29], qualifiers = "ar-ldrtl-w960dp-h540dp-land-mdpi")
    fun wideRtlHomeAtLargeFont() = capture("wide-ar")

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-mdpi")
    fun wideStartInLightMode() = capture("wide-light", AppAppearance.LIGHT, 1f)

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-mdpi")
    fun wideStartInDarkMode() = capture("wide-dark", AppAppearance.DARK, 1f)

    @Test @Config(sdk = [29], qualifiers = "en-w720dp-h450dp-land-mdpi")
    fun midsizeLargeText() = capture("midsize-large")

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-mdpi")
    fun wideCustomAccent() = capture("wide-accent", fontScale = 1f, accent = 1)

    @Test @Config(sdk = [29], qualifiers = "en-w720dp-h450dp-land-mdpi")
    fun midsizeStartInDarkMode() = capture("midsize-dark", AppAppearance.DARK, 1f)

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-mdpi")
    fun gwmWideStartShowsOneDirectHotspotShortcut() = capture("gwm-wide", fontScale = 1f, gwm = true)

    @Test @Config(sdk = [29], qualifiers = "en-w320dp-h700dp")
    fun gwmCompactStartShowsDirectHotspotShortcutAtLargeFont() = capture("gwm-compact", gwm = true)

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-mdpi")
    fun gwmWideStartShowsTheCompletedBandCheckBesideManualRecovery() =
        capture("gwm-band-result", fontScale = 1f, gwm = true, bandResult = "8:40:10 AM 5 GHz only")

    @Test @Config(sdk = [29], qualifiers = "en-w320dp-h700dp")
    fun gwmCompactStartShowsProgressWithoutStartingAnotherCheck() =
        capture("gwm-band-working", gwm = true, bandChecking = true)

    @Test @Config(sdk = [29], qualifiers = "en-w1920dp-h1080dp-land-mdpi")
    fun h7Native() = headUnit("h7")

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-xhdpi")
    fun h7HighDensity() = headUnit("h7-dense")

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-xhdpi")
    fun h7ErrorAndUpdate() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ReflectionHelpers.setField(activity, "setupError", "Connection unavailable")
            ReflectionHelpers.setField(activity, "availableUpdate", com.shilapi.xcertplay.update.UpdateRelease(
                "fixture", "fixture.apk", "", ""))
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            assertTrue(descendants(root).single { it.tag == "start-details" }.performClick())
            root.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            root.layout(0, 0, 1920, root.measuredHeight)
            for (message in listOf("Connection unavailable", activity.getString(R.string.update_available_home))) {
                assertTrue(descendants(root).filterIsInstance<TextView>().any { it.isShown && it.text.toString() == message })
            }
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            try {
                root.draw(Canvas(bitmap))
                val file = File("build/reports/di-connect-home/h7-error-update.png")
                file.parentFile.mkdirs()
                file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally { bitmap.recycle() }
        } finally { controller.pause().stop().destroy() }
    }

    @Test @Config(sdk = [29], qualifiers = "en-w1920dp-h1080dp-land-mdpi")
    fun h7Update() = headUnit("h7-update", true)

    @Test @Config(sdk = [29], qualifiers = "en-w960dp-h540dp-land-xhdpi")
    fun h7DenseUpdate() = headUnit("h7-dense-update", true)

    private fun headUnit(prefix: String, withUpdate: Boolean = false) {
        val app = RuntimeEnvironment.getApplication()
        AirPlayPersistence.saveGwmForced(app, true)
        AirPlayPersistence.saveAppAppearance(app, AppAppearance.DARK)
        val updates = com.shilapi.xcertplay.update.UpdateAvailability
        if (withUpdate) updates.save(app, com.shilapi.xcertplay.update.UpdateRelease(
            "v99.0.0", "DiPlay.apk", "https://example.com/DiPlay.apk", "https://example.com/SHA256SUMS.txt"))
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            assertEquals("home", ReflectionHelpers.getField<String>(activity, "page"))
            val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
            val scroll = descendants(root).filterIsInstance<android.widget.ScrollView>().single()
            fun frame(name: String) {
                root.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, 1920, 1080)
                val bitmap = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
                try {
                    root.draw(Canvas(bitmap))
                    val file = File("build/reports/di-connect-home/$prefix-$name.png")
                    file.parentFile.mkdirs()
                    file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                } finally { bitmap.recycle() }
            }
            fun button(id: Int) = descendants(root).filterIsInstance<TextView>().single {
                it.isClickable && it.text.toString() == activity.getString(id)
            }
            frame("idle")
            val nav = listOf(R.string.car_home, R.string.connect, R.string.di_connect_themes, R.string.settings).map(::button)
            fun verifyNavigation() {
                nav.forEach {
                    val rect = Rect(0, 0, it.width, it.height)
                    root.offsetDescendantRectToMyCoords(it, rect)
                    assertTrue("navigation $rect", rect.top >= scroll.bottom && rect.bottom <= root.height &&
                        rect.left >= 0 && rect.right <= root.width && it.height >= 48 * activity.resources.displayMetrics.density)
                }
            }
            verifyNavigation()
            val details = descendants(root).single { it.tag == "start-details" }
            val entry = Rect(0, 0, details.width, details.height)
            root.offsetDescendantRectToMyCoords(details, entry)
            assertTrue("setup $entry viewport ${scroll.height}", entry.bottom <= scroll.bottom)
            val hotspot = button(R.string.open_car_hotspot_settings)
            val shortcut = Rect(0, 0, hotspot.width, hotspot.height)
            root.offsetDescendantRectToMyCoords(hotspot, shortcut)
            assertTrue("hotspot $shortcut viewport ${scroll.height}", hotspot.isShown && scroll.scrollY == 0 &&
                shortcut.top >= 0 && shortcut.bottom <= scroll.bottom && shortcut.right <= root.width &&
                !Rect.intersects(shortcut, entry))
            val updateLabel = activity.getString(R.string.update_available_home)
            if (withUpdate) {
                val update = button(R.string.update_available_home)
                val badge = Rect(0, 0, update.width, update.height)
                root.offsetDescendantRectToMyCoords(update, badge)
                val status = ReflectionHelpers.getField<TextView>(activity, "status")
                val live = Rect(0, 0, status.width, status.height)
                root.offsetDescendantRectToMyCoords(status, live)
                assertTrue("update $badge status $live", update.isShown && update.isFocusable &&
                    badge.height() >= 48 * activity.resources.displayMetrics.density &&
                    badge.left >= 0 && badge.top >= 0 && badge.right <= root.width &&
                    badge.bottom <= scroll.bottom && !Rect.intersects(live, badge) &&
                    !Rect.intersects(entry, badge) && !Rect.intersects(shortcut, badge))
                assertTrue(update.layout.height <= update.height - update.paddingTop - update.paddingBottom)
                details.performClick()
                frame("details")
                assertTrue(update.isShown && update.isClickable)
                return
            }
            assertTrue(descendants(root).filterIsInstance<TextView>().none { it.text == updateLabel })
            assertTrue(hotspot.performClick())
            val intent = org.robolectric.Shadows.shadowOf(activity).nextStartedActivity
            assertTrue(intent.action in listOf("com.android.settings.WIFI_TETHER_SETTINGS", android.provider.Settings.ACTION_WIRELESS_SETTINGS))
            assertTrue(details.isShown)
            val auto = button(R.string.di_connect_connect_android_auto)
            val apple = button(R.string.connect_phone)
            for (action in listOf(auto, apple)) {
                val tile = action.parent as View
                assertTrue(tile.width > 480 && tile.height >= 360)
                val rect = Rect(0, 0, tile.width, tile.height)
                root.offsetDescendantRectToMyCoords(tile, rect)
                assertTrue(rect.left > 600 && rect.right <= root.width && rect.bottom <= root.height)
            }
            fun bind(cp: Boolean, aa: Boolean) {
                ReflectionHelpers.callInstanceMethod<Unit>(activity, "bindStartStatus",
                    ReflectionHelpers.ClassParameter(Boolean::class.javaPrimitiveType!!, cp),
                    ReflectionHelpers.ClassParameter(Boolean::class.javaPrimitiveType!!, cp),
                    ReflectionHelpers.ClassParameter(Boolean::class.javaPrimitiveType!!, aa))
            }
            bind(false, true)
            frame("android-auto")
            assertEquals(activity.getString(R.string.di_connect_open_android_auto), auto.text.toString())
            bind(true, false)
            frame("carplay")
            assertEquals(activity.getString(R.string.open_carplay), apple.text.toString())
            bind(false, false)
            assertTrue(details.performClick())
            frame("setup")
            verifyNavigation()
            assertTrue(button(R.string.connection_setup).isShown)
            assertTrue(!auto.isShown)
            scroll.scrollTo(0, scroll.getChildAt(0).height)
            frame("controls")
            verifyNavigation()
            val restart = button(R.string.di_connect_restart)
            val bounds = Rect(0, 0, restart.width, restart.height)
            root.offsetDescendantRectToMyCoords(restart, bounds)
            assertTrue(bounds.bottom <= scroll.bottom)
            val toggle = descendants(root).filterIsInstance<android.widget.Switch>().single {
                it.contentDescription == activity.getString(R.string.connect_when_diplay_opens)
            }
            val before = DiPlayPreferences.autoConnect(activity)
            toggle.setOnCheckedChangeListener(null)
            toggle.performClick()
            assertEquals(!before, toggle.isChecked)
            assertEquals(before, DiPlayPreferences.autoConnect(activity))
            button(R.string.connect).performClick()
            frame("returned")
            assertTrue(auto.isShown && scroll.scrollY == 0)
            assertTrue(details.performClick())
            activity.onBackPressedDispatcher.onBackPressed()
            assertTrue(auto.isShown)
            button(R.string.car_home).performClick()
            val homeIntent = org.robolectric.Shadows.shadowOf(activity).nextStartedActivity
            assertEquals(android.content.Intent.ACTION_MAIN, homeIntent.action)
            assertTrue(homeIntent.hasCategory(android.content.Intent.CATEGORY_HOME))
            if (prefix == "h7") {
                button(R.string.settings).performClick()
                assertEquals("settings", ReflectionHelpers.getField<String>(activity, "page"))
            } else {
                button(R.string.di_connect_themes).performClick()
                assertEquals("themes", ReflectionHelpers.getField<String>(activity, "page"))
            }
        } finally {
            if (withUpdate) updates.clearAllForTest(app)
            controller.pause().stop().destroy()
        }
    }

    private fun capture(name: String, appearance: AppAppearance = AppAppearance.DARK,
                        fontScale: Float = 1.5f, gwm: Boolean = false,
                        bandChecking: Boolean = false, bandResult: String? = null, accent: Int = 0) {
        RuntimeEnvironment.setFontScale(fontScale)
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        val previousAccent = DiConnectAccent.index(activity)
        try {
            DiConnectAccent.save(activity, accent)
            AirPlayPersistence.saveAppAppearance(activity, appearance)
            if (gwm) AirPlayPersistence.saveGwmForced(activity, true)
            if (bandChecking) ReflectionHelpers.setField(activity, "hotspotBandCheckInProgress", true)
            if (bandResult != null) ReflectionHelpers.setField(activity, "hotspotBandCheckResult", bandResult)
            ReflectionHelpers.setField(activity, "page", "home")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            val metrics = activity.resources.displayMetrics
            val width = (activity.resources.configuration.screenWidthDp * metrics.density).toInt()
            val details = descendants(root).singleOrNull { it.tag == "start-details" }
            fun layoutStart() {
                root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                root.layout(0, 0, width, root.measuredHeight)
            }
            layoutStart()
            if (details != null) {
                val height = (activity.resources.configuration.screenHeightDp * metrics.density).toInt()
                root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, width, height)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                try {
                    root.draw(Canvas(bitmap))
                    val file = File("build/reports/di-connect-home/$name-primary.png")
                    file.parentFile.mkdirs()
                    file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                } finally { bitmap.recycle() }
            }
            fun action(id: Int) = descendants(root).filterIsInstance<TextView>().single {
                it.isClickable && it.text.toString() == activity.getString(id)
            }
            fun bounds(view: View): Rect = Rect(0, 0, view.width, view.height).also {
                (root as ViewGroup).offsetDescendantRectToMyCoords(view, it)
            }
            val aa = action(R.string.di_connect_connect_android_auto)
            val carPlay = action(R.string.connect_phone)
            if (details != null) {
                assertTrue(bounds(details).top >= maxOf(bounds(aa).bottom, bounds(carPlay).bottom))
                assertTrue(details.performClick())
                layoutStart()
            }
            val setup = action(R.string.connection_setup)
            val shortcuts = listOf(R.string.settings, R.string.di_connect_themes, R.string.di_connect_restart).map(::action)
            val hotspot = if (gwm) action(R.string.open_car_hotspot_settings) else null
            val bandCheck = if (gwm) action(R.string.settings_gwm_hotspot_5ghz_now) else null
            if (details == null) hotspot?.let {
                assertTrue("Direct hotspot settings follows Connection setup", bounds(it).top >= bounds(setup).bottom)
            }
            if (bandCheck != null && hotspot != null) {
                assertTrue(bounds(bandCheck).top >= bounds(if (details == null) hotspot else setup).bottom)
                assertEquals(!bandChecking, bandCheck.isEnabled)
            } else {
                assertTrue(descendants(root).filterIsInstance<TextView>()
                    .none { it.text.toString() == activity.getString(R.string.settings_gwm_hotspot_5ghz_now) })
            }
            val bandState = if (bandChecking) activity.getString(R.string.settings_gwm_hotspot_5ghz_working) else bandResult
            bandState?.let { state ->
                assertTrue(descendants(root).filterIsInstance<TextView>().any { it.isShown && it.text.toString() == state })
            }
            for (button in listOf(aa, carPlay, setup) + shortcuts + listOfNotNull(hotspot, bandCheck)) {
                assertTrue("Start action must have enough touch area: ${button.text} is ${button.width}×${button.height}px at density ${metrics.density}",
                    button.width >= (48 * metrics.density).toInt() &&
                        button.height >= (48 * metrics.density).toInt())
                val layout = requireNotNull(button.layout)
                for (line in 0 until layout.lineCount) {
                    assertEquals("Start label must fit: ${button.text}", 0, layout.getEllipsisCount(line))
                }
                assertTrue("Start label must not be clipped: ${button.text}",
                    layout.height <= button.height - button.compoundPaddingTop - button.compoundPaddingBottom)
            }
            if (details == null) assertTrue("Setup follows both projection actions",
                bounds(setup).top >= maxOf(bounds(aa).bottom, bounds(carPlay).bottom))
            if (activity.resources.configuration.screenWidthDp <= 320 && fontScale >= 1.3f) {
                assertTrue("Large text gets full-width Theme and Restart buttons on a compact screen",
                    bounds(action(R.string.di_connect_restart)).top >= bounds(action(R.string.di_connect_themes)).bottom)
            }
            for (id in listOf(R.string.connect_with_usb, R.string.choose_iphone,
                R.string.settings, R.string.di_connect_themes, R.string.di_connect_restart)) {
                assertTrue("Existing shortcut stays visible: ${activity.getString(id)}", action(id).isShown)
            }
            val image = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            try {
                root.draw(Canvas(image))
                val file = File("build/reports/di-connect-home/$name.png")
                file.parentFile.mkdirs()
                file.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally { image.recycle() }

            if (details != null) {
                action(R.string.connect).performClick()
                layoutStart()
            }
            if (name == "wide-dark" || name == "wide-light") {
                // Replace both listeners before exercising the surrounding tiles.
                val taps = mutableListOf<TextView>()
                val actions = listOf(aa, carPlay)
                actions.forEach { button -> button.setOnClickListener { taps.add(button) } }
                actions.forEach { button ->
                    val tile = button.parent as View
                    button.isEnabled = true
                    assertTrue(tile.performClick())
                    button.isEnabled = false
                    tile.performClick()
                }
                assertEquals(actions, taps)
            }
            details?.performClick()
            assertTrue(setup.performClick())
            assertEquals("connection", ReflectionHelpers.getField<String>(activity, "page"))
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "navigateBack")
            assertEquals("home", ReflectionHelpers.getField<String>(activity, "page"))
        } finally {
            DiConnectAccent.save(activity, previousAccent)
            controller.pause().stop().destroy()
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
    }
}
