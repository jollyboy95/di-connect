package com.andrerinas.openheadunit.aap

/** The return-to-Home affordance is navigation, not an overlay visibility condition. */
internal data class ProjectionClimateLayout(
    val showingHome: Boolean,
    val foreground: Boolean,
    val pictureInPicture: Boolean,
) {
    val canShowStrip: Boolean get() = foreground && !showingHome && !pictureInPicture

    /**
     * Null leaves unrelated projections' update shape unchanged. A real zero withdraws
     * space when discovery reserved room or the running session previously used the strip.
     */
    fun contentInset(attachedInset: Int, discoveryInset: Int, previousInset: Int?): Int? = when {
        canShowStrip && attachedInset > 0 -> attachedInset
        discoveryInset > 0 || previousInset != null -> 0
        else -> null
    }
}
