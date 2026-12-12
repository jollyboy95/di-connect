package com.andrerinas.openheadunit.gwm

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.DiConnectViews
import com.andrerinas.openheadunit.hud.ClusterMapConfig

/**
 * What DiAuto declares to the phone for the GWM cluster map, built on DiAuto's own
 * [ClusterMapConfig.Profile] so the declaration, decoder and crop are the existing ones.
 *
 * The phone draws its map (and, for Google Maps, its own small cluster cards) inside the content
 * insets. On the GWM layout those insets are the band between the custom navigation card at the
 * top and the instrument strip at the bottom, so the car marker sits in the clear part of the map
 * and the phone's cards stay out from under the custom layer. The map itself still fills the panel.
 */
internal object GwmClusterProfile {
    /** Panel percentages of the approved layout; see [GwmClusterLayerView]. */
    const val SAFE_TOP = 31
    const val SAFE_BOTTOM = 25
    const val SAFE_LEFT = 6
    const val SAFE_RIGHT = 6

    /** Marker steps reuse DiAuto's dashboard settings; this many percent per step. */
    private const val STEP = 5

    /**
     * The map window declared to the phone for this connection. The map view follows it until the
     * next connection, so a theme change mid-session never puts a full map in a half window.
     */
    @Volatile var declaredWindow: com.andrerinas.openheadunit.DiConnectViews.MapWindow =
        com.andrerinas.openheadunit.DiConnectViews.MapWindow.FULL
        private set

    @Volatile var declaredExperiment = GwmMapExperiments.Mode.CURRENT
        private set

    /** The profile declared to the phone this connection, for the selected cluster display. */
    fun forSession(context: Context): ClusterMapConfig.Profile {
        declaredExperiment = GwmMapExperiments.mode(context)
        val window = runCatching { com.andrerinas.openheadunit.DiConnectViews.clusterMapWindow?.invoke(context) }
            .getOrNull()?.takeIf { it.valid }
            ?: com.andrerinas.openheadunit.DiConnectViews.MapWindow.FULL
        val changed = window != declaredWindow
        declaredWindow = window
        // The cluster window can already be up (it is after a restart, before the phone asks for
        // the services): rebuild it so the map view takes the new window and crop.
        if (changed) {
            val app = context.applicationContext
            android.os.Handler(android.os.Looper.getMainLooper()).post { GwmOutputs.refresh(app) }
        }
        val id = GwmSettings(context).clusterDisplayId
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1)
            (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)?.getDisplay(id) else null
        return forDisplay(context, display)
    }

    /** The same profile for an already resolved [display]; null assumes the H7's 1920x720 panel. */
    fun forDisplay(context: Context, display: Display?): ClusterMapConfig.Profile {
        val settings = App.provide(context).settings
        var w = 0
        var h = 0
        if (display != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            val size = android.graphics.Point()
            @Suppress("DEPRECATION")
            display.getRealSize(size)
            w = size.x
            h = size.y
        }
        // A split theme's map is drawn for its window, not the whole panel.
        val window = declaredWindow
        if (!window.full) {
            if (w <= 0 || h <= 0) { w = ClusterMapConfig.PANEL_WIDTH; h = ClusterMapConfig.PANEL_HEIGHT }
            val (contentW, contentH) = window.contentSize(w, h)
            w = contentW
            h = contentH
        }
        return profile(w, h, ClusterMapConfig.Detail.of(settings.clusterMapDetail), 0, 0,
            declaredExperiment, window.safeContent, autoLabels = GwmSettings(context).autoMapLabels,
            nativePixelViewport = window.nativePixelViewport)
    }

    /**
     * @param panelWidth size of the selected cluster display, or 0 when it is not present yet
     * (then the H7's 8:3 panel is assumed).
     */
    fun profile(panelWidth: Int, panelHeight: Int, detail: ClusterMapConfig.Detail, markerX: Int, markerY: Int,
        experiment: GwmMapExperiments.Mode = GwmMapExperiments.Mode.CURRENT,
        safeContent: DiConnectViews.MapWindow.SafeContent? = null,
        autoLabels: Boolean = false,
        nativePixelViewport: Boolean = false): ClusterMapConfig.Profile {
        val size = if (experiment == GwmMapExperiments.Mode.STOCK_STREAM) ClusterMapConfig.Size.LARGE else ClusterMapConfig.Size.NORMAL
        val pw = if (panelWidth > 0 && panelHeight > 0) panelWidth else ClusterMapConfig.PANEL_WIDTH
        val ph = if (panelWidth > 0 && panelHeight > 0) panelHeight else ClusterMapConfig.PANEL_HEIGHT
        // Keep the panel's shape inside the 16:9 codec frame; anything taller than 16:9 is
        // letterboxed left and right instead.
        var contentWidth = size.codecWidth
        var contentHeight = (contentWidth.toLong() * ph / pw).toInt()
        if (contentHeight > size.codecHeight) {
            contentHeight = size.codecHeight
            contentWidth = (contentHeight.toLong() * pw / ph).toInt().coerceAtMost(size.codecWidth)
        }
        // Preserve the existing manual/Auto label choice independently of framing.
        val labelDetail = autoLabelDetail(pw, ph, contentWidth, contentHeight)
        // A narrow artwork opening no longer needs a 1920px-wide active picture scaled
        // down to fit. On supported large apertures, negotiate only as many active pixels
        // as the display can physically show. Retain the 1920x1080 codec, include every
        // active pixel (including provider overlays), and never amplify a smaller picture.
        // Compact, oversized or explicitly experimental openings keep the tested baseline.
        if (nativePixelViewport && experiment == GwmMapExperiments.Mode.CURRENT &&
            pw in 960..1728 && ph in 480..960 && pw <= contentWidth && ph <= contentHeight) {
            contentWidth = pw
            contentHeight = ph
        }
        return ClusterMapConfig.Profile(
            codecResolution = size.codecResolution,
            codecWidth = size.codecWidth,
            codecHeight = size.codecHeight,
            widthMargin = size.codecWidth - contentWidth,
            heightMargin = size.codecHeight - contentHeight,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            density = when {
                experiment == GwmMapExperiments.Mode.STOCK_STREAM || experiment == GwmMapExperiments.Mode.STOCK_DPI -> 160
                autoLabels && experiment == GwmMapExperiments.Mode.CURRENT ->
                    labelDetail.dpi
                else -> detail.dpi
            },
            contentInsets = GwmMapExperiments.insets(experiment, contentWidth, contentHeight,
                insets(contentWidth, contentHeight, markerX, markerY, safeContent)),
        )
    }

    /**
     * A physically smaller theme window can shrink the phone's whole drawing.
     * Compensate with just one density step on windows that reduce the stream
     * below 80%; avoid the extra-large label mode automatically to limit clutter.
     * Never use the density choice to select buffer dimensions or trim map content.
     */
    internal fun autoLabelDetail(windowWidth:Int,windowHeight:Int,contentWidth:Int,contentHeight:Int): ClusterMapConfig.Detail {
        if (minOf(windowWidth,windowHeight,contentWidth,contentHeight) <= 0)
            return ClusterMapConfig.Detail.NORMAL
        val scale = minOf(windowWidth.toFloat()/contentWidth,windowHeight.toFloat()/contentHeight)
        return if(scale < .80f) ClusterMapConfig.Detail.LARGE else ClusterMapConfig.Detail.NORMAL
    }

    fun insets(contentWidth: Int, contentHeight: Int, markerX: Int, markerY: Int,
        safeContent: DiConnectViews.MapWindow.SafeContent? = null): ClusterMapConfig.Insets {
        val dx = markerX.coerceIn(ClusterMapConfig.HORIZONTAL_STEPS) * STEP
        val dy = markerY.coerceIn(ClusterMapConfig.VERTICAL_STEPS) * STEP
        val safe = safeContent?.takeIf { it.valid }
        val (left, right) = shift(safe?.left ?: SAFE_LEFT, safe?.right ?: SAFE_RIGHT, dx)
        val (top, bottom) = shift(safe?.top ?: SAFE_TOP, safe?.bottom ?: SAFE_BOTTOM, dy)
        return ClusterMapConfig.Insets(
            top = contentHeight * top / 100,
            bottom = contentHeight * bottom / 100,
            left = contentWidth * left / 100,
            right = contentWidth * right / 100,
        )
    }

    /** Moves an inset pair by [delta] percent, keeping the span and both edges on the panel. */
    internal fun shift(start: Int, end: Int, delta: Int): Pair<Int, Int> {
        val span = 100 - start - end
        val newStart = (start + delta).coerceIn(0, 100 - span)
        return newStart to (100 - span - newStart)
    }
}
