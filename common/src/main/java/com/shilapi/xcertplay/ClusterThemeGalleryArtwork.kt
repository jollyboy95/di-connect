package com.shilapi.xcertplay

import androidx.annotation.DrawableRes
import com.shilapi.xcertplay.host.R

/** Approved design art for the gallery only. Never used for the live renderer. */
internal object ClusterThemeGalleryArtwork {
    @DrawableRes
    fun drawableFor(themeId: String, connection: ClusterConnection): Int? {
        if (connection != ClusterConnection.ANDROID_AUTO) return null
        return when (themeId) {
            ClusterThemes.FORGED_TOURING -> R.drawable.gallery_concept_forged_touring
            ClusterThemes.JUNCTION_LENS -> R.drawable.gallery_concept_junction_lens
            ClusterThemes.PANORAMA_GT -> R.drawable.gallery_concept_panorama_gt
            ClusterThemes.PANORAMIC_HORIZON -> R.drawable.gallery_concept_panoramic_horizon
            ClusterThemes.RALLY_WORKS -> R.drawable.gallery_concept_rally_works
            ClusterThemes.OPAL_TOURER -> R.drawable.gallery_concept_opal_tourer
            ClusterThemes.MATERIAL_MOTION -> R.drawable.gallery_concept_material_motion
            ClusterThemes.SILVERGLASS -> R.drawable.gallery_concept_silverglass
            ClusterThemes.NIGHT_SHIFT -> R.drawable.gallery_concept_night_shift
            ClusterThemes.ONE_DRIVE -> R.drawable.gallery_concept_one_drive
            ClusterThemes.BASALT_ATLAS -> R.drawable.gallery_concept_basalt_atlas
            ClusterThemes.HYPER_DRIVE -> R.drawable.gallery_concept_hyper_drive
            ClusterThemes.OBSIDIAN_BLADE -> R.drawable.gallery_concept_obsidian_blade
            ClusterThemes.SPECTRAL_GLASS -> R.drawable.gallery_concept_spectral_glass
            ClusterThemes.TOURING_CHRONO -> R.drawable.gallery_concept_touring_chrono
            ClusterThemes.NOCTURNE_GREEN -> R.drawable.gallery_concept_nocturne_racing_green
            ClusterThemes.NOCTURNE_LAVENDER -> R.drawable.gallery_concept_nocturne_smoked_lavender
            ClusterThemes.ROADBOOK -> R.drawable.gallery_concept_roadbook
            else -> null
        }
    }
}
