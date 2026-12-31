package com.shilapi.xcertplay

import android.app.AlertDialog
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.shilapi.xcertplay.host.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "en-w1000dp-h700dp")
class DiConnectThemesScreenTest {
    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
    }

    private fun views(activity: DiPlayActivity) =
        descendants(activity.findViewById<ViewGroup>(android.R.id.content))

    private fun texts(activity: DiPlayActivity) =
        views(activity).filterIsInstance<TextView>().map { it.text.toString() }.toList()

    @Test fun hotspotCardOffersSettingsAlongsideTheReadOnlyBandCheck() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            val card = LinearLayout(activity)
            val result = "Example band check result"
            val clusterScan = "Example cluster scan result"
            ReflectionHelpers.setField(activity, "gwmScanResult", clusterScan)
            ReflectionHelpers.setField(activity, "hotspotBandCheckResult", result)
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "gwmHotspotControls",
                ReflectionHelpers.ClassParameter.from(LinearLayout::class.java, card))
            val actions = (0 until card.childCount).mapNotNull { card.getChildAt(it) as? TextView }
                .filter { it.isClickable }.map { it.text.toString() }
            val check = actions.indexOf(activity.getString(R.string.settings_gwm_hotspot_5ghz_now))
            assertTrue(check >= 0)
            assertEquals(activity.getString(R.string.open_car_hotspot_settings), actions.getOrNull(check + 1))
            val visible = descendants(card).filterIsInstance<TextView>().map { it.text.toString() }.toList()
            val settings = visible.indexOf(activity.getString(R.string.open_car_hotspot_settings))
            assertTrue(settings >= 0)
            assertEquals(result, visible.getOrNull(settings + 1))
            assertTrue(clusterScan !in visible)
            assertEquals(activity.getString(R.string.settings_gwm_hotspot_band_help), visible.getOrNull(settings + 2))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    @Config(qualifiers = "en-w960dp-h540dp-land-mdpi")
    fun wideGalleryShowsThreeCardsBeforeThemeCustomisation() = assertBrowseFirstGallery(3)

    @Test
    @Config(qualifiers = "en-w800dp-h480dp-land-mdpi")
    fun midsizeGalleryKeepsTwoReadableCards() = assertBrowseFirstGallery(2)

    @Test
    @Config(qualifiers = "ar-rSA-ldrtl-w600dp-h360dp-land-xhdpi")
    fun compactRightToLeftGalleryKeepsOneCardAtLargeTextSize() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        try {
            assertBrowseFirstGallery(1)
        } finally {
            org.robolectric.RuntimeEnvironment.setFontScale(1f)
        }
    }

    private fun assertBrowseFirstGallery(columns: Int) {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, ClusterConnection.ANDROID_AUTO, ClusterThemes.MODERN)
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            val restart = views(activity).filterIsInstance<TextView>().single {
                it.isClickable && it.text.toString() == activity.getString(R.string.di_connect_restart)
            }
            assertTrue(restart.minimumHeight >= (48 * activity.resources.displayMetrics.density).toInt())
            assertTrue(restart.performClick())
            val confirmation = ShadowAlertDialog.getLatestAlertDialog() as AlertDialog
            assertTrue(confirmation.isShowing)
            confirmation.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(confirmation.isShowing)
            val card = views(activity).filterIsInstance<LinearLayout>().single {
                it.isFocusable && it.contentDescription?.toString() == activity.getString(R.string.di_connect_theme_modern)
            }
            val firstRow = card.parent as ViewGroup
            val gallery = firstRow.parent as ViewGroup
            val cards = (0 until firstRow.childCount).map(firstRow::getChildAt).filterIsInstance<LinearLayout>()
            assertEquals(columns, cards.size)
            val directActions = listOf(R.string.settings_gwm_cluster_text_color, R.string.settings_gwm_hud_text_color,
                R.string.di_connect_themes_same, R.string.di_connect_theme_hud,
                R.string.di_connect_theme_directions_preview, R.string.di_connect_themes_get_more,
                R.string.di_connect_themes_import)
            val search = views(activity).filterIsInstance<TextView>().single {
                it.isClickable && it.text.toString() == activity.getString(R.string.di_connect_theme_search)
            }
            assertTrue(gallery.indexOfChild(search.parent as View) in 0 until gallery.indexOfChild(firstRow))
            for (id in directActions) {
                val action = views(activity).filterIsInstance<TextView>().single {
                    it.isClickable && it.text.toString().substringBefore(" · ") == activity.getString(id)
                }
                assertTrue(gallery.indexOfChild(action.parent as View) > gallery.indexOfChild(firstRow))
            }
            assertEquals(ClusterThemes.MODERN, ClusterThemeStore.selected(activity, ClusterConnection.ANDROID_AUTO).id)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun connectOpensSeparateGlassCardsInTech() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ReflectionHelpers.setField(activity, "page", "home")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            fun tap(id: Int) = assertTrue(views(activity).filterIsInstance<TextView>()
                .first { it.isClickable && it.text.toString() == activity.getString(id) }.performClick())
            tap(R.string.di_connect_themes)
            tap(R.string.di_connect_theme_category_tech)
            val carPlay = ClusterThemeStore.selected(activity, ClusterConnection.CARPLAY).id
            val pins = ClusterThemeStore.favourites(activity)
            for (id in listOf(ClusterThemes.LIQUID_CHROMATIC, ClusterThemes.PRISMATIC)) {
                val theme = requireNotNull(ClusterThemes.byId(id))
                assertTrue(views(activity).filterIsInstance<LinearLayout>()
                    .first { it.isFocusable && it.contentDescription == theme.name }.performClick())
                assertEquals(id, ClusterThemeStore.selected(activity, ClusterConnection.ANDROID_AUTO).id)
                assertEquals(carPlay, ClusterThemeStore.selected(activity, ClusterConnection.CARPLAY).id)
                assertEquals(pins, ClusterThemeStore.favourites(activity))
            }
        } finally { controller.pause().stop().destroy() }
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

    @Test fun cachedStarterIsAbsentFromConceptSearchAndPinnedCards() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        val cache = ThemePacks::class.java.getDeclaredField("loaded").apply { isAccessible = true }
        val prior = cache.get(null)
        val old = ClusterTheme("pack-concept-oval", "Oval", ThemeCategory.CONCEPT, layout = ClusterTheme.Layout.OVAL_FRAME)
        val custom = old.copy(id = "pack-my-oval", name = "My Oval")
        try {
            cache.set(null, listOf(old, custom))
            ClusterThemeStore.setFavourites(activity, mapOf(old.id to true, custom.id to true))
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.setField(activity, "themesTab", 0)
            ReflectionHelpers.setField(activity, "themesCategory", ThemeCategory.CONCEPT)
            fun cards(): List<String> {
                ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
                val names = views(activity).filterIsInstance<LinearLayout>().filter { it.isClickable }
                    .mapNotNull { it.contentDescription?.toString() }.toList()
                assertTrue(custom.name in names)
                assertFalse(old.name in names)
                return names
            }
            assertTrue("Forged Touring" in cards())
            ReflectionHelpers.setField(activity, "themesQuery", "Oval")
            cards()
            ReflectionHelpers.setField(activity, "themesQuery", "")
            ReflectionHelpers.setField(activity, "themesFavouritesOnly", true)
            cards()
        } finally {
            cache.set(null, prior)
            controller.pause().stop().destroy()
        }
    }

    @Test fun forgedTouringIsAnOptionalAndroidAutoThemeAndPreservesLinkedCarPlay() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        val aa = ClusterConnection.ANDROID_AUTO
        val cp = ClusterConnection.CARPLAY
        try {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, aa, ClusterThemes.MODERN)
            ClusterThemeStore.setSameForBoth(activity, true)
            ClusterThemeStore.select(activity, aa, "grand-tourer")
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.setField(activity, "themesTab", 0)
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            val conceptTitle = activity.getString(R.string.di_connect_theme_category_concept)
            assertTrue(views(activity).filterIsInstance<TextView>().first {
                it.isClickable && it.text.toString() == conceptTitle
            }.performClick())
            fun card() = views(activity).filterIsInstance<LinearLayout>().firstOrNull {
                it.isClickable && it.contentDescription?.toString() == "Forged Touring"
            }
            assertTrue(views(activity).none {
                it.isClickable && it.contentDescription?.toString() in setOf("Wide Stage", "Skyline")
            })
            assertFalse(card()!!.isSelected)
            assertEquals("grand-tourer", ClusterThemeStore.selected(activity, aa).id)
            assertTrue(card()!!.performClick())
            assertTrue(card()!!.isSelected)
            assertEquals(ClusterThemes.FORGED_TOURING, ClusterThemeStore.selected(activity, aa).id)
            assertEquals("grand-tourer", ClusterThemeStore.selected(activity, cp).id)
            assertEquals(ClusterTheme.FORGED_WINDOW, ClusterThemeStore.selected(activity, aa).projectionWindow)

            ReflectionHelpers.setField(activity, "themesTab", 1)
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            assertEquals(null, card())
            ClusterThemeStore.select(activity, cp, "chronograph")
            assertEquals("chronograph", ClusterThemeStore.selected(activity, cp).id)
            assertEquals(ClusterThemes.FORGED_TOURING, ClusterThemeStore.selected(activity, aa).id)
            ClusterThemeStore.select(activity, cp, ClusterThemes.FORGED_TOURING)
            assertEquals("chronograph", ClusterThemeStore.selected(activity, cp).id)
        } finally {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, aa, ClusterThemes.MODERN)
            ClusterThemeStore.select(activity, cp, ClusterThemes.GLASS)
            controller.pause().stop().destroy()
        }
    }

    @Test fun junctionLensIsAnOptionalAndroidAutoThemeAndPreservesLinkedCarPlay() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        val aa = ClusterConnection.ANDROID_AUTO
        val cp = ClusterConnection.CARPLAY
        try {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, aa, ClusterThemes.MODERN)
            ClusterThemeStore.setSameForBoth(activity, true)
            ClusterThemeStore.select(activity, aa, "grand-tourer")
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.setField(activity, "themesTab", 0)
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            val conceptTitle = activity.getString(R.string.di_connect_theme_category_concept)
            assertTrue(views(activity).filterIsInstance<TextView>().first {
                it.isClickable && it.text.toString() == conceptTitle
            }.performClick())
            fun card() = views(activity).filterIsInstance<LinearLayout>().firstOrNull {
                it.isClickable && it.contentDescription?.toString() == "Junction Lens"
            }
            assertFalse(card()!!.isSelected)
            assertEquals("grand-tourer", ClusterThemeStore.selected(activity, aa).id)
            assertTrue(card()!!.performClick())
            assertTrue(card()!!.isSelected)
            assertEquals(ClusterThemes.JUNCTION_LENS, ClusterThemeStore.selected(activity, aa).id)
            assertEquals("grand-tourer", ClusterThemeStore.selected(activity, cp).id)
            assertEquals(ClusterTheme.JUNCTION_WINDOW, ClusterThemeStore.selected(activity, aa).projectionWindow)

            ReflectionHelpers.setField(activity, "themesTab", 1)
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            assertEquals(null, card())
            ClusterThemeStore.select(activity, cp, "chronograph")
            assertEquals("chronograph", ClusterThemeStore.selected(activity, cp).id)
            assertEquals(ClusterThemes.JUNCTION_LENS, ClusterThemeStore.selected(activity, aa).id)
            ClusterThemeStore.select(activity, cp, ClusterThemes.JUNCTION_LENS)
            assertEquals("chronograph", ClusterThemeStore.selected(activity, cp).id)
        } finally {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, aa, ClusterThemes.MODERN)
            ClusterThemeStore.select(activity, cp, ClusterThemes.GLASS)
            controller.pause().stop().destroy()
        }
    }

    @Test fun retiredThemeIdsResolveWithoutChangingCarPlayLinkOrUnrelatedPins() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val raw = app.getSharedPreferences("xcertplay_airplay", android.content.Context.MODE_PRIVATE)
        val aa = ClusterConnection.ANDROID_AUTO
        val cp = ClusterConnection.CARPLAY
        try {
            for (retired in listOf(ClusterThemes.WIDE_STAGE, ClusterThemes.SKYLINE)) {
                assertEquals(null, ClusterThemes.byId(retired))
                raw.edit().putString("cluster_theme_android_auto", retired)
                    .putString("cluster_theme_carplay", "grand-tourer")
                    .putBoolean("cluster_theme_same_for_both", false).apply()
                assertEquals(ClusterThemes.FORGED_TOURING, ClusterThemeStore.selected(app, aa).id)
                assertEquals("grand-tourer", ClusterThemeStore.selected(app, cp).id)
                ClusterThemeStore.setSameForBoth(app, true)
                assertEquals("grand-tourer", raw.getString("cluster_theme_carplay", null))
                assertEquals("grand-tourer", ClusterThemeStore.selected(app, cp).id)
                ClusterThemeStore.select(app, cp, "chronograph")
                assertEquals(retired, raw.getString("cluster_theme_android_auto", null))
                assertEquals("chronograph", ClusterThemeStore.selected(app, cp).id)
            }
            raw.edit().putStringSet("cluster_theme_favourites",
                setOf(ClusterThemes.WIDE_STAGE, ClusterThemes.SKYLINE, "midnight-sapphire")).apply()
            assertEquals(setOf(ClusterThemes.FORGED_TOURING, "midnight-sapphire"), ClusterThemeStore.favourites(app))
            ClusterThemeStore.setFavourites(app, mapOf(ClusterThemes.FORGED_TOURING to false))
            assertEquals(setOf("midnight-sapphire"), ClusterThemeStore.favourites(app))
            assertEquals(setOf("midnight-sapphire"), raw.getStringSet("cluster_theme_favourites", null))
        } finally {
            raw.edit().remove("cluster_theme_android_auto").remove("cluster_theme_carplay")
                .remove("cluster_theme_same_for_both").remove("cluster_theme_favourites").apply()
        }
    }

    @Test fun favouritesPinAnExactColourWithoutApplyingItAndFilterForTheConnection() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, ClusterConnection.ANDROID_AUTO, ClusterThemes.MODERN)
            ClusterThemeStore.select(activity, ClusterConnection.CARPLAY, ClusterThemes.GLASS)
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")

            fun clickText(title: Int) {
                assertTrue(views(activity).filterIsInstance<TextView>()
                    .first { it.isClickable && it.text.toString() == activity.getString(title) }.performClick())
            }
            fun clickAction(description: Int, name: String) {
                assertTrue(views(activity).first {
                    it.isClickable && it.contentDescription?.toString() == activity.getString(description, name)
                }.performClick())
            }
            val modern = activity.getString(R.string.di_connect_theme_modern)
            clickText(R.string.di_connect_theme_favourites)
            assertTrue(activity.getString(R.string.di_connect_theme_favourites_empty) in texts(activity))
            clickText(R.string.di_connect_theme_category_everyday)
            val pin = views(activity).filterIsInstance<TextView>().single {
                it.contentDescription?.toString() == activity.getString(R.string.di_connect_theme_pin_named, modern)
            }
            assertEquals("☆", pin.text.toString())
            assertEquals((48 * activity.resources.displayMetrics.density + .5f).toInt(), pin.layoutParams.width)
            assertEquals(pin.layoutParams.width, pin.layoutParams.height)
            clickAction(R.string.di_connect_theme_pin_named, modern)
            clickAction(R.string.di_connect_theme_manage_favourites_named, "Horizon")
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            val colours = dialog.listView
            val action = activity.getString(R.string.di_connect_theme_pin_named, "Eucalypt Tour")
            val index = (0 until colours.count).first { colours.getItemAtPosition(it).toString() == action }
            assertTrue(colours.performItemClick(null, index, colours.adapter.getItemId(index)))
            shadowOf(Looper.getMainLooper()).idle()

            assertEquals(setOf(ClusterThemes.MODERN, "eucalypt-tour"), ClusterThemeStore.favourites(activity))
            clickText(R.string.di_connect_theme_favourites)
            assertTrue("Eucalypt Tour" in texts(activity))
            assertFalse("Horizon" in texts(activity))
            clickText(R.string.di_connect_carplay)
            assertFalse(views(activity).any {
                it.contentDescription?.toString() == activity.getString(R.string.di_connect_theme_unpin_named, modern)
            })
            clickText(R.string.di_connect_android_auto)
            clickAction(R.string.di_connect_theme_unpin_named, "Eucalypt Tour")
            assertFalse("Eucalypt Tour" in texts(activity))
            assertEquals(setOf(ClusterThemes.MODERN), ClusterThemeStore.favourites(activity))
            assertEquals(ClusterThemes.MODERN, ClusterThemeStore.selected(activity, ClusterConnection.ANDROID_AUTO).id)
            assertEquals(ClusterThemes.GLASS, ClusterThemeStore.selected(activity, ClusterConnection.CARPLAY).id)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    @Config(qualifiers = "en-w480dp-h320dp-land-xhdpi")
    fun themeSearchFindsVariantsAndFiltersTheCurrentConnection() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, ClusterConnection.ANDROID_AUTO, ClusterThemes.MODERN)
            ClusterThemeStore.select(activity, ClusterConnection.CARPLAY, ClusterThemes.GLASS)
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")

            fun tap(resource: Int) {
                val name = activity.getString(resource)
                assertTrue(views(activity).filterIsInstance<TextView>()
                    .first { it.isClickable && it.text.toString() == name }.performClick())
            }
            fun search(query: String) {
                tap(R.string.di_connect_theme_search)
                val dialog = ShadowAlertDialog.getLatestAlertDialog()
                descendants(dialog.window!!.decorView).filterIsInstance<EditText>().single().setText(query)
                assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick())
                shadowOf(Looper.getMainLooper()).idle()
            }

            search("  EUCALYPT  ")
            assertTrue("Eucalypt Tour" in texts(activity))
            assertFalse("Horizon" in texts(activity))
            assertEquals(ClusterThemes.MODERN, ClusterThemeStore.selected(activity, ClusterConnection.ANDROID_AUTO).id)
            search("Modern")
            assertTrue(activity.getString(R.string.di_connect_theme_modern) in texts(activity))
            tap(R.string.di_connect_carplay)
            assertFalse(activity.getString(R.string.di_connect_theme_modern) in texts(activity))
            assertTrue(activity.getString(R.string.di_connect_theme_search_empty) in texts(activity))
            tap(R.string.di_connect_theme_clear_search)
            assertTrue(activity.getString(R.string.di_connect_theme_glass) in texts(activity))
            assertEquals(ClusterThemes.GLASS, ClusterThemeStore.selected(activity, ClusterConnection.CARPLAY).id)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    @Config(qualifiers = "en-w480dp-h320dp-land-xhdpi")
    fun inUseShortcutReturnsToTheSelectedVariantInItsFamilyCategory() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, ClusterConnection.ANDROID_AUTO, ClusterThemes.MODERN)
            ClusterThemeStore.select(activity, ClusterConnection.CARPLAY, "midnight-sapphire")
            ClusterThemeStore.setFavourites(activity, mapOf(ClusterThemes.MODERN to true))
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")

            fun tap(text: String) {
                assertTrue(views(activity).filterIsInstance<TextView>()
                    .first { it.isClickable && it.text.toString() == text }.performClick())
            }
            tap(activity.getString(R.string.di_connect_carplay))
            tap(activity.getString(R.string.di_connect_theme_favourites))
            assertTrue(activity.getString(R.string.di_connect_theme_favourites_empty) in texts(activity))
            tap(activity.getString(R.string.di_connect_theme_open_in_use, "Midnight Sapphire"))
            val sport = activity.getString(R.string.di_connect_theme_category_sport)
            assertTrue(views(activity).filterIsInstance<TextView>()
                .any { it.isSelected && it.text.toString() == sport })
            assertTrue(views(activity).filterIsInstance<android.widget.LinearLayout>()
                .any { it.isSelected && it.isFocusable && it.contentDescription?.toString() == "Midnight Sapphire" })
            assertEquals(ClusterThemes.MODERN, ClusterThemeStore.selected(activity, ClusterConnection.ANDROID_AUTO).id)
            assertEquals("midnight-sapphire", ClusterThemeStore.selected(activity, ClusterConnection.CARPLAY).id)
            assertEquals(setOf(ClusterThemes.MODERN), ClusterThemeStore.favourites(activity))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun neonRibbonOpensUnderNightAndDoesNotAppearAsASportSwatch() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, ClusterConnection.ANDROID_AUTO, ClusterThemes.MODERN)
            ClusterThemeStore.select(activity, ClusterConnection.CARPLAY, "neon-ribbon")
            ClusterThemeStore.setFavourites(activity, mapOf("neon-ribbon" to true))
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            fun tap(text: String) = assertTrue(views(activity).filterIsInstance<TextView>()
                .first { it.isClickable && it.text.toString() == text }.performClick())
            fun cards() = views(activity).filterIsInstance<android.widget.LinearLayout>()
                .filter { it.isFocusable }
            tap(activity.getString(R.string.di_connect_carplay))
            tap(activity.getString(R.string.di_connect_theme_category_sport))
            assertTrue(cards().any { it.contentDescription?.toString() == "Ribbon" })
            assertTrue(views(activity).none { it.contentDescription?.toString() == "Neon Ribbon" })
            tap(activity.getString(R.string.di_connect_theme_open_in_use, "Neon Ribbon"))
            val night = activity.getString(R.string.di_connect_theme_category_night)
            assertTrue(views(activity).filterIsInstance<TextView>()
                .any { it.isSelected && it.text.toString() == night })
            assertTrue(cards().any { it.isSelected && it.contentDescription?.toString() == "Neon Ribbon" })
            tap(activity.getString(R.string.di_connect_theme_favourites))
            assertTrue(cards().any { it.contentDescription?.toString() == "Neon Ribbon" })
            assertEquals("neon-ribbon", ClusterThemeStore.selected(activity, ClusterConnection.CARPLAY).id)
            assertEquals(ClusterThemes.MODERN, ClusterThemeStore.selected(activity, ClusterConnection.ANDROID_AUTO).id)
            assertEquals(setOf("neon-ribbon"), ClusterThemeStore.favourites(activity))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    @Config(qualifiers = "ar-rSA-ldrtl-w480dp-h320dp-land-xhdpi")
    fun galleryActionLabelsFitAtLargeTextSize() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            val root = activity.findViewById<ViewGroup>(android.R.id.content)
            val width = activity.resources.displayMetrics.widthPixels
            val height = activity.resources.displayMetrics.heightPixels
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, width, height)
            val actions = listOf(R.string.settings_gwm_cluster_text_color, R.string.settings_gwm_hud_text_color,
                R.string.di_connect_themes_same, R.string.di_connect_theme_hud,
                R.string.settings_gwm_card_position, R.string.di_connect_theme_directions_preview,
                R.string.di_connect_themes_get_more, R.string.di_connect_themes_import)
            for (id in actions) {
                val label = activity.getString(id)
                val button = views(activity).filterIsInstance<TextView>().single {
                    it.isClickable && it.text.toString().substringBefore(" · ") == label
                }
                assertEquals(label, ViewGroup.LayoutParams.MATCH_PARENT, button.layoutParams.width)
                val lines = requireNotNull(button.layout)
                assertTrue(label, lines.height <= button.height - button.compoundPaddingTop - button.compoundPaddingBottom)
                for (line in 0 until lines.lineCount) assertEquals(label, 0, lines.getEllipsisCount(line))
            }
        } finally {
            controller.pause().stop().destroy()
            org.robolectric.RuntimeEnvironment.setFontScale(1f)
        }
    }

    @Test
    @Config(qualifiers = "en-w960dp-h540dp-land-mdpi")
    fun galleryToolbarSharesSpaceAndOnlySavesNavigationCardOnConfirmation() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, ClusterConnection.ANDROID_AUTO, "horizon")
            ClusterThemeStore.select(activity, ClusterConnection.CARPLAY, ClusterThemes.GLASS)
            ClusterThemeStore.resetGuidanceCard(activity, "horizon")
            ClusterThemeStore.setDirectionsCard(activity, false)
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            fun control(label: String) = views(activity).filterIsInstance<TextView>()
                .single { it.isClickable && it.text.toString() == label }
            fun editor() = control(activity.getString(R.string.settings_gwm_card_position)).let {
                assertTrue(it.performClick())
                ShadowAlertDialog.getLatestAlertDialog()
            }
            val navigation = control(activity.getString(R.string.settings_gwm_card_position))
            val toolbar = navigation.parent as ViewGroup
            val gallery = toolbar.parent as ViewGroup
            val colour = views(activity).filterIsInstance<TextView>().single {
                it.isClickable && it.text.toString().startsWith(activity.getString(R.string.settings_gwm_cluster_text_color) + " · ")
            }
            assertTrue(gallery.indexOfChild(toolbar) < gallery.indexOfChild(colour.parent as View))
            assertTrue(navigation.parent === control(activity.getString(R.string.di_connect_theme_search)).parent)
            assertTrue(navigation.parent === control(activity.getString(R.string.di_connect_theme_open_in_use, "Horizon")).parent)
            fun changeDraft(dialog: AlertDialog) {
                val contents = descendants(dialog.window!!.decorView)
                contents.filterIsInstance<android.widget.CheckBox>().single().isChecked = true
                assertTrue(contents.filterIsInstance<TextView>().single { it.text.toString() == "→" }.performClick())
                assertFalse(ClusterThemeStore.directionsCard(activity))
                assertEquals(0 to 0, ClusterThemeStore.guidanceOffset(activity, "horizon"))
            }
            editor().let { changeDraft(it); assertTrue(it.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()) }
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(ClusterThemeStore.directionsCard(activity))
            assertEquals(0 to 0, ClusterThemeStore.guidanceOffset(activity, "horizon"))
            editor().let { changeDraft(it); assertTrue(it.getButton(AlertDialog.BUTTON_POSITIVE).performClick()) }
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(ClusterThemeStore.directionsCard(activity))
            assertEquals(2 to 0, ClusterThemeStore.guidanceOffset(activity, "horizon"))
            assertEquals(0 to 0, ClusterThemeStore.guidanceOffset(activity, ClusterThemes.GLASS))
            assertEquals(ClusterThemes.GLASS, ClusterThemeStore.selected(activity, ClusterConnection.CARPLAY).id)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    @Config(qualifiers = "en-w960dp-h540dp-land-mdpi")
    fun galleryColourControlsShareOneRowWithoutMergingTheirPickers() {
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            fun control(id: Int) = views(activity).filterIsInstance<TextView>().single {
                it.isClickable && it.text.toString().substringBefore(" · ") == activity.getString(id)
            }
            val cluster = control(R.string.settings_gwm_cluster_text_color)
            val hud = control(R.string.settings_gwm_hud_text_color)
            assertTrue(cluster.parent === hud.parent)
            assertEquals(0, cluster.layoutParams.width)
            assertEquals(0, hud.layoutParams.width)
            assertTrue(cluster.compoundDrawablesRelative[0] != null && hud.compoundDrawablesRelative[0] != null)
            assertTrue(cluster.performClick())
            val clusterPicker = ShadowAlertDialog.getLatestAlertDialog()
            assertEquals(activity.getString(R.string.settings_gwm_cluster_text_color), shadowOf(clusterPicker).title.toString())
            clusterPicker.dismiss()
            assertTrue(hud.performClick())
            val hudPicker = ShadowAlertDialog.getLatestAlertDialog()
            assertEquals(activity.getString(R.string.settings_gwm_hud_text_color), shadowOf(hudPicker).title.toString())
            hudPicker.dismiss()
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    @Config(qualifiers = "en-w480dp-h320dp-land-xhdpi")
    fun refreshedArcChoicesShowStyleNamesAndPreserveIndependentSelections() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        val controller = Robolectric.buildActivity(DiPlayActivity::class.java).setup()
        val activity = controller.get()
        try {
            val aa = ClusterConnection.ANDROID_AUTO
            val cp = ClusterConnection.CARPLAY
            ClusterThemeStore.setSameForBoth(activity, false)
            ClusterThemeStore.select(activity, aa, "vector")
            ClusterThemeStore.select(activity, cp, ClusterThemes.GLASS)
            ReflectionHelpers.setField(activity, "page", "themes")
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "render")
            fun style(name: String) = views(activity).filterIsInstance<TextView>().single {
                it.contentDescription?.toString() == name && it.parent.parent is HorizontalScrollView
            }
            assertEquals("Vector", style("Vector").text.toString())
            assertEquals("Solar", style("Solar").text.toString())
            assertTrue(style("Vector").isSelected)
            assertTrue(style("Solar").performClick())
            assertTrue(style("Solar").isSelected)
            assertEquals("solar", ClusterThemeStore.selected(activity, aa).id)
            assertEquals(ClusterThemes.GLASS, ClusterThemeStore.selected(activity, cp).id)
            assertTrue(style("Vector").performClick())
            assertEquals("vector", ClusterThemeStore.selected(activity, aa).id)
        } finally {
            controller.pause().stop().destroy()
            org.robolectric.RuntimeEnvironment.setFontScale(1f)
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
            fun card(name: String) = views(activity).filterIsInstance<LinearLayout>()
                .first { it.isFocusable && it.contentDescription == name }
            fun category(id: Int) = views(activity).filterIsInstance<TextView>()
                .first { it.isClickable && it.text.toString() == activity.getString(id) }.performClick()
            assertTrue(category(R.string.di_connect_theme_category_luxury))
            assertTrue(card("Grand Tourer").performClick())
            assertTrue(category(R.string.di_connect_theme_category_sport))
            assertTrue(card("Twin Turbo").performClick())
            assertTrue(card("Midnight Sapphire").performClick())
            assertTrue(card("Midnight Sapphire").isSelected)
            assertEquals("midnight-sapphire", ClusterThemeStore.selected(activity, ClusterConnection.CARPLAY).id)
            assertEquals("eucalypt-tour", ClusterThemeStore.selected(activity, ClusterConnection.ANDROID_AUTO).id)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
