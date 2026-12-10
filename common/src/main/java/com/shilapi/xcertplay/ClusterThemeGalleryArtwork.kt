package com.shilapi.xcertplay

import androidx.annotation.DrawableRes
import com.shilapi.xcertplay.host.R

/** Approved design art for the gallery only. Never used for the live renderer. */
internal object ClusterThemeGalleryArtwork {
    @DrawableRes
    fun drawableFor(themeId: String, connection: ClusterConnection): Int? {
        if (connection != ClusterConnection.ANDROID_AUTO) return null
        return when (themeId) {
            "forged-touring" -> R.drawable.gallery_concept_forged_touring
            else -> null
        }
    }
}
