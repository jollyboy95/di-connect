package com.shilapi.xcertplay

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class ClusterThemeFamilyTest {
    @Test fun categoryBrowsingKeepsNeonRibbonUnderNightWithoutRegroupingOtherFinishes() {
        val themes = ClusterThemes.builtIn
        for (connection in ClusterConnection.entries) {
            val available = themes.filter { it.availableFor(connection) }
            val categories = ClusterThemeFamilies.browseByCategory(available)
            assertEquals(available.map { it.id }.sorted(),
                categories.values.flatten().flatten().map { it.id }.sorted())
            fun family(category: ThemeCategory, id: String) =
                categories.getValue(category).single { variants -> variants.any { it.id == id } }
            assertEquals(listOf("horizon", "coastline", "eucalypt-tour"),
                family(ThemeCategory.EVERYDAY, "horizon").map { it.id })
            assertEquals(listOf("vector", "solar"), family(ThemeCategory.TECH, "vector").map { it.id })
            assertEquals(listOf("ribbon"), family(ThemeCategory.SPORT, "ribbon").map { it.id })
            assertEquals(listOf("neon-ribbon"), family(ThemeCategory.NIGHT, "neon-ribbon").map { it.id })
            for ((id, category) in listOf("grand-tourer" to ThemeCategory.LUXURY,
                "twin-turbo" to ThemeCategory.SPORT, "midnight-sapphire" to ThemeCategory.SPORT)) {
                assertEquals(listOf(id), family(category, id).map { it.id })
            }
            if (connection == ClusterConnection.ANDROID_AUTO) {
                assertEquals(3, family(ThemeCategory.LUXURY_INSPIRED, ClusterThemes.CHROMATIC_NOIR).size)
            } else {
                assertEquals(null, categories[ThemeCategory.LUXURY_INSPIRED])
            }
        }
    }

    @Test fun sameGeometryPackPalettesJoinBuiltInFamiliesWithoutLosingTheirIds() {
        val pack = sequenceOf(File("../_integration/themes.json"), File("_integration/themes.json"))
            .first { it.isFile }.readText().let(ThemePacks::parse).associateBy { it.id }
        val builtIn = ClusterThemes.builtIn.associateBy { it.id }
        for ((originalId, rawPackId) in listOf(
            "tower" to "forest", "horizon" to "candy-deck", "vector" to "glacier",
            "circuit" to "lava", "halo" to "sunset-orbit",
        )) {
            val original = builtIn.getValue(originalId)
            val variant = pack.getValue(ThemePacks.ID_PREFIX + rawPackId)
            assertEquals(original.layout, variant.layout)
            assertEquals(original.speed, variant.speed)
            assertEquals(original.mapWindow, variant.mapWindow)
            assertEquals(ClusterThemeFamilies.key(original), ClusterThemeFamilies.key(variant))
            assertNotEquals(original.id, variant.id)
        }
        val twins = listOf("midnight-dials", "racing-green").map { pack.getValue(ThemePacks.ID_PREFIX + it) }
        assertEquals(1, twins.map(ClusterThemeFamilies::key).distinct().size)
        assertEquals(listOf(twins), ClusterThemeFamilies.browseByCategory(twins).values.single())
        assertNotEquals(ClusterThemeFamilies.key(builtIn.getValue("grand-tourer")), ClusterThemeFamilies.key(twins.first()))
        val focus = pack.getValue(ThemePacks.ID_PREFIX + "map-focus")
        val panorama = pack.getValue(ThemePacks.ID_PREFIX + "map-panoramic")
        assertNotEquals(ClusterThemeFamilies.key(focus), ClusterThemeFamilies.key(panorama))
    }
}
