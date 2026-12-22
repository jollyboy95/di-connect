package com.andrerinas.openheadunit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.view.View
import com.andrerinas.openheadunit.gwm.GwmMusicState
import com.andrerinas.openheadunit.hud.BydGuidance

/** Lets Di-Connect's D-Play side draw Android Auto's GWM cluster layer and HUD with its own views. */
object DiConnectViews {
    interface ProjectionHome {
        val view: View
        fun mapBounds(width: Int, height: Int): android.graphics.RectF
        fun start()
        fun stop()
    }

    /** A projection-only host for the app's own Home climate UI. */
    interface ProjectionHomeClimate {
        val view: View
        val hasOpenPanel: Boolean
        fun start()
        fun stop()
        fun dismissPanel(): Boolean
        fun bottomInsetPx(): Int
    }

    @Volatile var projectionHomeClimate: ((Context) -> ProjectionHomeClimate)? = null

    var projectionHome: ((android.app.Activity, () -> Unit) -> ProjectionHome)? = null

    /** Next turn in the AMap broadcast codes D-Play's views draw (DiAuto's cluster codes). */
    data class Guidance(
        val icon: Int,
        val roundaboutExit: Int,
        val distanceMeters: Int,
        val road: String,
        val remainingMeters: Int,
        val remainingSeconds: Int,
        val arrivalText: String? = null,
        val roundaboutImage: ByteArray? = null,
        /** Google's arrow image for the next turn, when the phone sends one (any turn type). */
        val turnImage: ByteArray? = null,
    )

    data class Music(
        val title: String?,
        val artist: String?,
        val album: String?,
        val artwork: Bitmap?,
        val durationMillis: Long?,
        val positionMillis: Long?,
        val playing: Boolean,
    )

    interface Layer {
        val view: View
        fun setGuidance(guidance: Guidance?)
        /** Actual attached map surface, not the theme being requested for a future session. */
        fun setMapWindow(window: MapWindow) = Unit
        /** Reposition the current decoded map locally; never renegotiate its stream. */
        fun setMapPreviewRequest(request: (MapWindow) -> Boolean) = Unit
        fun onMapPreviewReady() = Unit
        fun release()
    }

    /** Where the cluster map goes, as fractions of its panel (0–1 is the whole panel). */
    data class MapWindow(val left: Float, val right: Float, val top: Float = 0f, val bottom: Float = 1f,
                         val contour: Contour = Contour.RECTANGULAR,
                         val safeContent: SafeContent? = null) {
        enum class Contour { RECTANGULAR, JUNCTION }
        /** Optional existing projection inset hints, in whole percent of this map window. */
        data class SafeContent(val left: Int, val top: Int, val right: Int, val bottom: Int) {
            val valid: Boolean get() = listOf(left,top,right,bottom).all { it in 0..90 } &&
                left + right <= 90 && top + bottom <= 90
        }
        val width: Float get() = right - left
        val height: Float get() = bottom - top
        val full: Boolean get() = this == FULL
        val valid: Boolean get() = width in .2f..1f && height in .5f..1f &&
            left >= 0f && right <= 1f && top >= 0f && bottom <= 1f && safeContent?.valid != false
        // Use one rounding rule for declared content, attached texture, and overlay bounds.
        data class Pixels(val left: Int, val top: Int, val width: Int, val height: Int) {
            val right: Int get() = left + width
            val bottom: Int get() = top + height
        }

        fun pixels(w: Int, h: Int): Pixels =
            Pixels((w * left).toInt(), (h * top).toInt(), (w * width).toInt(), (h * height).toInt())

        /** Visual outline only; the provider still negotiates its normal rectangular picture. */
        fun visualPath(w: Int, h: Int): Path {
            val box = pixels(w, h)
            fun x(f: Float) = box.left + f * box.width
            fun y(f: Float) = box.top + f * box.height
            return Path().apply {
                if (contour == Contour.RECTANGULAR) {
                    addRect(x(0f), y(0f), x(1f), y(1f), Path.Direction.CW)
                } else {
                    // Optical side wings cut only a shallow band of the provider image.
                    // Keep the lower right edge square for the provider's attribution.
                    moveTo(x(.012f), y(0f))
                    lineTo(x(.996f), y(0f))
                    cubicTo(x(.991f), y(.11f), x(.958f), y(.25f), x(.964f), y(.40f))
                    cubicTo(x(.967f), y(.58f), x(1f), y(.67f), x(1f), y(.75f))
                    lineTo(x(1f), y(1f))
                    lineTo(x(.016f), y(1f))
                    cubicTo(x(.030f), y(.85f), x(.056f), y(.67f), x(.052f), y(.49f))
                    cubicTo(x(.050f), y(.29f), x(.015f), y(.17f), x(.012f), y(0f))
                    close()
                }
            }
        }

        fun contentSize(w: Int, h: Int) = pixels(w,h).let { it.width to it.height }
        companion object { val FULL = MapWindow(0f, 1f) }
    }

    /** The map window the chosen cluster theme wants; read when an Android Auto session starts. */
    @Volatile var clusterMapWindow: ((Context) -> MapWindow)? = null

    /** True while Di-Connect's own directions card is wanted on the cluster (a Themes setting). */
    @Volatile var clusterDirectionsWanted: (() -> Boolean)? = null

    /** Installed only for the identified H7, never generic or forced GWM mode. */
    @Volatile var clusterFollowsCentreDisplay: Boolean = false

    /** Set by Di-Connect's D-Play side at start-up; while null, DiAuto's own views are used. */
    @Volatile var cluster: ((Context) -> Layer)? = null
    /** [anchor]: 0 left, 1 centre, 2 right, as both apps store it. */
    @Volatile var hud: ((Context, Int) -> Layer)? = null
    /** Reuse the already-translated parked HUD test label from the CarPlay host. */
    @Volatile var hudTestLabel: ((Context) -> String)? = null

    fun observeMusic(observer: (Music) -> Unit): () -> Unit = GwmMusicState.observe { s ->
        observer(Music(s.title, s.artist, s.album, s.artwork, s.durationMillis, s.positionNow(), s.playing))
    }

    /** What the phone sent on the now-playing channel this session, for the diagnostic report. */
    fun musicReport(): String = GwmMusicState.report()

    fun exitAudioReport(): String = com.andrerinas.openheadunit.aap.AaExitAudioEvidence.current.report()

    internal fun from(guidance: BydGuidance?): Guidance? = guidance?.let {
        Guidance(it.clusterIcon, it.roundaboutExit, it.distanceMeters, it.road, it.remainingMeters, it.remainingSeconds, it.arrivalText, it.roundaboutImage?.toByteArray(), it.turnImage?.toByteArray())
    }
}
