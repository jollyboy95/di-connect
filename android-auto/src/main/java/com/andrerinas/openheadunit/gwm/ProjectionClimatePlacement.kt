package com.andrerinas.openheadunit.gwm

/**
 * Source-only review model. No activity, car service, transport, or command access.
 * The ability to go back to Home is independent of whether Home is covering projection.
 */
internal object ProjectionClimatePlacement {
    enum class Surface { HOME, FULL_PROJECTION, PICTURE_IN_PICTURE }
    enum class Entry { CONNECTION_SCREEN, HOME }
    enum class Display { HIDDEN, READOUTS, CONTROLS }

    data class Plan(val display: Display, val requestedBottomInset: Int, val showBackToHome: Boolean)

    fun evaluate(
        surface: Surface,
        entry: Entry,
        foreground: Boolean,
        enabled: Boolean,
        readoutsAvailable: Boolean,
        controlsAuthorized: Boolean,
        stripHeight: Int,
        usableProjectionHeight: Int,
        usableReservedBottom: Int,
    ): Plan {
        val fullProjection = foreground && surface == Surface.FULL_PROJECTION
        val backToHome = fullProjection && entry == Entry.HOME
        if (!fullProjection || !enabled || !readoutsAvailable ||
            stripHeight <= 0 || stripHeight >= usableProjectionHeight
        ) return Plan(Display.HIDDEN, 0, backToHome)

        // Never show a strip over the phone's own controls while a layout change is pending.
        val display = when {
            usableReservedBottom !in stripHeight until usableProjectionHeight -> Display.HIDDEN
            controlsAuthorized -> Display.CONTROLS
            else -> Display.READOUTS
        }
        return Plan(display, stripHeight, backToHome)
    }
}
