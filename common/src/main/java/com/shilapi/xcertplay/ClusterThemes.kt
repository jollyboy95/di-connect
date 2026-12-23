package com.shilapi.xcertplay

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.io.File
import com.andrerinas.openheadunit.DiConnectViews

/** Which projection a cluster theme is drawn for. Each keeps its own choice. */
internal enum class ClusterConnection { ANDROID_AUTO, CARPLAY }

/** The Themes screen groups themes by these; names avoid real brands on purpose. */
internal enum class ThemeCategory { SIGNATURE, CONCEPT, EVERYDAY, TECH, LUXURY, SPORT, NIGHT, PETS, LUXURY_INSPIRED }

/**
 * A cluster theme is data, not code: a panel style, a speed style, a battery-flow style, a palette
 * and a typeface. [ThemedClusterView] draws any combination, so adding a theme is adding a row.
 * Modern (Android Auto) and Glass (CarPlay) are the original renderers and stay as they were.
 */
internal data class ClusterTheme(
    val id: String,
    val name: String,
    val category: ThemeCategory,
    val panel: Panel = Panel.PILL,
    val speed: Speed = Speed.PLAIN,
    val flow: Flow = Flow.BAR,
    val layout: Layout = Layout.CLASSIC,
    val face: Face = Face.SANS,
    val text: Int = Color.WHITE,
    val secondary: Int = Color.argb(170, 235, 240, 248),
    val accent: Int = Color.rgb(90, 170, 255),
    val charge: Int = Color.rgb(70, 225, 150),
    val surface: Int = Color.argb(225, 16, 18, 22),
    val edge: Int = Color.argb(60, 255, 255, 255),
    /** Darkens the whole map underneath, 0-255; used by the night themes. */
    val dim: Int = 0,
    /** Drawn by an original renderer rather than [ThemedClusterView]. */
    val native: ClusterConnection? = null,
    val designer: ClusterDesigner? = null,
) {
    enum class Panel { PILL, GOLD_LINE, CARBON, BRACKET, AURORA, WIDGET, CARD, CAPSULE, DOT_GRID, BONE, LCD, FROST, NONE }
    enum class Speed { PLAIN, DIAL, ITALIC, TAPE, GLOW, HEADED, CONDENSED, DOTS, SEGMENT, DOG_TAG }
    enum class Flow { BAR, HAIRLINE, LED, LADDER, ORB, DOTS, SEGMENT, PAWS }
    /**
     * Classic uses the cluster's usual slots. The others rearrange the whole screen: a twin-dial
     * cluster on the left, one solid sidebar, or a console along the bottom edge. All keep Google's
     * card on Android Auto (the right, 42-74 % down) clear.
     */
    enum class Layout { CLASSIC, MONO_LINE, TWIN_DIALS, SIDEBAR, DECK, RIBBONS, ORBIT, ARCS, PERFORMANCE, SPLIT, CENTRE, HYBRID_SPORT, VAPORWAVE_STEREO, MUSIC_LOUNGE, BAVARIAN, TURBINE_LUXURY, PERFORMANCE_COCKPIT, MUSIC_PANORAMA, DAYLIGHT_FUTURE, SMOKED_GLASS, AURUM_TOUR, WOODLAND_RETREAT, AURORA_OPEN, HORIZON_RIBBON, ORBIT_GLASS, NIGHTFALL_AUDIO,
        AURORA_PLUS, ZEN, SPORT_ARC, HORIZON_BAR, FLOAT_CARDS, INDUSTRIAL, VERTICAL_STACK, SPLIT_BAR, STEALTH,
        ECLIPSE, FLOAT_GLASS, HORIZON_PLUS, PRISM,
        OVAL_FRAME, DUAL_DIAL, WIDE_HORIZON, ELONGATED,
        SIG_AURORA_EVO, SIG_ONYX, SIG_HORIZON, SIG_NEXUS, SIG_LUXE, SIG_TERRAIN, SIG_METRO, SIG_VELOCITY, SIG_SERENITY, SIG_NEBULA, SIG_CLASSIC, SIG_CRYSTAL, MAP_FOCUS, MAP_PANORAMIC, MAP_GLASS, MAP_TRIPLE_DIAL, MAP_COCKPIT, MAP_AURORA,
        SIG_FLOW, SIG_GALAXY, SIG_OPEN_ROAD, SIG_HYPERDRIVE, SIG_PLAY, SIG_ELITE, SIG_VISION, SIG_AERO, SIG_FACET, WIDE_STAGE, SKYLINE, FORGED_TOURING, JUNCTION_LENS, PANORAMA_GT, RALLY_WORKS, OPAL_TOURER, MATERIAL_MOTION, ROADBOOK, NIGHT_SHIFT, SILVERGLASS, ONE_DRIVE, BASALT_ATLAS, HYPER_DRIVE, OBSIDIAN_BLADE, SPECTRAL_GLASS, TOURING_CHRONO, NOCTURNE_GREEN, NOCTURNE_LAVENDER, PANORAMIC_HORIZON, SADDLE_HORIZON, SCARLET_FOIL, CHAMPAGNE_NOIR, PLATINUM_HORIZON, NOIR_HORIZON, JADE_CANOPY, DESIGNER_COLLECTION, OPTICAL_GLASS }
    enum class Face { SANS, SERIF, MONO }

    /**
     * Where the map goes on the cluster, as fractions of the panel width, or null for the whole
     * panel. Android Auto is asked for a map drawn for that window (a change applies at the next
     * connection). CarPlay cannot resize its map yet, so split layouts are Android Auto only.
     */
    val mapWindow: Pair<Float, Float>? get() = when (layout) {
        Layout.SPLIT, Layout.HYBRID_SPORT, Layout.VAPORWAVE_STEREO, Layout.MUSIC_LOUNGE -> SPLIT_MAP
        Layout.CENTRE, Layout.JUNCTION_LENS, Layout.OPAL_TOURER -> CENTRE_MAP
        Layout.MUSIC_PANORAMA -> .62f to 1f
        Layout.WOODLAND_RETREAT -> .54f to 1f
        else -> null
    }

    val projectionWindow: DiConnectViews.MapWindow get() = when (layout) {
        Layout.FORGED_TOURING -> FORGED_WINDOW
        Layout.MATERIAL_MOTION -> MATERIAL_MOTION_WINDOW
        Layout.JUNCTION_LENS -> JUNCTION_WINDOW
        Layout.SILVERGLASS -> SILVERGLASS_WINDOW
        Layout.NIGHT_SHIFT -> NIGHT_SHIFT_WINDOW
        Layout.ONE_DRIVE -> ONE_DRIVE_WINDOW
        Layout.BASALT_ATLAS -> BASALT_ATLAS_WINDOW
        Layout.HYPER_DRIVE -> HYPER_DRIVE_WINDOW
        Layout.OBSIDIAN_BLADE -> OBSIDIAN_BLADE_WINDOW
        Layout.SPECTRAL_GLASS -> SPECTRAL_GLASS_WINDOW
        Layout.TOURING_CHRONO -> TOURING_CHRONO_WINDOW
        Layout.NOCTURNE_GREEN -> NOCTURNE_GREEN_WINDOW
        Layout.NOCTURNE_LAVENDER -> NOCTURNE_LAVENDER_WINDOW
        Layout.OPAL_TOURER -> OPAL_TOURER_WINDOW
        Layout.ROADBOOK -> ROADBOOK_WINDOW
        Layout.SADDLE_HORIZON -> SADDLE_HORIZON_WINDOW
        Layout.SCARLET_FOIL -> SCARLET_FOIL_WINDOW
        Layout.CHAMPAGNE_NOIR -> CHAMPAGNE_NOIR_WINDOW
        Layout.PLATINUM_HORIZON -> if (id == ClusterThemes.PLATINUM_HORIZON) DiConnectViews.MapWindow.FULL else PLATINUM_HORIZON_WINDOW
        // These two artwork layers use the same standard full cluster stream,
        // including its default provider hints. The leather mask is independent.
        Layout.PANORAMIC_HORIZON, Layout.DESIGNER_COLLECTION, Layout.OPTICAL_GLASS -> DiConnectViews.MapWindow.FULL
        Layout.NOIR_HORIZON -> when (id) {
            ClusterThemes.CHROMATIC_NOIR -> DiConnectViews.MapWindow.FULL
            ClusterThemes.NOIR_HORIZON -> DiConnectViews.MapWindow.FULL
            else -> NOIR_HORIZON_WINDOW
        }
        Layout.JADE_CANOPY -> JADE_CANOPY_WINDOW
        Layout.PANORAMA_GT -> PANORAMA_GT_WINDOW
        Layout.RALLY_WORKS -> RALLY_WORKS_WINDOW
        Layout.CENTRE -> DiConnectViews.MapWindow(CENTRE_MAP.first,CENTRE_MAP.second,
            nativePixelViewport = id == "pack-studio-grand-tourer-centre")
        else -> mapWindow?.let { DiConnectViews.MapWindow(it.first, it.second) } ?: DiConnectViews.MapWindow.FULL
    }

    val requiresAttachedMap: Boolean get() = when (layout) {
        Layout.FORGED_TOURING, Layout.JUNCTION_LENS, Layout.PANORAMA_GT, Layout.RALLY_WORKS, Layout.OPAL_TOURER, Layout.MATERIAL_MOTION, Layout.ROADBOOK, Layout.SILVERGLASS, Layout.NIGHT_SHIFT, Layout.ONE_DRIVE, Layout.BASALT_ATLAS, Layout.HYPER_DRIVE, Layout.OBSIDIAN_BLADE, Layout.SPECTRAL_GLASS, Layout.TOURING_CHRONO, Layout.NOCTURNE_GREEN, Layout.NOCTURNE_LAVENDER, Layout.PANORAMIC_HORIZON, Layout.SADDLE_HORIZON,
        Layout.SCARLET_FOIL, Layout.CHAMPAGNE_NOIR, Layout.PLATINUM_HORIZON, Layout.NOIR_HORIZON, Layout.JADE_CANOPY, Layout.DESIGNER_COLLECTION, Layout.OPTICAL_GLASS -> true
        else -> false
    }

    val androidAutoExclusive: Boolean get() = layout == Layout.WIDE_STAGE || layout == Layout.SKYLINE || requiresAttachedMap

    fun availableFor(connection: ClusterConnection) =
        (native == null || native == connection) &&
            (connection == ClusterConnection.ANDROID_AUTO || (mapWindow == null && !androidAutoExclusive))

    companion object {
        /** Split: instruments on the left half, the map on the right half. */
        val SPLIT_MAP = .5f to 1f
        /** Centre stage: dials either side, the map through the middle half, like the car's own cluster. */
        val CENTRE_MAP = .25f to .75f
        val FORGED_WINDOW = DiConnectViews.MapWindow(.181f, .992f, .135f, .847f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 13, top = 7, right = 42, bottom = 16), nativePixelViewport = true)
        val JUNCTION_WINDOW = DiConnectViews.MapWindow(.156f, .816f, .067f, .935f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 13, top = 8, right = 24, bottom = 10))
        val MATERIAL_MOTION_WINDOW = DiConnectViews.MapWindow(.005f, .754f, .035f, .960f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 38, top = 6, right = 24, bottom = 7))
        val SILVERGLASS_WINDOW = DiConnectViews.MapWindow(.337f, .991f, .054f, .954f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 22, top = 36, right = 10, bottom = 14))
        val NIGHT_SHIFT_WINDOW = DiConnectViews.MapWindow(.128f, .801f, .040f, .965f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 13, top = 5, right = 22, bottom = 6))
        val ONE_DRIVE_WINDOW = DiConnectViews.MapWindow(.012f, .540f, .057f, .951f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 13, top = 20, right = 27, bottom = 15))
        val BASALT_ATLAS_WINDOW = DiConnectViews.MapWindow(.165f, .835f, .049f, .953f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 8, top = 7, right = 8, bottom = 8))
        val HYPER_DRIVE_WINDOW = DiConnectViews.MapWindow(.184f, .827f, .073f, .937f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 15, top = 13, right = 12, bottom = 12))
        val OBSIDIAN_BLADE_WINDOW = DiConnectViews.MapWindow(.003f, .805f, .059f, .957f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 9, top = 23, right = 28, bottom = 7))
        val SPECTRAL_GLASS_WINDOW = DiConnectViews.MapWindow(.205f, .810f, .032f, .937f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 23, top = 11, right = 24, bottom = 13), nativePixelViewport = true)
        val TOURING_CHRONO_WINDOW = DiConnectViews.MapWindow(.329f, 1f, .037f, .970f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 13, top = 7, right = 23, bottom = 7), nativePixelViewport = true)
        val NOCTURNE_GREEN_WINDOW = DiConnectViews.MapWindow(.009f, .698f, .073f, .923f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 25, top = 8, right = 29, bottom = 8), nativePixelViewport = true)
        val NOCTURNE_LAVENDER_WINDOW = DiConnectViews.MapWindow(.008f, .721f, .094f, .913f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 34, top = 8, right = 15, bottom = 7))
        val OPAL_TOURER_WINDOW = DiConnectViews.MapWindow(.251f, .818f, .130f, .846f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 16, top = 8, right = 17, bottom = 9))
        val ROADBOOK_WINDOW = DiConnectViews.MapWindow(.005f, .749f, .020f, .950f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 34, top = 28, right = 22, bottom = 16))
        val SCARLET_FOIL_WINDOW = DiConnectViews.MapWindow(.17f,1f,.124f,.901f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left=16,top=23,right=4,bottom=26))
        val CHAMPAGNE_NOIR_WINDOW = DiConnectViews.MapWindow(0f,.849f,0f,1f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left=5,top=28,right=27,bottom=28))
        val SADDLE_HORIZON_WINDOW = DiConnectViews.MapWindow(0f,1f,0f,.729f)
        val PLATINUM_HORIZON_WINDOW = DiConnectViews.MapWindow(0f,PlatinumHorizonLayout.MAP_RIGHT_FRACTION)
        val NOIR_HORIZON_WINDOW = NoirHorizonLayout.map.let {
            DiConnectViews.MapWindow(it.left/PlatinumHorizonLayout.W,it.right/PlatinumHorizonLayout.W,
                it.top/PlatinumHorizonLayout.H,it.bottom/PlatinumHorizonLayout.H)
        }
        // One live picture extends behind the approved glass. The carved opening is
        // decorative alpha, not a crop or a replacement for the provider's credit.
        val JADE_CANOPY_WINDOW = DiConnectViews.MapWindow(132f/960f,758f/960f,48f/360f,330f/360f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left=15,top=20,right=9,bottom=15))
        val PANORAMA_GT_WINDOW = DiConnectViews.MapWindow(.009f, .992f, .102f, .680f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 6, top = 15, right = 15, bottom = 15))
        val RALLY_WORKS_WINDOW = DiConnectViews.MapWindow(.006f, .658f, .167f, .828f,
            safeContent = DiConnectViews.MapWindow.SafeContent(left = 10, top = 11, right = 24, bottom = 13))
    }
}

internal object ClusterThemes {
    const val MODERN = "modern"
    const val GLASS = "glass"
    const val CO_PILOT = "co-pilot"
    const val WIDE_STAGE = "wide-stage"
    const val SKYLINE = "skyline"
    const val FORGED_TOURING = "forged-touring"
    const val JUNCTION_LENS = "junction-lens"
    const val SCARLET_FOIL = "scarlet-foil"
    const val CHAMPAGNE_NOIR = "champagne-noir"
    const val PLATINUM_HORIZON = "platinum-horizon"
    const val NOIR_HORIZON = "noir-horizon"
    const val CHROMATIC_NOIR = "chromatic-noir"
    const val SADDLE_HORIZON = "saddle-horizon"
    const val JADE_CANOPY = "jade-canopy"
    const val BOTTEGA_WOVEN = "bottega-woven-green"
    const val BURBERRY_CHECK = "burberry-panoramic-check"
    const val CELINE_GOLD_EDGE = "celine-gold-edge"
    const val LOEWE_COGNAC = "loewe-puzzle-cognac"
    const val LOEWE_OBSIDIAN = "loewe-puzzle-obsidian"
    const val PANORAMA_GT = "panorama-gt"
    const val LIQUID_CHROMATIC = "liquid-chromatic"
    const val PRISMATIC = "prismatic"
    const val PANORAMIC_HORIZON = "panoramic-horizon"
    const val RALLY_WORKS = "rally-works"
    const val OPAL_TOURER = "opal-tourer"
    const val MATERIAL_MOTION = "material-motion"
    const val SILVERGLASS = "silverglass"
    const val NIGHT_SHIFT = "night-shift"
    const val ONE_DRIVE = "one-drive"
    const val BASALT_ATLAS = "basalt-atlas"
    const val HYPER_DRIVE = "hyper-drive"
    const val OBSIDIAN_BLADE = "obsidian-blade"
    const val SPECTRAL_GLASS = "spectral-glass"
    const val TOURING_CHRONO = "touring-chrono"
    const val NOCTURNE_GREEN = "nocturne-gt-racing-green"
    const val NOCTURNE_LAVENDER = "nocturne-gt-smoked-lavender"
    const val ROADBOOK = "roadbook"

    /** The themes built into the app. */
    val builtIn: List<ClusterTheme> = listOf(
        ClusterTheme(MODERN, "Modern", ThemeCategory.EVERYDAY, native = ClusterConnection.ANDROID_AUTO),
        ClusterTheme(GLASS, "Glass", ThemeCategory.EVERYDAY, native = ClusterConnection.CARPLAY),
        ClusterTheme(FORGED_TOURING, "Forged Touring", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.FORGED_TOURING, text = Color.rgb(247, 248, 238),
            secondary = Color.rgb(186, 200, 202), accent = Color.rgb(162, 238, 121),
            charge = Color.rgb(128, 221, 192), surface = Color.rgb(17, 25, 29)),
        ClusterTheme(JUNCTION_LENS, "Junction Lens", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.JUNCTION_LENS, text = Color.rgb(235, 246, 253),
            secondary = Color.rgb(179, 200, 217), accent = Color.rgb(103, 214, 245),
            surface = Color.rgb(14, 25, 37)),
        ClusterTheme(SCARLET_FOIL, "Scarlet Foil", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.SCARLET_FOIL, designer = ClusterDesigner.PRADA,
            text = Color.rgb(246, 246, 247), accent = Color.rgb(229, 59, 61)),
        ClusterTheme(CHAMPAGNE_NOIR, "Champagne Noir", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.CHAMPAGNE_NOIR, designer = ClusterDesigner.CHANEL,
            text = Color.rgb(246, 244, 240), accent = Color.rgb(211, 177, 126)),
        ClusterTheme(PLATINUM_HORIZON, "Horizon Aluminium", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.PLATINUM_HORIZON, designer = ClusterDesigner.LOUIS_VUITTON,
            text = Color.rgb(240, 237, 231), accent = Color.rgb(164, 191, 215)),
        ClusterTheme(NOIR_HORIZON, "Noir Horizon", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.NOIR_HORIZON, designer = ClusterDesigner.LOUIS_VUITTON,
            text = Color.rgb(240, 237, 231), accent = Color.rgb(133, 160, 177)),
        ClusterTheme(CHROMATIC_NOIR, "Chromatic Noir", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.NOIR_HORIZON, designer = ClusterDesigner.LOUIS_VUITTON,
            text = Color.rgb(240, 237, 231), accent = Color.rgb(147, 160, 196)),
        ClusterTheme(SADDLE_HORIZON, "Saddle Horizon", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.SADDLE_HORIZON, designer = ClusterDesigner.HERMES,
            text = Color.rgb(245, 223, 186), accent = Color.rgb(214, 173, 118)),
        ClusterTheme(BOTTEGA_WOVEN, "Woven Green", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.DESIGNER_COLLECTION, designer = ClusterDesigner.BOTTEGA_VENETA,
            text = Color.rgb(241, 246, 239), accent = Color.rgb(47, 229, 98)),
        ClusterTheme(BURBERRY_CHECK, "Panoramic Check", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.DESIGNER_COLLECTION, designer = ClusterDesigner.BURBERRY,
            text = Color.rgb(48, 32, 22), accent = Color.rgb(208, 160, 107)),
        ClusterTheme(CELINE_GOLD_EDGE, "Gold Edge", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.DESIGNER_COLLECTION, designer = ClusterDesigner.CELINE,
            text = Color.rgb(245, 230, 199), accent = Color.rgb(206, 169, 111)),
        ClusterTheme(LOEWE_COGNAC, "Puzzle Cognac", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.DESIGNER_COLLECTION, designer = ClusterDesigner.LOEWE,
            text = Color.rgb(247, 223, 186), accent = Color.rgb(222, 173, 110)),
        ClusterTheme(LOEWE_OBSIDIAN, "Puzzle Obsidian", ThemeCategory.LUXURY_INSPIRED,
            layout = ClusterTheme.Layout.DESIGNER_COLLECTION, designer = ClusterDesigner.LOEWE,
            text = Color.rgb(246, 229, 202), accent = Color.rgb(210, 177, 131)),
        ClusterTheme(JADE_CANOPY, "Jade Canopy", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.JADE_CANOPY, text = Color.rgb(247,251,251),
            secondary = Color.rgb(171,194,196), accent = Color.rgb(158,225,211)),
        ClusterTheme(PANORAMA_GT, "Panorama GT", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.PANORAMA_GT, text = Color.rgb(255, 245, 224),
            secondary = Color.rgb(197, 188, 173), accent = Color.rgb(228, 192, 139)),
        ClusterTheme(PANORAMIC_HORIZON, "Panoramic Horizon", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.PANORAMIC_HORIZON, text = Color.rgb(243, 248, 252),
            secondary = Color.rgb(197, 212, 223), accent = Color.rgb(135, 216, 239)),
        ClusterTheme(RALLY_WORKS, "Rally Works", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.RALLY_WORKS, text = Color.rgb(250, 239, 217),
            secondary = Color.rgb(198, 190, 174), accent = Color.rgb(234, 164, 72)),
        ClusterTheme(OPAL_TOURER, "Opal Tourer", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.OPAL_TOURER, face = ClusterTheme.Face.SERIF,
            text = Color.rgb(252,242,222), secondary = Color.rgb(215,199,176),
            accent = Color.rgb(236,203,149), charge = Color.rgb(149,225,165)),
        ClusterTheme(MATERIAL_MOTION, "Material Motion", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.MATERIAL_MOTION, text = Color.rgb(235,246,240),
            secondary = Color.rgb(180,205,191), accent = Color.rgb(135,212,167),
            surface = Color.rgb(16,32,27)),
        ClusterTheme(SILVERGLASS, "Silverglass", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.SILVERGLASS, text = Color.rgb(236, 245, 255),
            secondary = Color.rgb(184, 210, 237), accent = Color.rgb(112, 202, 250),
            surface = Color.rgb(12, 25, 44)),
        ClusterTheme(NIGHT_SHIFT, "Night Shift", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.NIGHT_SHIFT, text = Color.rgb(245, 249, 253),
            secondary = Color.rgb(214, 225, 236), surface = Color.rgb(8, 12, 16)),
        ClusterTheme(ONE_DRIVE, "One Drive", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.ONE_DRIVE, text = Color.rgb(249, 244, 255),
            secondary = Color.rgb(207, 192, 233), accent = Color.rgb(180, 145, 254),
            surface = Color.rgb(24, 19, 48)),
        ClusterTheme(BASALT_ATLAS, "Basalt Atlas", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.BASALT_ATLAS, text = Color.rgb(243, 246, 240),
            secondary = Color.rgb(213, 225, 209), accent = Color.rgb(185, 227, 170),
            surface = Color.rgb(17, 28, 25)),
        ClusterTheme(HYPER_DRIVE, "Hyper Drive", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.HYPER_DRIVE, text = Color.rgb(237, 250, 248),
            secondary = Color.rgb(194, 218, 213), accent = Color.rgb(127, 237, 216),
            surface = Color.rgb(3, 20, 27)),
        ClusterTheme(OBSIDIAN_BLADE, "Obsidian Blade", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.OBSIDIAN_BLADE, text = Color.rgb(247,245,242),
            secondary = Color.rgb(226,223,219), accent = Color.rgb(245,220,174),
            surface = Color.rgb(15,14,19)),
        ClusterTheme(SPECTRAL_GLASS, "Spectral Glass", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.SPECTRAL_GLASS, text = Color.rgb(248, 246, 255),
            secondary = Color.rgb(206, 203, 225), accent = Color.rgb(210, 157, 255),
            surface = Color.rgb(9, 10, 25)),
        ClusterTheme(TOURING_CHRONO, "Touring Chrono", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.TOURING_CHRONO, text = Color.rgb(245,242,237),
            secondary = Color.rgb(219,215,208), accent = Color.rgb(250,188,95),
            surface = Color.rgb(13,15,19)),
        ClusterTheme(NOCTURNE_GREEN, "Nocturne GT · Racing Green", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.NOCTURNE_GREEN, text = Color.rgb(243,249,243),
            secondary = Color.rgb(221,234,224), accent = Color.rgb(166,230,188),
            surface = Color.rgb(13,26,22)),
        ClusterTheme(NOCTURNE_LAVENDER, "Nocturne GT · Smoked Lavender", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.NOCTURNE_LAVENDER, text = Color.rgb(247,242,253),
            secondary = Color.rgb(221,212,234), accent = Color.rgb(221,189,248),
            surface = Color.rgb(22,19,36)),
        ClusterTheme(ROADBOOK, "Roadbook", ThemeCategory.CONCEPT,
            layout = ClusterTheme.Layout.ROADBOOK, text = Color.rgb(252, 245, 231),
            secondary = Color.rgb(205, 193, 174), accent = Color.rgb(231, 198, 151),
            surface = Color.rgb(23, 22, 20)),
        ClusterTheme("mono-line", "Mono Line", ThemeCategory.EVERYDAY, panel = ClusterTheme.Panel.NONE,
            layout = ClusterTheme.Layout.MONO_LINE, accent = Color.rgb(127, 224, 255)),
        ClusterTheme(LIQUID_CHROMATIC, "Liquid Chromatic", ThemeCategory.TECH,
            layout = ClusterTheme.Layout.OPTICAL_GLASS, text = Color.WHITE, accent = Color.rgb(98, 248, 234)),
        ClusterTheme(PRISMATIC, "Prismatic", ThemeCategory.TECH,
            layout = ClusterTheme.Layout.OPTICAL_GLASS, text = Color.WHITE, accent = Color.rgb(202, 176, 255)),
        ClusterTheme("widget", "Widget Glass", ThemeCategory.TECH, panel = ClusterTheme.Panel.WIDGET,
            speed = ClusterTheme.Speed.HEADED, accent = Color.rgb(10, 132, 255), charge = Color.rgb(48, 209, 88),
            surface = Color.argb(178, 30, 30, 34), secondary = Color.argb(160, 235, 235, 245)),
        ClusterTheme("soft-card", "Soft Card", ThemeCategory.TECH, panel = ClusterTheme.Panel.CARD,
            speed = ClusterTheme.Speed.HEADED, accent = Color.rgb(62, 145, 255), charge = Color.rgb(61, 220, 151),
            surface = Color.argb(236, 28, 29, 33), secondary = Color.rgb(154, 160, 170)),
        ClusterTheme("ember", "Ember", ThemeCategory.TECH, panel = ClusterTheme.Panel.CAPSULE,
            speed = ClusterTheme.Speed.CONDENSED, accent = Color.rgb(255, 106, 0), charge = Color.rgb(52, 199, 89),
            surface = Color.argb(220, 0, 0, 0)),
        ClusterTheme("dot-matrix", "Dot Matrix", ThemeCategory.TECH, panel = ClusterTheme.Panel.DOT_GRID,
            speed = ClusterTheme.Speed.DOTS, flow = ClusterTheme.Flow.DOTS, face = ClusterTheme.Face.MONO,
            accent = Color.WHITE, charge = Color.rgb(255, 42, 42), surface = Color.argb(225, 0, 0, 0)),
        ClusterTheme("retro-lcd", "Retro LCD", ThemeCategory.TECH, panel = ClusterTheme.Panel.LCD,
            speed = ClusterTheme.Speed.SEGMENT, flow = ClusterTheme.Flow.SEGMENT, face = ClusterTheme.Face.MONO,
            text = Color.rgb(24, 34, 22), secondary = Color.argb(190, 24, 34, 22), accent = Color.rgb(24, 34, 22),
            charge = Color.rgb(24, 34, 22), surface = Color.argb(242, 156, 176, 132), edge = Color.rgb(92, 108, 78)),
        ClusterTheme("vapour", "Vapour", ThemeCategory.TECH, panel = ClusterTheme.Panel.PILL,
            speed = ClusterTheme.Speed.SEGMENT, flow = ClusterTheme.Flow.SEGMENT, face = ClusterTheme.Face.MONO,
            text = Color.rgb(96, 255, 224), secondary = Color.argb(170, 96, 255, 224), accent = Color.rgb(96, 255, 224),
            charge = Color.rgb(96, 255, 224), surface = Color.argb(238, 4, 12, 12), edge = Color.argb(90, 96, 255, 224)),
        ClusterTheme("tower", "Tower", ThemeCategory.TECH, layout = ClusterTheme.Layout.SIDEBAR,
            accent = Color.rgb(0, 200, 255), charge = Color.rgb(80, 230, 140), surface = Color.argb(244, 18, 21, 28),
            edge = Color.argb(40, 255, 255, 255)),
        ClusterTheme("horizon", "Horizon", ThemeCategory.EVERYDAY, layout = ClusterTheme.Layout.DECK,
            accent = Color.rgb(64, 156, 255), charge = Color.rgb(70, 225, 150), surface = Color.argb(238, 10, 14, 24)),
        ClusterTheme("coastline", "Coastline", ThemeCategory.EVERYDAY, layout = ClusterTheme.Layout.DECK,
            text = Color.rgb(232, 252, 248), secondary = Color.argb(180, 190, 235, 228), accent = Color.rgb(0, 214, 190),
            charge = Color.rgb(255, 196, 90), surface = Color.argb(238, 4, 32, 38)),
        ClusterTheme("eucalypt-tour", "Eucalypt Tour", ThemeCategory.EVERYDAY, layout = ClusterTheme.Layout.DECK,
            text = Color.rgb(242, 249, 244), secondary = Color.rgb(176, 208, 192), accent = Color.rgb(115, 216, 171),
            charge = Color.rgb(166, 221, 239), surface = Color.argb(244, 10, 31, 25), edge = Color.argb(105, 115, 216, 171)),
        ClusterTheme("vector", "Vector", ThemeCategory.TECH, panel = ClusterTheme.Panel.FROST, layout = ClusterTheme.Layout.ARCS,
            accent = Color.rgb(70, 160, 255), charge = Color.rgb(60, 230, 170), surface = Color.argb(170, 10, 16, 30)),
        ClusterTheme("solar", "Solar", ThemeCategory.TECH, panel = ClusterTheme.Panel.FROST, layout = ClusterTheme.Layout.ARCS,
            text = Color.rgb(255, 244, 228), accent = Color.rgb(255, 170, 40), charge = Color.rgb(90, 200, 255),
            surface = Color.argb(170, 24, 14, 6)),
        ClusterTheme("orbit", "Orbit", ThemeCategory.LUXURY, panel = ClusterTheme.Panel.FROST, layout = ClusterTheme.Layout.ORBIT,
            face = ClusterTheme.Face.SERIF, text = Color.rgb(246, 244, 240), accent = Color.rgb(255, 190, 120),
            charge = Color.rgb(120, 220, 255), surface = Color.argb(150, 12, 16, 24)),
        ClusterTheme("split-test", "Split (test)", ThemeCategory.EVERYDAY, panel = ClusterTheme.Panel.FROST,
            layout = ClusterTheme.Layout.SPLIT, accent = Color.rgb(64, 156, 255), charge = Color.rgb(70, 225, 150),
            surface = Color.argb(250, 12, 16, 26), edge = Color.argb(60, 255, 255, 255)),
        ClusterTheme("centre-stage", "Centre Stage", ThemeCategory.EVERYDAY, panel = ClusterTheme.Panel.FROST,
            layout = ClusterTheme.Layout.CENTRE, accent = Color.rgb(80, 220, 255), charge = Color.rgb(255, 210, 60),
            surface = Color.rgb(8, 10, 16), edge = Color.argb(120, 255, 255, 255)),
        ClusterTheme("chronograph", "Chronograph", ThemeCategory.LUXURY, panel = ClusterTheme.Panel.GOLD_LINE,
            speed = ClusterTheme.Speed.DIAL, flow = ClusterTheme.Flow.HAIRLINE, face = ClusterTheme.Face.SERIF,
            text = Color.rgb(244, 236, 220), secondary = Color.argb(205, 217, 184, 120), accent = Color.rgb(217, 184, 120),
            charge = Color.rgb(150, 220, 190), surface = Color.argb(210, 9, 10, 13), edge = Color.argb(140, 217, 184, 120)),
        ClusterTheme("grand-tourer", "Grand Tourer", ThemeCategory.LUXURY, panel = ClusterTheme.Panel.GOLD_LINE,
            layout = ClusterTheme.Layout.TWIN_DIALS, face = ClusterTheme.Face.SERIF, text = Color.rgb(246, 238, 218),
            secondary = Color.argb(200, 214, 176, 112), accent = Color.rgb(214, 176, 112), charge = Color.rgb(150, 210, 185),
            surface = Color.argb(242, 16, 13, 10), edge = Color.argb(170, 214, 176, 112)),
        ClusterTheme("rally", "Rally", ThemeCategory.SPORT, panel = ClusterTheme.Panel.CARBON,
            speed = ClusterTheme.Speed.ITALIC, flow = ClusterTheme.Flow.LED, accent = Color.rgb(255, 45, 60),
            charge = Color.rgb(58, 168, 255), surface = Color.argb(232, 21, 22, 26)),
        ClusterTheme("twin-turbo", "Twin Turbo", ThemeCategory.SPORT, panel = ClusterTheme.Panel.CARBON,
            layout = ClusterTheme.Layout.TWIN_DIALS, accent = Color.rgb(255, 40, 40), charge = Color.rgb(60, 170, 255),
            surface = Color.argb(240, 16, 16, 19), edge = Color.argb(110, 255, 255, 255)),
        ClusterTheme("midnight-sapphire", "Midnight Sapphire", ThemeCategory.SPORT, panel = ClusterTheme.Panel.FROST,
            layout = ClusterTheme.Layout.TWIN_DIALS, text = Color.rgb(240, 248, 255), secondary = Color.rgb(168, 194, 231),
            accent = Color.rgb(119, 177, 255), charge = Color.rgb(103, 229, 214), surface = Color.argb(246, 9, 21, 43),
            edge = Color.argb(155, 119, 177, 255)),
        ClusterTheme("ribbon", "Ribbon", ThemeCategory.SPORT, panel = ClusterTheme.Panel.FROST, layout = ClusterTheme.Layout.RIBBONS,
            accent = Color.rgb(255, 184, 64), charge = Color.rgb(64, 170, 255), surface = Color.argb(170, 10, 16, 30)),
        ClusterTheme("redline", "Redline", ThemeCategory.SPORT, panel = ClusterTheme.Panel.FROST, layout = ClusterTheme.Layout.PERFORMANCE,
            accent = Color.rgb(255, 60, 40), charge = Color.rgb(60, 170, 255), surface = Color.argb(200, 12, 12, 14)),
        ClusterTheme("circuit", "Circuit", ThemeCategory.SPORT, panel = ClusterTheme.Panel.CARBON, layout = ClusterTheme.Layout.PERFORMANCE,
            accent = Color.rgb(255, 214, 0), charge = Color.rgb(0, 200, 255), surface = Color.argb(232, 18, 18, 20)),
        ClusterTheme("aviator", "Aviator", ThemeCategory.SPORT, panel = ClusterTheme.Panel.BRACKET,
            speed = ClusterTheme.Speed.TAPE, flow = ClusterTheme.Flow.LADDER, face = ClusterTheme.Face.MONO,
            text = Color.rgb(125, 255, 176), secondary = Color.argb(190, 125, 255, 176), accent = Color.rgb(125, 255, 176),
            charge = Color.rgb(125, 255, 176), surface = Color.argb(158, 2, 14, 8), edge = Color.rgb(125, 255, 176)),
        ClusterTheme("aurora", "Aurora", ThemeCategory.NIGHT, panel = ClusterTheme.Panel.AURORA, layout = ClusterTheme.Layout.AURORA_OPEN,
            speed = ClusterTheme.Speed.GLOW, flow = ClusterTheme.Flow.ORB, text = Color.rgb(238, 243, 255),
            accent = Color.rgb(255, 95, 200), charge = Color.rgb(62, 242, 200), surface = Color.argb(189, 8, 12, 34)),
        ClusterTheme("night-ops", "Night Ops", ThemeCategory.NIGHT, panel = ClusterTheme.Panel.NONE,
            speed = ClusterTheme.Speed.PLAIN, flow = ClusterTheme.Flow.HAIRLINE, text = Color.rgb(255, 59, 48),
            secondary = Color.argb(150, 255, 59, 48), accent = Color.rgb(255, 59, 48), charge = Color.rgb(255, 150, 140),
            dim = 158),
        ClusterTheme("neon-ribbon", "Neon Ribbon", ThemeCategory.NIGHT, panel = ClusterTheme.Panel.FROST, layout = ClusterTheme.Layout.RIBBONS,
            accent = Color.rgb(255, 70, 200), charge = Color.rgb(60, 240, 255), surface = Color.argb(170, 14, 8, 30)),
        ClusterTheme("halo", "Halo", ThemeCategory.NIGHT, panel = ClusterTheme.Panel.FROST, layout = ClusterTheme.Layout.ORBIT,
            accent = Color.rgb(170, 140, 255), charge = Color.rgb(110, 240, 210), surface = Color.argb(160, 10, 10, 22)),
        ClusterTheme("command", "Command", ThemeCategory.NIGHT, layout = ClusterTheme.Layout.SIDEBAR,
            text = Color.rgb(255, 176, 64), secondary = Color.argb(170, 255, 176, 64), accent = Color.rgb(255, 176, 64),
            charge = Color.rgb(120, 200, 255), surface = Color.argb(248, 6, 6, 8), edge = Color.argb(60, 255, 176, 64), dim = 110),
        ClusterTheme("co-pilot-stage", "Co-Pilot Stage", ThemeCategory.PETS, panel = ClusterTheme.Panel.FROST,
            layout = ClusterTheme.Layout.CENTRE, speed = ClusterTheme.Speed.DOG_TAG, text = Color.rgb(255, 246, 232),
            secondary = Color.rgb(233, 203, 160), accent = Color.rgb(255, 150, 60), charge = Color.rgb(120, 210, 255),
            surface = Color.rgb(14, 12, 12), edge = Color.rgb(233, 203, 160)),
        ClusterTheme(CO_PILOT, "Co-Pilot", ThemeCategory.PETS, panel = ClusterTheme.Panel.BONE,
            speed = ClusterTheme.Speed.DOG_TAG, flow = ClusterTheme.Flow.PAWS, text = Color.rgb(255, 246, 232),
            secondary = Color.rgb(233, 203, 160), accent = Color.rgb(164, 109, 255), charge = Color.rgb(245, 143, 176),
            surface = Color.rgb(28, 25, 24), edge = Color.rgb(233, 203, 160)),
    )

    /** Built-in themes followed by any downloaded or imported ones ([ThemePacks]). */
    val all: List<ClusterTheme> get() = builtIn + ThemePacks.cached()

    fun byId(id: String?): ClusterTheme? = all.firstOrNull { it.id == id }

    fun defaultFor(connection: ClusterConnection): ClusterTheme =
        byId(if (connection == ClusterConnection.ANDROID_AUTO) MODERN else GLASS)!!

    fun availableFor(connection: ClusterConnection) = all.filter { it.availableFor(connection) }
}

/** Saved choices: one theme per connection, or one for both, plus the Co-Pilot photo. */
internal object ClusterThemeStore {
    private const val PREFS = "xcertplay_airplay"
    private const val KEY_ANDROID_AUTO = "cluster_theme_android_auto"
    private const val KEY_CARPLAY = "cluster_theme_carplay"
    private const val KEY_SAME = "cluster_theme_same_for_both"
    private const val KEY_HUD = "cluster_theme_hud_follows"
    // Preserve the previous shared choice on the HUD, where it was already visible.
    private const val KEY_HUD_TEXT_COLOR = "cluster_projected_text_color"
    private const val KEY_CLUSTER_TEXT_COLOR = "cluster_display_text_color"

    private fun textColorKey(hud: Boolean) = if (hud) KEY_HUD_TEXT_COLOR else KEY_CLUSTER_TEXT_COLOR

    fun textColor(context: Context, hud: Boolean): Int? = prefs(context).let {
        val key = textColorKey(hud)
        if (it.contains(key)) it.getInt(key, -1) else null
    }

    fun saveTextColor(context: Context, hud: Boolean, color: Int?) {
        val edit = prefs(context).edit()
        val key = textColorKey(hud)
        if (color == null) edit.remove(key) else edit.putInt(key, color or 0xFF000000.toInt())
        edit.apply()
    }

    // Keep dark choices readable on the cluster without changing other paint colors.
    fun projectedTextColor(context: Context, original: Int): Int =
        textColor(context, hud = false) ?: original

    fun textOutline(context: Context, hud: Boolean): Int = prefs(context).getInt(textColorKey(hud) + "_outline", 1).coerceIn(0, 3)
    fun textGradient(context: Context, hud: Boolean): Boolean = prefs(context).getBoolean(textColorKey(hud) + "_gradient", false)
    fun saveTextFinish(context: Context, hud: Boolean, outline: Int, gradient: Boolean) {
        prefs(context).edit().putInt(textColorKey(hud) + "_outline", outline.coerceIn(0, 3))
            .putBoolean(textColorKey(hud) + "_gradient", gradient).apply()
    }

    private const val KEY_PACKS = "cluster_theme_packs_changed"
    private const val KEY_DIRECTIONS = "cluster_theme_directions_card"
    private const val KEY_CARD_PREFIX = "cluster_theme_guidance_card_"
    private const val CARD_STEP_PERCENT = 2
    private const val CARD_LIMIT_PERCENT = 20
    private const val CO_PILOT_FILE = "co_pilot_photo.png"
    private const val CO_PILOT_SIZE = 384

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    // Gallery-only preference: pin the exact variant, without touching either active theme.
    private const val KEY_FAVOURITES = "cluster_theme_favourites"

    private fun replacement(id: String?): String? = when (id) {
        ClusterThemes.WIDE_STAGE, ClusterThemes.SKYLINE -> ClusterThemes.FORGED_TOURING
        else -> id
    }

    private fun storedFavourites(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_FAVOURITES, emptySet()).orEmpty().toSet()

    fun favourites(context: Context): Set<String> =
        storedFavourites(context).mapNotNull(::replacement).toSet()

    fun setFavourites(context: Context, pins: Map<String, Boolean>) {
        val stored = storedFavourites(context)
        val updated = stored.mapNotNull(::replacement).toMutableSet()
        pins.forEach { (id, pinned) ->
            val canonical = replacement(id) ?: return@forEach
            if (pinned) updated.add(canonical) else updated.remove(canonical)
        }
        if (updated != stored) prefs(context).edit().putStringSet(KEY_FAVOURITES, updated).apply()
    }

    private fun key(connection: ClusterConnection) =
        if (connection == ClusterConnection.ANDROID_AUTO) KEY_ANDROID_AUTO else KEY_CARPLAY

    /** With one theme for both, Modern and Glass still mean each connection's original look. */
    fun selected(context: Context, connection: ClusterConnection): ClusterTheme {
        ThemePacks.themes(context)
        val prefs = prefs(context)
        val androidAuto = ClusterThemes.byId(replacement(prefs.getString(KEY_ANDROID_AUTO, null)))
        val linked = prefs.getBoolean(KEY_SAME, false)
        val theme = if (connection == ClusterConnection.ANDROID_AUTO || (linked && androidAuto?.androidAutoExclusive != true))
            androidAuto else ClusterThemes.byId(prefs.getString(KEY_CARPLAY, null))
        if (theme == null) return ClusterThemes.defaultFor(connection)
        return if (theme.availableFor(connection)) theme else ClusterThemes.defaultFor(connection)
    }

    fun select(context: Context, connection: ClusterConnection, id: String) {
        val prefs = prefs(context)
        val edit = prefs.edit()
        val resolved = replacement(id) ?: id
        val exclusive = ClusterThemes.byId(resolved)?.androidAutoExclusive == true
        if (exclusive && connection != ClusterConnection.ANDROID_AUTO) return
        // An Android Auto-only design must not overwrite a working linked CarPlay choice.
        val retainAndroidAuto = connection == ClusterConnection.CARPLAY &&
            ClusterThemes.byId(replacement(prefs.getString(KEY_ANDROID_AUTO, null)))?.androidAutoExclusive == true
        if (sameForBoth(context) && !exclusive && !retainAndroidAuto)
            edit.putString(KEY_ANDROID_AUTO, resolved).putString(KEY_CARPLAY, resolved)
        else edit.putString(key(connection), resolved)
        edit.apply()
    }

    fun sameForBoth(context: Context) = prefs(context).getBoolean(KEY_SAME, false)

    fun setSameForBoth(context: Context, same: Boolean) {
        val prefs = prefs(context)
        val edit = prefs.edit().putBoolean(KEY_SAME, same)
        val androidAuto = replacement(prefs.getString(KEY_ANDROID_AUTO, ClusterThemes.MODERN))
        if (same && ClusterThemes.byId(androidAuto)?.androidAutoExclusive != true) edit.putString(KEY_CARPLAY, androidAuto)
        edit.apply()
    }

    /**
     * Di-Connect's own directions card on Android Auto (a test): Google's arrow when the phone sends
     * it, distance and road, drawn in the theme's style. Google's own card is still drawn in the map.
     */
    fun directionsCard(context: Context) = prefs(context).getBoolean(KEY_DIRECTIONS, false)

    fun setDirectionsCard(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_DIRECTIONS, on).apply()
    }

    /**
     * Where this theme's turn card sits, as a percentage offset from the layout's own position.
     * The music card, speed and footer keep their places, so the guidance can be moved clear of
     * an instrument without reworking the whole layout. Stored per theme, so a change made for
     * Aurora never moves another theme's card.
     */
    fun guidanceOffset(context: Context, themeId: String): Pair<Int, Int> {
        val prefs = prefs(context)
        return prefs.getInt("$KEY_CARD_PREFIX${themeId}_x", 0) to
            prefs.getInt("$KEY_CARD_PREFIX${themeId}_y", 0)
    }

    /** Computes the same clamped nudge without writing a live preference. */
    fun nudgeGuidanceOffset(offset: Pair<Int, Int>, dx: Int, dy: Int): Pair<Int, Int> =
        (offset.first + dx * CARD_STEP_PERCENT).coerceIn(-CARD_LIMIT_PERCENT, CARD_LIMIT_PERCENT) to
            (offset.second + dy * CARD_STEP_PERCENT).coerceIn(-CARD_LIMIT_PERCENT, CARD_LIMIT_PERCENT)

    fun saveGuidanceOffset(context: Context, themeId: String, offset: Pair<Int, Int>) {
        if (offset == (0 to 0)) {
            resetGuidanceCard(context, themeId)
        } else {
            prefs(context).edit()
                .putInt("$KEY_CARD_PREFIX${themeId}_x", offset.first.coerceIn(-CARD_LIMIT_PERCENT, CARD_LIMIT_PERCENT))
                .putInt("$KEY_CARD_PREFIX${themeId}_y", offset.second.coerceIn(-CARD_LIMIT_PERCENT, CARD_LIMIT_PERCENT))
                .apply()
        }
    }

    /** Nudges the turn card one step and returns the clamped offset. */
    fun moveGuidanceCard(context: Context, themeId: String, dx: Int, dy: Int): Pair<Int, Int> =
        nudgeGuidanceOffset(guidanceOffset(context, themeId), dx, dy).also {
            saveGuidanceOffset(context, themeId, it)
        }

    fun resetGuidanceCard(context: Context, themeId: String) {
        prefs(context).edit()
            .remove("$KEY_CARD_PREFIX${themeId}_x")
            .remove("$KEY_CARD_PREFIX${themeId}_y")
            .apply()
    }

    /** Wakes every open cluster and gallery after themes were downloaded or imported. */
    fun packsChanged(context: Context) {
        prefs(context).edit().putLong(KEY_PACKS, System.currentTimeMillis()).apply()
    }

    /** The windscreen HUD takes the theme's colour and digits unless the driver turns it off. */
    fun hudFollowsTheme(context: Context) = prefs(context).getBoolean(KEY_HUD, true)

    fun setHudFollowsTheme(context: Context, follows: Boolean) {
        prefs(context).edit().putBoolean(KEY_HUD, follows).apply()
    }

    /** Calls [changed] on the main thread whenever a theme choice changes; returns the unsubscribe. */
    fun observe(context: Context, changed: () -> Unit): () -> Unit {
        val prefs = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_ANDROID_AUTO || key == KEY_CARPLAY || key == KEY_SAME || key == KEY_HUD ||
                key?.startsWith(KEY_HUD_TEXT_COLOR) == true || key?.startsWith(KEY_CLUSTER_TEXT_COLOR) == true || key == KEY_PACKS || key == KEY_DIRECTIONS || key == CO_PILOT_FILE ||
                key?.startsWith(KEY_CARD_PREFIX) == true) changed()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    @Volatile private var coPilotCache: Pair<Long, Bitmap>? = null

    fun coPilot(context: Context): Bitmap? {
        val file = File(context.applicationContext.filesDir, CO_PILOT_FILE)
        if (!file.isFile) return null
        coPilotCache?.takeIf { it.first == file.lastModified() && !it.second.isRecycled }?.let { return it.second }
        return runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull()?.also {
            coPilotCache = file.lastModified() to it
        }
    }

    /** Copies the chosen picture as a small square, so a large photo never reaches the cluster. */
    fun saveCoPilot(context: Context, uri: Uri): Boolean = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        val options = BitmapFactory.Options().apply { inSampleSize = 1 }
        while (minOf(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= CO_PILOT_SIZE) options.inSampleSize *= 2
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return false
        val side = minOf(decoded.width, decoded.height)
        val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(square, CO_PILOT_SIZE, CO_PILOT_SIZE, true)
        File(context.applicationContext.filesDir, CO_PILOT_FILE).outputStream().use {
            scaled.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        coPilotCache = null
        // A preference write wakes every open cluster so the new photo shows at once.
        prefs(context).edit().putLong(CO_PILOT_FILE, System.currentTimeMillis()).apply()
        true
    }.getOrDefault(false)
}

/**
 * Themes that look alike share one gallery tile, with a numbered dot for each look, so the
 * gallery offers distinct designs rather than near-copies. Every theme stays selectable and a
 * saved choice is unchanged. A theme not listed groups with others of the same design only.
 */
internal object ClusterThemeFamilies {
    private val families = mapOf(
        "nocturne-gt" to listOf(ClusterThemes.NOCTURNE_GREEN, ClusterThemes.NOCTURNE_LAVENDER),
        "orbit" to listOf("orbit", "halo", "sunset-orbit"),
        "ribbon" to listOf("ribbon", "neon-ribbon", "silver-ribbon", "studio-vaporwave"),
        "deck" to listOf("horizon", "coastline", "eucalypt-tour", "candy-deck", "studio-pop-play"),
        "sidebar" to listOf("tower", "command", "forest", "studio-album-studio"),
        "twin" to listOf("twin-turbo", "grand-tourer", "midnight-sapphire", "midnight-dials", "racing-green"),
        "gauge" to listOf("redline", "circuit", "lava"),
        "lcd" to listOf("retro-lcd", "vapour", "amber-lcd", "studio-retro-lcd"),
        "arcs" to listOf("vector", "solar", "glacier", "studio-orbital"),
        "card" to listOf("soft-card", "widget", "studio-porcelain"),
        "pup" to listOf("co-pilot", "bubblegum-pup"),
        "ring" to listOf("concept-aurora-plus", "concept-vertical", "concept-eclipse"),
        "square" to listOf("concept-zen", "concept-float"),
        "base" to listOf("concept-horizon", "concept-stealth", "concept-split"),
        "sig-aurora" to listOf("sig-aurora-evo", "map-aurora-evolution"),
        "map" to listOf("map-focus", "map-panoramic", "sig-metro"),
        "facet" to listOf("sig-crystal", "sig-facet"),
        "scenic" to listOf("sig-horizon-dusk", "sig-flow", "sig-vision", "sig-open-road", "sig-serenity"),
        "lines" to listOf("sig-nexus", "sig-aero"),
        "halo-sig" to listOf("sig-onyx", "sig-luxe", "sig-nebula")
    )
    private val byId: Map<String, String> = families.flatMap { (family, ids) -> ids.map { it to family } }.toMap()

    // Downloaded variants are stored with a pack- prefix. Only join the known
    // same-geometry pack members here; other similar map designs stay separate.
    private val packPaletteVariants = setOf(
        "forest", "candy-deck", "glacier", "midnight-dials", "racing-green", "lava", "sunset-orbit"
    )

    /** Neon Ribbon is a Night entry, not a Sport swatch. Other established families stay intact. */
    fun browseByCategory(themes: List<ClusterTheme>): Map<ThemeCategory, List<List<ClusterTheme>>> =
        themes.groupBy { if (it.id == "neon-ribbon") listOf(key(it), it.category) else key(it) }
            .values.groupBy { it.first().category }

    fun key(theme: ClusterTheme): Any {
        if (theme.layout == ClusterTheme.Layout.OPTICAL_GLASS) return theme.id
        ClusterDesignerGallery.designer(theme)?.let { return it }
        val rawPackId = theme.id.takeIf { it.startsWith(ThemePacks.ID_PREFIX) }
            ?.removePrefix(ThemePacks.ID_PREFIX)
            ?.takeIf { it in packPaletteVariants }
        return byId[theme.id] ?: rawPackId?.let { byId[it] } ?: listOf(theme.layout, theme.speed, theme.mapWindow, theme.native)
    }
}
