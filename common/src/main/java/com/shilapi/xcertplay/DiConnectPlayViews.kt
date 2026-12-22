package com.shilapi.xcertplay

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.view.View
import com.andrerinas.openheadunit.DiConnectViews
import com.shilapi.xcertplay.hud.ClusterTurnGuidance
import com.shilapi.xcertplay.media.CarPlayNowPlaying

/**
 * Di-Connect: Android Auto's GWM cluster layer and HUD are D-Play's own views, fed by D-Play's car
 * values and Android Auto's turn guidance and now playing, so they look and behave as in CarPlay.
 */
internal object DiConnectPlayViews {
    fun install(app: Context) {
        DiConnectViews.projectionHome = { activity, expand ->
            val dashboard = HomeDashboardView(activity).apply {
                useLiveProjection(expand)
            }
            object : DiConnectViews.ProjectionHome {
                override val view: View = dashboard
                override fun mapBounds(width: Int, height: Int) = dashboard.projectionBounds(width, height)
                override fun start() = dashboard.start()
                override fun stop() = dashboard.stop()
            }
        }
        DiConnectViews.projectionHomeClimate = { createProjectionHomeClimate(it) }
        DiConnectViews.cluster = { displayContext -> ClusterLayer(displayContext, app) }
        DiConnectViews.clusterFollowsCentreDisplay = H7FuelDoorSide.leftForBuild()
        DiConnectViews.clusterDirectionsWanted = { NavDemo.active || ClusterThemeStore.directionsCard(app) }
        DiConnectViews.clusterMapWindow = { context ->
            ClusterThemeStore.selected(context, ClusterConnection.ANDROID_AUTO).projectionWindow
        }
        DiConnectViews.hud = { displayContext, anchor -> HudLayer(displayContext, anchor) }
        DiConnectViews.hudTestLabel = { it.getString(com.shilapi.xcertplay.host.R.string.settings_gwm_hud_test) }
    }

    internal fun createProjectionHomeClimate(
        context: Context,
        climateOutput: ((List<Pair<String, Float>>) -> Unit)? = null,
    ): DiConnectViews.ProjectionHomeClimate {
        val dashboard = HomeDashboardView(context, climateOnly = true, climateOutput = climateOutput)
        return object : DiConnectViews.ProjectionHomeClimate {
            override val view: View = dashboard
            override val hasOpenPanel: Boolean get() = dashboard.climatePanelOpen
            override fun start() = dashboard.start()
            override fun stop() = dashboard.stop()
            override fun dismissPanel(): Boolean = dashboard.dismissClimatePanel()
            override fun bottomInsetPx(): Int = dashboard.climateBottomInsetPx()
        }
    }

    fun guidance(next: DiConnectViews.Guidance?): ClusterTurnGuidance? = next?.takeIf { it.icon != 0 }?.let {
        ClusterTurnGuidance(
            icon = it.icon,
            roundaboutExit = it.roundaboutExit,
            distanceMeters = it.distanceMeters,
            road = it.road,
            arrivalEpochSeconds = it.remainingSeconds.takeIf { s -> s >= 0 }
                ?.let { s -> System.currentTimeMillis() / 1000 + s },
            remainingSeconds = it.remainingSeconds.takeIf { s -> s >= 0 }?.toLong(),
            remainingMeters = it.remainingMeters.takeIf { m -> m >= 0 }?.toLong(),
            arrivalText = it.arrivalText?.trim()?.takeIf { text -> text.isNotEmpty() },
        )
    }

    private class ClusterLayer(displayContext: Context, private val app: Context) : DiConnectViews.Layer {
        private val hud = ClusterThemeFrame(displayContext, ClusterConnection.ANDROID_AUTO)
        private val vehicle: (GwmVehicleData.Snapshot?) -> Unit = { snapshot -> hud.post { hud.setSnapshot(snapshot) } }
        private val stopMusic = DiConnectViews.observeMusic { music ->
            ClusterMusicState.publish(CarPlayNowPlaying(
                title = music.title, album = music.album, artist = music.artist,
                durationMillis = music.durationMillis, elapsedMillis = music.positionMillis, playing = music.playing,
            ), music.artwork)
        }
        override val view: View get() = hud

        init { GwmVehicleData.addListener(app, vehicle) }

        override fun setMapWindow(window: DiConnectViews.MapWindow) { hud.setMapWindow(window) }
        override fun setMapPreviewRequest(request: (DiConnectViews.MapWindow) -> Boolean) {
            hud.setMapPreviewRequest(request)
        }
        override fun onMapPreviewReady() { hud.onMapPreviewReady() }

        override fun setGuidance(guidance: DiConnectViews.Guidance?) {
            // The parked preview replaces real guidance while it runs.
            val demo = NavDemo.current()
            hud.setTurnImage(if (demo == null) guidance?.turnImage else null)
            hud.setGuidance(demo ?: guidance(guidance))
        }

        override fun release() {
            GwmVehicleData.removeListener(vehicle)
            stopMusic()
            ClusterMusicState.publish(CarPlayNowPlaying(), null)
        }
    }

    private class HudLayer(displayContext: Context, anchor: Int) : DiConnectViews.Layer {
        private val hud = GwmAndroidAutoHeadUpView(displayContext).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            setAnchor(GwmAndroidAutoHeadUpView.Anchor.entries.getOrElse(anchor) { GwmAndroidAutoHeadUpView.Anchor.LEFT })
        }
        override val view: View get() = hud
        override fun setGuidance(guidance: DiConnectViews.Guidance?) {
            val demo = NavDemo.current()
            hud.setArrivalText(if (demo == null) guidance?.arrivalText else null)
            hud.setRoundaboutImage(if (demo == null) guidance?.roundaboutImage else null)
            hud.setTurnImage(if (demo == null) guidance?.turnImage else null)
            hud.setGuidance(demo ?: guidance(guidance))
        }
        override fun release() = Unit
    }
}

/** Registers [DiConnectPlayViews] when the app process starts, before any Android Auto session. */
internal class DiConnectViewsProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        context?.applicationContext?.let(DiConnectPlayViews::install)
        return true
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
