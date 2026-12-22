package com.shilapi.xcertplay

internal enum class ClusterDesigner(val displayName: String) {
    PRADA("Prada"), HERMES("Hermès"), LOUIS_VUITTON("Louis Vuitton"), CHANEL("Chanel"),
    BOTTEGA_VENETA("Bottega Veneta"), BURBERRY("Burberry"), CELINE("Celine"), LOEWE("Loewe")
}

internal object ClusterDesignerGallery {
    fun designer(theme: ClusterTheme): ClusterDesigner? =
        theme.designer.takeIf { theme.category == ThemeCategory.LUXURY_INSPIRED }

    fun accessibilityLabel(theme: ClusterTheme): String =
        designer(theme)?.let { "${it.displayName} · ${theme.name}" } ?: theme.name

    fun matches(theme: ClusterTheme, query: String): Boolean =
        theme.name.contains(query, ignoreCase = true) ||
            designer(theme)?.displayName?.contains(query, ignoreCase = true) == true
}
