package com.shilapi.xcertplay

import com.shilapi.xcertplay.host.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClusterThemeGalleryArtworkTest {
    @Test fun approvedArtIsScopedToExactThemeAndConnection() {
        assertEquals(R.drawable.gallery_concept_forged_touring,
            ClusterThemeGalleryArtwork.drawableFor("forged-touring", ClusterConnection.ANDROID_AUTO))
        assertEquals(R.drawable.gallery_concept_junction_lens,
            ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.JUNCTION_LENS, ClusterConnection.ANDROID_AUTO))
        assertEquals(R.drawable.gallery_concept_panorama_gt,
            ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.PANORAMA_GT, ClusterConnection.ANDROID_AUTO))
        assertEquals(R.drawable.gallery_concept_rally_works,
            ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.RALLY_WORKS, ClusterConnection.ANDROID_AUTO))
        assertEquals(R.drawable.gallery_concept_opal_tourer,
            ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.OPAL_TOURER, ClusterConnection.ANDROID_AUTO))
        assertEquals(R.drawable.gallery_concept_material_motion,
            ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.MATERIAL_MOTION, ClusterConnection.ANDROID_AUTO))
        assertEquals(R.drawable.gallery_concept_roadbook,
            ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.ROADBOOK, ClusterConnection.ANDROID_AUTO))
        assertEquals(R.drawable.gallery_concept_silverglass,
            ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.SILVERGLASS, ClusterConnection.ANDROID_AUTO))
        assertEquals(R.drawable.gallery_concept_one_drive,
            ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.ONE_DRIVE, ClusterConnection.ANDROID_AUTO))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.ONE_DRIVE, ClusterConnection.CARPLAY))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.SILVERGLASS, ClusterConnection.CARPLAY))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.ROADBOOK, ClusterConnection.CARPLAY))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.MATERIAL_MOTION, ClusterConnection.CARPLAY))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.OPAL_TOURER, ClusterConnection.CARPLAY))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.PANORAMA_GT, ClusterConnection.CARPLAY))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.RALLY_WORKS, ClusterConnection.CARPLAY))
        assertNull(ClusterThemeGalleryArtwork.drawableFor("forged-touring", ClusterConnection.CARPLAY))
        assertNull(ClusterThemeGalleryArtwork.drawableFor("pack-forged-touring", ClusterConnection.ANDROID_AUTO))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.WIDE_STAGE, ClusterConnection.ANDROID_AUTO))
        assertNull(ClusterThemeGalleryArtwork.drawableFor(ClusterThemes.MODERN, ClusterConnection.ANDROID_AUTO))
    }
}
