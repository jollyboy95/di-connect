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
    @Test fun sameGeometryPackPalettesJoinBuiltInFamiliesWithoutLosingTheirIds() {
        val pack = sequenceOf(File("../_integration/themes.json"), File("_integration/themes.json"))
            .first { it.isFile }.readText().let(ThemePacks::parse).associateBy { it.id }
        val builtIn = ClusterThemes.builtIn.associateBy { it.id }
        for ((originalId, rawPackId) in listOf(
            "tower" to "forest", "horizon" to "candy-deck", "vector" to "glacier",
            "grand-tourer" to "midnight-dials", "grand-tourer" to "racing-green",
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
        val focus = pack.getValue(ThemePacks.ID_PREFIX + "map-focus")
        val panorama = pack.getValue(ThemePacks.ID_PREFIX + "map-panoramic")
        assertNotEquals(ClusterThemeFamilies.key(focus), ClusterThemeFamilies.key(panorama))
    }
}
