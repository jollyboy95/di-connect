package com.shilapi.xcertplay

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class StarterConceptRetirementTest {
    private val app = RuntimeEnvironment.getApplication()
    private val feed = sequenceOf(File("../_integration/themes.json"), File("_integration/themes.json"))
        .first { it.isFile }.readText()
    private val starters = ThemePacks.parse(feed).filter { it.category == ThemeCategory.CONCEPT }
    private val old = "pack-concept-oval"
    private val custom = "pack-concept-oval-custom"

    // Simulate a cold app process. Robolectric can reuse the singleton between cases.
    @org.junit.Before @org.junit.After fun resetMemoryCache() {
        ThemePacks::class.java.getDeclaredField("loaded").apply { isAccessible = true }.set(null, null)
    }

    @Test fun previousInstallRemainsResolvableButCannotReappearInGallery() {
        val original = starters.single { it.id == old }.copy(name = "Previous Oval")
        val imported = original.copy(id = custom, name = "Custom")
        File(app.filesDir, "theme-packs.json").writeText(ThemePacks.serialize(starters.filterNot { it.id == old } + original + imported))
        ClusterThemeStore.setFavourites(app, mapOf(old to true, custom to true))
        for (c in ClusterConnection.entries) {
            ClusterThemeStore.select(app, c, old)
            assertEquals(original, ClusterThemeStore.selected(app, c))
            checkGallery(c)
        }
        ThemePacks.install(app, feed)
        assertEquals(imported, ClusterThemes.byId(custom))
        assertEquals(setOf(old, custom), ClusterThemeStore.favourites(app))
        for (c in ClusterConnection.entries) {
            checkGallery(c)
            assertEquals(original, ClusterThemeStore.selected(app, c))
            ClusterThemeStore.select(app, c, custom)
            assertEquals(imported, ClusterThemeStore.selected(app, c))
        }
    }

    @Test fun freshRefreshSkipsOnlyTheRetiredIdsAndMissingChoiceFallsBack() {
        assertEquals(23, starters.size)
        val expected = ThemePacks.parse(feed) - starters.toSet()
        assertEquals(expected.size, ThemePacks.install(app, feed).added)
        assertEquals(expected, ThemePacks.cached())
        assertEquals(0, ThemePacks.install(app, feed).added)
        for (c in ClusterConnection.entries) {
            ClusterThemeStore.select(app, c, old)
            assertEquals(ClusterThemes.defaultFor(c), ClusterThemeStore.selected(app, c))
            checkGallery(c)
        }
    }

    private fun checkGallery(c: ClusterConnection) {
        val choices = ClusterThemes.availableFor(c).filter { it.id != "split-test" }
        val tiles = ClusterThemeFamilies.browseByCategory(choices).values.flatten().flatten()
        assertTrue(tiles.none { tile -> starters.any { it.id == tile.id } })
        assertTrue(tiles.containsAll(ClusterThemes.builtIn.filter { it.availableFor(c) && it.id != "split-test" }))
        if (ClusterThemes.byId(custom) != null) assertTrue(tiles.any { it.id == custom })
    }
}
