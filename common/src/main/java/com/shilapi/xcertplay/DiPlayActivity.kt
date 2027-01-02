// SPDX-License-Identifier: AGPL-3.0-only
// UI copy and visual language adapted from DiAuto. See docs/THIRD_PARTY_NOTICES.md.
package com.shilapi.xcertplay

import com.shilapi.xcertplay.diagnostics.VehicleReading
import com.shilapi.xcertplay.airplay.SetupObservation
import android.Manifest
import android.app.AlertDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.view.Window
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.doOnLayout
import androidx.core.view.WindowCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.shilapi.xcertplay.adb.LocalAdb
import com.shilapi.xcertplay.airplay.AirPlayDisplaySettings
import com.shilapi.xcertplay.airplay.CarPlayClusterDisplay
import com.shilapi.xcertplay.airplay.CarPlayDisplayScale
import com.shilapi.xcertplay.airplay.ClusterSpeedometerOverlay
import com.shilapi.xcertplay.airplay.ClusterTurnCardOverlay
import com.shilapi.xcertplay.backup.SettingsBackupCodec
import com.shilapi.xcertplay.backup.SettingsBackupEndpoint
import com.shilapi.xcertplay.backup.SettingsBackupServer
import com.shilapi.xcertplay.backup.SettingsQrCode
import com.shilapi.xcertplay.compat.closeCompat
import com.shilapi.xcertplay.hud.BydAdbAccess
import com.shilapi.xcertplay.hud.BydNavigationOutputs
import com.shilapi.xcertplay.hud.BydFieldSource
import com.shilapi.xcertplay.hud.BydOutputSettings
import com.shilapi.xcertplay.hud.BydVehicleCapabilities
import com.shilapi.xcertplay.telecom.PhoneAudioRoute
import com.shilapi.xcertplay.hud.BydVehicleField
import com.shilapi.xcertplay.hud.BydVehicleFieldStore
import com.shilapi.xcertplay.hud.BydVehicleProbeOutcome
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.media.AmbientColorMode
import com.shilapi.xcertplay.media.AmbientColorSpeed
import com.shilapi.xcertplay.media.AmbientIdleBehavior
import com.shilapi.xcertplay.media.AmbientMusicController
import com.shilapi.xcertplay.media.AmbientColorSource
import com.shilapi.xcertplay.media.AmbientMusicSettings
import com.shilapi.xcertplay.media.MtkDecoderTuning
import com.shilapi.xcertplay.network.CarHotspotConfigRead
import com.shilapi.xcertplay.network.CarHotspotConfigWrite
import com.shilapi.xcertplay.network.CarHotspotSavedCredentials
import com.shilapi.xcertplay.network.CarHotspotSettings
import com.shilapi.xcertplay.network.CarHotspotTethering
import com.shilapi.xcertplay.network.HotspotCredentials
import com.shilapi.xcertplay.network.WifiP2pChannels
import com.shilapi.xcertplay.orchestration.ManualHotspotProvisioning
import com.shilapi.xcertplay.orchestration.ManualHotspotSecurity
import com.shilapi.xcertplay.orchestration.ManualHotspotValidation
import com.shilapi.xcertplay.orchestration.MfiTarget
import com.shilapi.xcertplay.orchestration.WirelessHotspotMode
import com.shilapi.xcertplay.settings.SettingsTheme
import com.shilapi.xcertplay.settings.SettingsWidgets
import com.shilapi.xcertplay.setup.DiLinkGeneration
import com.shilapi.xcertplay.setup.SetupGuide
import com.shilapi.xcertplay.transport.EvChargingConnectors
import com.shilapi.xcertplay.update.BackgroundUpdateScheduler
import com.shilapi.xcertplay.update.UpdateApkExport
import com.shilapi.xcertplay.update.UpdateAvailability
import com.shilapi.xcertplay.update.UpdateCatalog
import com.shilapi.xcertplay.update.UpdateChecksums
import com.shilapi.xcertplay.update.UpdateClient
import com.shilapi.xcertplay.update.UpdateRelease
import com.shilapi.xcertplay.update.UpdateReleaseLookup
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal enum class SettingsCategory {
    OVERVIEW, CONNECTION, DISPLAY, AUDIO, CLUSTER, NAVIGATION, CLIMATE, VEHICLE, APPEARANCE, LANGUAGE, DIAGNOSTICS, ADVANCED, ABOUT,
}

/** A settings card. Every entry needs one category in [SettingsInformationArchitecture]; see AGENTS.md. */
internal enum class SettingsSection {
    CARPLAY_CONTROLS,
    WHEEL_KEYS,
    ANDROID_AUTO,
    CONNECTION_SETUP,
    DIAGNOSTICS,
    AUTOMATIC_CONNECTION,
    USB_CONNECTION,
    BYD_ADB,
    DISPLAY_AND_PERFORMANCE,
    EXPERIMENTAL_DISPLAY,
    ADVANCED_MEDIA,
    AMBIENT_LIGHTING,
    CAR_BUTTON,
    AUDIO_ROUTING,
    START_APP,
    NAVIGATION_WHEEL,
    LOCATION,
    CLUSTER_MAP,
    GWM_CLUSTER,
    GWM_HOTSPOT,
    CLIMATE_LIVE,
    CLIMATE_STRIP,
    APPEARANCE,
    LAUNCHER_BUBBLE,
    BYD_NAVIGATION,
    PERMISSIONS_AND_HELP,
    LANGUAGE,
}

internal object SettingsInformationArchitecture {
    val sectionsByCategory: Map<SettingsCategory, Set<SettingsSection>> = mapOf(
        SettingsCategory.OVERVIEW to emptySet(),
        SettingsCategory.LANGUAGE to setOf(SettingsSection.LANGUAGE),
        SettingsCategory.ABOUT to emptySet(),
        SettingsCategory.CONNECTION to setOf(
            SettingsSection.ANDROID_AUTO,
            SettingsSection.GWM_HOTSPOT,
            SettingsSection.CONNECTION_SETUP,
            SettingsSection.AUTOMATIC_CONNECTION,
            SettingsSection.USB_CONNECTION,
            SettingsSection.BYD_ADB,
            SettingsSection.PERMISSIONS_AND_HELP,
        ),
        SettingsCategory.DISPLAY to setOf(SettingsSection.DISPLAY_AND_PERFORMANCE),
        SettingsCategory.AUDIO to setOf(SettingsSection.AUDIO_ROUTING, SettingsSection.START_APP),
        SettingsCategory.NAVIGATION to setOf(SettingsSection.LOCATION, SettingsSection.BYD_NAVIGATION),
        SettingsCategory.VEHICLE to setOf(
            SettingsSection.CARPLAY_CONTROLS,
            SettingsSection.WHEEL_KEYS,
            SettingsSection.CAR_BUTTON,
        ),
        SettingsCategory.DIAGNOSTICS to setOf(SettingsSection.DIAGNOSTICS),
        SettingsCategory.CLUSTER to setOf(SettingsSection.GWM_CLUSTER, SettingsSection.CLUSTER_MAP),
        SettingsCategory.CLIMATE to setOf(SettingsSection.CLIMATE_LIVE, SettingsSection.CLIMATE_STRIP),
        SettingsCategory.APPEARANCE to setOf(SettingsSection.APPEARANCE),
        SettingsCategory.ADVANCED to setOf(
            SettingsSection.LAUNCHER_BUBBLE,
            SettingsSection.EXPERIMENTAL_DISPLAY,
            SettingsSection.ADVANCED_MEDIA,
            SettingsSection.NAVIGATION_WHEEL,
            SettingsSection.AMBIENT_LIGHTING,
        ),
    )
}

/** DiAuto's visual language, with a connection flow for an independent CarPlay receiver. */
class DiPlayActivity : ComponentActivity(), AppAppearanceOwner {
    private val handler = Handler(Looper.getMainLooper())
    private var appNight = true
    override val currentAppNight: Boolean get() = appNight
    private var palette = DiPlayPalette.DARK
    private var appearanceObserverRemoval: (() -> Unit)? = null
    private var appearanceUpdatesResumed = false
    private var appearanceRenderPending = false
    private var appearanceButtonFocusPending = false
    private var windowLearning: WindowKeyLearning? = null
    private val windowLearningPresses = WheelKeyPresses()
    private val endWindowLearning = Runnable { cancelKeyLearning() }
    private var page = "home"
    internal var ambientSupportCheck: (Context) -> java.util.concurrent.CompletableFuture<Boolean> = AmbientMusicController::checkSupport
    internal var carRhythmSupportCheck: (Context) -> java.util.concurrent.CompletableFuture<Boolean> =
        com.shilapi.xcertplay.hud.BydCarMusicRhythm::checkSupport
    private var settingsCategory = SettingsCategory.OVERVIEW
    private var connectionSettingsReturnCategory: SettingsCategory? = null
    private var setupStep = SetupGuide.STEP_CAR
    private var setupFromSettings = false
    private var settingsSectionFilter: Set<SettingsSection>? = null
    private var clusterSafeAreaDialog: Dialog? = null
    private var clusterContentRequestVersion = 0L
    private var pendingCarHotspotSetup = false
    private var hotspotJoinControls: HotspotJoinControls? = null
    private var setupError: String? = null
    // GWM H7 cluster tools: last display scan, and the read-only steering probe while it runs.
    private var gwmScanResult: String? = null
    private var hotspotBandCheckInProgress = false
    private var hotspotBandCheckResult: String? = null
    private var gwmSteeringObserver: org.dplay.gwm.GwmSteeringKeyObserver? = null
    private val gwmSteeringEvents = ArrayDeque<String>()
    private var gwmSteeringLabel: TextView? = null
    private var status: TextView? = null
    private val editorialStart: Boolean
        get() = page == "home" && !isCompactLayout && resources.configuration.screenWidthDp >= 700
    private var connectionDetails = false
    private var showConnectionDetails: ((Boolean) -> Unit)? = null
    private var startViewportHeight = 0
    private var homeCardTitle: TextView? = null
    private var homeConnectionHint: TextView? = null
    private var homeStatusDot: View? = null
    private var connectButton: Button? = null
    private var androidAutoButton: Button? = null
    private var disconnectButton: Button? = null
    private var lastRunning: Boolean? = null
    private var pendingWireless = false
    private var bluetoothSettingsVisited = false
    private var initialLaunch = true
    private var notificationTransport = true
    private var exportInProgress = false
    private var usbPermissionOperation: UsbPermissionSetup.Operation? = null
    private var usbPermissionDialog: AlertDialog? = null
    internal var usbPermissionOperationFactory: (Context) -> UsbPermissionSetup.Operation = {
        UsbPermissionSetup.Operation(it.applicationContext)
    }
    internal var selectedMtkDecoderName: (String) -> String? = MtkDecoderTuning::selectedDecoderName
    private var navigationStreamType = 14
    private var testToneTrack: AudioTrack? = null
    private var toneStop: Runnable? = null
    private var exportButton: Button? = null
    private var rootScroll: ScrollView? = null
    private var settingsRailScroll: ScrollView? = null
    private var reconnectBar: View? = null
    private var readinessCard: LinearLayout? = null
    private var searchIndexSink: MutableList<String>? = null
    private var settingsSearchBox: EditText? = null
    private var settingsSearchPopup: PopupWindow? = null
    private var settingsSearchIndex: List<SettingsSearchResult>? = null
    private var settingsSearchQuery = ""
    private var settingsSearchExpanded = false
    private var settingsSearchIndexing = false
    private var settingsSearchRestoreFocus = false
    private var renderedReadiness: SettingsReadiness? = null
    private var renderedPage: String? = null
    private var renderedSettingsCategory: SettingsCategory? = null
    private var pendingScrollY: Int? = null
    private var pendingRailScrollY: Int? = null
    private var pendingRailFocus = false
    private var bydVehicleAdvancedExpanded = false
    private var adbAccessState: BydAdbAccess.State? = null
    private var adbCheckInProgress = false
    private var adbCheckMayAsk = false
    private var adbCheckFailed = false
    private var vehicleProbeAuthorizationInProgress = false
    private var vehicleProbeInProgress = false
    private var vehicleProbeOutcome: BydVehicleProbeOutcome? = null
    private var adbCheckGeneration = 0
    private var adbStatus: TextView? = null
    private var availableUpdate: UpdateRelease? = null
    private var updateSavedPath: String? = null
    private var updateSavedUri: Uri? = null
    /** Runs the check of the public update copy; tests run it inline. */
    internal var updateInstallWorker: (Runnable) -> Unit = { Thread(it, "diplay-update-install").start() }
    @Volatile private var updateStage = UpdateStage.IDLE
    @Volatile private var backupServer: SettingsBackupServer? = null
    @Volatile private var backupEndpoint: SettingsBackupEndpoint? = null
    /** The Settings category that opened the phone page, and the one to go back to. */
    private var backupOpenedFrom = SettingsCategory.ABOUT
    @Volatile private var backupSummary: String? = null
    @Volatile private var updateGeneration = 0
    @Volatile private var updateProgress: Int? = null
    private var updateRelease: UpdateRelease? = null
    private var updateFile: File? = null
    private var updateMessage: String? = null
    private var carButtonCard: LinearLayout? = null
    private var bydAdbControls: LinearLayout? = null
    private var adbSwitchChangePending = false
    private var pausedForAdbSwitchChange = false
    private var updatingAdbSwitches = false
    private val adbSwitches = mutableMapOf<Int, Pair<Switch, () -> Boolean>>()
    private var hotspotStartupResult: CarHotspotTethering.Result? = null
    @Volatile private var startupHotspotCancelled = false
    @Volatile private var vehicleProbeGeneration = 0
    @Volatile private var vehicleValidationGeneration = 0
    private val vehicleOperationLock = Any()
    private var automaticVehicleValidationStarted = false
    private var automaticVehicleValidationInProgress = false
    private var automaticVehicleValidationPending = false
    private var pendingVehicleReplacement: BydVehicleCapabilities? = null
    // The saved snapshot [pendingVehicleReplacement] was compared with.
    private var pendingVehicleReplacementExpected: BydVehicleCapabilities? = null
    private var pendingVehicleLostFields: Set<BydVehicleField> = emptySet()
    private var defaultVehicleStatus: BydAdbAccess.Status? = null
    private var vehicleDataReconnectPending = false
    private val automaticVehicleValidation = Runnable {
        automaticVehicleValidationPending = false
        validateSavedVehicleConfigurationAutomatically()
    }
    private data class VehicleProbeAttempt(
        val outcome: BydVehicleProbeOutcome,
        val heldCandidate: BydVehicleCapabilities? = null,
        val lostFields: Set<BydVehicleField> = emptySet(),
        val snapshotChanged: Boolean = false,
        val allowedOnlyOnce: Boolean = false,
    )

    private data class VehicleValidationAttempt(
        val status: BydAdbAccess.Status,
        val outcome: BydVehicleProbeOutcome? = null,
        val heldCandidate: BydVehicleCapabilities? = null,
        val lostFields: Set<BydVehicleField> = emptySet(),
        val snapshotChanged: Boolean = false,
        val savedFieldsReadable: Boolean = false,
    )
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        connect(notificationTransport)
    }
    private val tick = object : Runnable {
        override fun run() { refreshStatus(); handler.postDelayed(this, 1000) }
    }
    private val appearancePoll = object : Runnable {
        override fun run() {
            checkForAppearanceChange()
            if (appearanceUpdatesResumed) handler.postDelayed(this, APPEARANCE_POLL_MILLIS)
        }
    }
    private val bluetoothPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) choosePhone() else permissionHelp(getString(R.string.nearby_devices), getString(R.string.allow_nearby_devices_so_diplay_can_connect_to_your_paired))
    }
    private val androidAutoBluetoothPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) chooseAndroidAutoPhone(connectAfter = true)
        else permissionHelp(getString(R.string.nearby_devices), getString(R.string.allow_nearby_devices_so_diplay_can_connect_to_your_paired))
    }
    private val bluetoothAutoConnectPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (DiPlayPreferences.phoneAddress(this) == null) choosePhone()
        } else {
            DiPlayPreferences.saveConnectOnPhoneBluetooth(this, false)
            render()
            permissionHelp(getString(R.string.nearby_devices), getString(R.string.allow_nearby_devices_so_diplay_can_connect_to_your_paired))
        }
    }
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasPreciseLocation()) {
            applyLocationReporting(true)
        } else {
            render()
            permissionHelp(getString(R.string.location), getString(R.string.allow_precise_location_for_diplay_in_the_head_unit_s_app_p))
        }
    }
    private val iconPicker = registerForActivityResult(ActivityResultContracts.GetContent(), ::cropIcon)
    private val iconDocumentPicker = registerForActivityResult(ActivityResultContracts.OpenDocument(), ::cropIcon)
    private fun cropIcon(uri: Uri?) {
        if (uri != null) iconCrop.launch(Intent(this, ImageCropActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
    private val iconCrop = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        refreshCarButton()
        carButtonSaved()
    }
    private val export = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) exportDiagnostics(uri)
    }
    // CarPlay authentication resources: source builds ship without them, so the driver imports
    // identity.pk8 + certificate.p7b, or copies them out of a compatible DiPlay APK.
    private val authFilesPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) importAuthentication {
            if (uris.size != 2) throw AuthenticationImport.ImportException(getString(R.string.settings_auth_import_need_both))
            val (first, second) = uris.map { uri ->
                contentResolver.openInputStream(uri)?.use(AuthenticationImport::readBounded)
                    ?: throw AuthenticationImport.ImportException(getString(R.string.settings_auth_import_need_both))
            }
            AuthenticationImport.fromFiles(first, second)
        }
    }
    private val authApkPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importAuthentication {
            contentResolver.openInputStream(uri)?.use(AuthenticationImport::fromApk)
                ?: throw AuthenticationImport.ImportException(getString(R.string.settings_auth_import_not_found))
        }
    }
    private fun launchAuthPicker(launch: () -> Unit) {
        runCatching(launch).onFailure { toast(getString(R.string.settings_auth_import_no_picker)) }
    }
    private fun importAuthentication(read: () -> AuthenticationImport.Resources) {
        Thread({
            val result = runCatching { AuthenticationImport.install(applicationContext, read()) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess {
                    DiPlayBootstrap.reset()
                    setupError = runCatching { DiPlayBootstrap.ensure(this, AirPlayPersistence.loadMfiTarget(this)) }
                        .exceptionOrNull()?.let {
                            android.util.Log.e("DiPlaySetup", "CarPlay authentication could not be loaded", it)
                            getString(R.string.setup_error_auth)
                        }
                    toast(getString(R.string.settings_auth_import_done))
                }.onFailure { error ->
                    android.util.Log.w("DiPlaySetup", "CarPlay authentication import failed: ${error.javaClass.simpleName}")
                    val reason = (error as? AuthenticationImport.ImportException)?.message
                        ?: getString(R.string.settings_auth_import_not_found)
                    toast(getString(R.string.settings_auth_import_failed, reason))
                }
                render()
            }
        }, "auth-import").start()
    }
    // Android 9: storage access puts the report in the visible Downloads/Di-Connect folder.
    // A denial still saves the report, only in Di-Connect's own storage.
    private val reportStoragePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        exportDiagnostics()
    }

    private var languagePreferenceAtCreate = AppLocale.SYSTEM

    private var interfaceOverride: Configuration? = null
    private var interfaceSystemDensityDpi = 0
    private var interfaceRecreateRequested = false

    private fun enforceInterfaceSize(): Boolean {
        val language = AppLocale.enforce(this)
        if (language) android.util.Log.i("DiPlayUi", "app language re-applied")
        val override = interfaceOverride ?: return language
        val found = resources.displayMetrics.densityDpi
        if (!InterfaceSize.enforce(resources, override)) return language
        android.util.Log.i("DiPlayUi", "interface size re-applied: $found -> ${override.densityDpi} dpi")
        return true
    }

    override fun attachBaseContext(newBase: Context) {
        val base = AppLocale.wrap(newBase)
        super.attachBaseContext(base)
        interfaceSystemDensityDpi = base.resources.configuration.densityDpi
        interfaceOverride = InterfaceSize.attach(this, base)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Back on the home page finishes this activity while the session runs on, so the icon lands here.
        if (savedInstanceState == null && isLauncherIntent(intent) && CarPlayBackgroundSession.hasSession()) {
            openProjection(); finish(); return
        }
        scheduleBackgroundUpdateChecks()
        HotspotBandGuard.checkOnStart(applicationContext)
        Thread({ AdbSwitch.keepOn(applicationContext) }, "adb-keep-on").start()
        handler.postDelayed({ if (!isFinishing && !isDestroyed) DiConnectStartApp.onStart(this) }, 1500)
        val volumeApp = applicationContext
        com.andrerinas.openheadunit.gwm.GwmClimateBar.volumeKey = { up ->
            AdbSwitch.withAdb(volumeApp) {
                com.shilapi.xcertplay.adb.LocalAdb(com.shilapi.xcertplay.adb.AdbKeys.load(volumeApp)).use { adb ->
                    if (adb.connect(mayAsk = false) == com.shilapi.xcertplay.adb.LocalAdb.Access.READY)
                        adb.shell("input keyevent ${if (up) 24 else 25}", 3_000)
                }
            }
        }
        availableUpdate = UpdateAvailability.available(this, version())
        enforceInterfaceSize()
        refreshAppearance()
        rememberLaunchAppearance()
        languagePreferenceAtCreate = AppLocale.preference(this)
        com.shilapi.xcertplay.hud.BydNavigationOutputs.onAppOpened(applicationContext)
        // A previous run may have been killed while it held the cluster projection; hand it back
        // before showing anything, so the cluster is not left on DiPlay's last frame.
        GeelyClusterProjection.releaseStale(applicationContext)
        PhoneAudioRoute.attach(applicationContext)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        applyWindowAppearance()
        setupError = runCatching { DiPlayBootstrap.ensure(this, AirPlayPersistence.loadMfiTarget(this)) }.exceptionOrNull()?.let {
            android.util.Log.e("DiPlaySetup", "CarPlay authentication could not be loaded", it)
            getString(R.string.setup_error_auth)
        }
        pendingCarHotspotSetup = savedInstanceState?.getBoolean("pending_car_hotspot") ?: false
        bydVehicleAdvancedExpanded = savedInstanceState?.getBoolean("byd_vehicle_advanced") ?: false
        settingsCategory = savedInstanceState?.getString("settings_category")
            ?.let { runCatching { SettingsCategory.valueOf(it) }.getOrNull() }
            ?: SettingsCategory.OVERVIEW
        connectionSettingsReturnCategory = savedInstanceState?.getString("connection_settings_return_category")
            ?.let { runCatching { SettingsCategory.valueOf(it) }.getOrNull() }
        setupStep = savedInstanceState?.getInt("setup_step") ?: SetupGuide.STEP_CAR
        setupFromSettings = savedInstanceState?.getBoolean("setup_from_settings") ?: false
        page = savedInstanceState?.getString("page") ?: intent.getStringExtra("page")
            ?: if (diConnectEntryEnabled()) "home" else if (setupError == null && SetupGuide.shouldOpenOnLaunch(SetupGuide.seen(this),
                    DiPlayPreferences.phoneAddress(this) != null)) "setup" else "home"
        render()
        scheduleAutomaticVehicleValidation()
        handleWirelessRecovery()
        if (consumeBluetoothAutoConnectIntent(intent)) {
            if (initialLaunch) {
                initialLaunch = false
                startCarHotspotOnLaunch()
            }
            handler.post { connect(true) }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (editorialStart && connectionDetails) showConnectionDetails?.invoke(false)
                else if (page != "home") navigateBack()
                else { isEnabled = false; onBackPressedDispatcher.onBackPressed(); isEnabled = true }
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent)
        connectionSettingsReturnCategory = null
        // CarPlay runs in its own task, so the launcher icon resumes this one. Settings opened from
        // CarPlay carry a "page" extra, which isLauncherIntent rejects.
        if (isLauncherIntent(intent) && CarPlayBackgroundSession.hasSession()) {
            page = "home"; render(); openProjection(); return
        }
        // Di-Connect: the icon returns to a connected Android Auto the same way.
        if (isLauncherIntent(intent) && com.andrerinas.openheadunit.DiConnectAndroidAuto.isConnected(this)) {
            page = "home"; render(); com.andrerinas.openheadunit.DiConnectAndroidAuto.connect(this); return
        }
        page = intent.getStringExtra("page") ?: "home"; render()
        automaticVehicleValidationStarted = false
        scheduleAutomaticVehicleValidation()
        handleWirelessRecovery()
        if (consumeBluetoothAutoConnectIntent(intent)) {
            if (initialLaunch) {
                initialLaunch = false
                startCarHotspotOnLaunch()
            }
            handler.post { connect(true) }
        }
    }
    private fun consumeBluetoothAutoConnectIntent(intent: Intent): Boolean {
        if (intent.getBooleanExtra(DiConnectPhoneWake.EXTRA_ANDROID_AUTO, false)) {
            intent.removeExtra(DiConnectPhoneWake.EXTRA_ANDROID_AUTO)
            if (!com.andrerinas.openheadunit.DiConnectAndroidAuto.isConnected(this) && !CarPlayBackgroundSession.hasSession())
                handler.post { if (!isFinishing && !isDestroyed) connectAndroidAuto(choosePhoneIfNeeded = false) }
            return false
        }
        val requested = intent.getBooleanExtra(PhoneBluetoothReceiver.EXTRA_AUTO_CONNECT, false)
        intent.removeExtra(PhoneBluetoothReceiver.EXTRA_AUTO_CONNECT)
        return requested && DiPlayPreferences.connectOnPhoneBluetooth(this) &&
            DiPlayPreferences.phoneAddress(this) != null && setupError == null &&
            !CarPlayBackgroundSession.hasSession()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", page)
        outState.putString("settings_category", settingsCategory.name)
        connectionSettingsReturnCategory?.let { outState.putString("connection_settings_return_category", it.name) }
        outState.putBoolean("pending_car_hotspot", pendingCarHotspotSetup)
        outState.putBoolean("byd_vehicle_advanced", bydVehicleAdvancedExpanded)
        outState.putInt("setup_step", setupStep)
        outState.putBoolean("setup_from_settings", setupFromSettings)
        super.onSaveInstanceState(outState)
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (updateInterfaceSize(newConfig)) return
        refreshAppearance()
        render()
    }

    /** True while a density change is recreating this activity. */
    private fun updateInterfaceSize(configuration: Configuration): Boolean {
        if (interfaceRecreateRequested) return true
        // The activity handles real system density changes too. Its callback contains our installed
        // density, while application resources retain the current unscaled system density.
        applicationContext.resources.configuration.densityDpi.takeIf { it > 0 }?.let {
            interfaceSystemDensityDpi = it
        }
        val next = InterfaceSize.configurationChange(configuration, interfaceSystemDensityDpi,
            InterfaceSize.preference(this))
        if (InterfaceSize.needsRecreate(interfaceOverride, next)) {
            interfaceRecreateRequested = true
            recreate()
            return true
        }
        interfaceOverride = next
        return false
    }
    private fun gwmClusterSettings(card: LinearLayout) {
        if (GwmMode.detected()) {
            card.addView(label(getString(R.string.settings_gwm_detected), 14, MUTED))
        } else {
            toggle(card, getString(R.string.settings_gwm_force), getString(R.string.settings_gwm_force_description),
                AirPlayPersistence.loadGwmForced(this)) {
                AirPlayPersistence.saveGwmForced(this, it)
                markReconnectNeeded()
                render()
            }
        }
        if (!GwmMode.active(this)) return

        listOf(false, true).forEach { hud ->
            val title = getString(if (hud) R.string.settings_gwm_hud_text_color else R.string.settings_gwm_cluster_text_color)
            val value = ClusterThemeStore.textColor(this, hud)?.let { String.format(Locale.US, "#%06X", it and 0xFFFFFF) }
                ?: getString(R.string.settings_gwm_text_color_original)
            card.addView(button("$title · $value", false) { projectedTextColorPicker(hud) }, matchButton(CONTROL_GAP_DP, 56))
        }

        val displays = getSystemService(android.hardware.display.DisplayManager::class.java)?.displays.orEmpty()
            .filter { it.displayId != android.view.Display.DEFAULT_DISPLAY }
        val selected = GwmMode.selectedClusterDisplayId(this)
        val ids = (displays.map { it.displayId } + selected).filter { it > android.view.Display.DEFAULT_DISPLAY }.distinct()
        if (ids.isEmpty()) {
            card.addView(label(getString(R.string.settings_gwm_no_displays), 14, WARNING))
        } else {
            val options = ids.map { id ->
                displays.firstOrNull { it.displayId == id }?.let { display ->
                    val size = ClusterMapPresentation.sizeOf(display)
                    "$id · ${display.name} · ${size.x}×${size.y}"
                } ?: getString(R.string.settings_gwm_display_missing, id)
            }
            choice(card, getString(R.string.settings_gwm_cluster_display), options, ids.indexOf(selected).coerceAtLeast(0)) { index ->
                AirPlayPersistence.saveGwmClusterDisplayId(this, ids[index])
                render()
            }
            card.addView(label(getString(R.string.settings_gwm_cluster_display_description), 14, MUTED))
        }

        val liveOn = AirPlayPersistence.loadGwmClusterOverlayEnabled(this) && AirPlayPersistence.loadClusterMapEnabled(this)
        reconnectingToggle(card, getString(R.string.settings_gwm_live_output),
            getString(R.string.settings_gwm_live_output_description), liveOn) { on ->
            AirPlayPersistence.saveGwmClusterOverlayEnabled(this, on)
            // The GWM route rides on the dashboard-map stream, so turning it on turns that on too.
            if (on) AirPlayPersistence.saveClusterMapEnabled(this, true)
            if (on && !Settings.canDrawOverlays(this)) openOverlayPermission()
            markReconnectNeeded()
            render()
        }
        reconnectingToggle(card, getString(R.string.settings_gwm_style),
            getString(R.string.settings_gwm_style_description), AirPlayPersistence.loadGwmClusterStyle(this)) { on ->
            AirPlayPersistence.saveGwmClusterStyle(this, on)
            markReconnectNeeded()
            render()
        }
        if (AirPlayPersistence.loadGwmClusterStyle(this)) {
            choice(card, getString(R.string.settings_gwm_card_position), listOf(
                getString(R.string.settings_gwm_card_top_centre),
                getString(R.string.settings_gwm_card_top_left),
            ), AirPlayPersistence.loadGwmCardAnchor(this), reconnects = false) { index ->
                AirPlayPersistence.saveGwmCardAnchor(this, index)
            }
            toggle(card, getString(R.string.settings_gwm_music_card), getString(R.string.settings_gwm_music_card_description),
                AirPlayPersistence.loadGwmMusicCard(this)) { AirPlayPersistence.saveGwmMusicCard(this, it) }
            toggle(card, getString(R.string.settings_di_connect_aa_nav_card), getString(R.string.settings_di_connect_aa_nav_card_description),
                AirPlayPersistence.loadAndroidAutoNavCard(this)) { AirPlayPersistence.saveAndroidAutoNavCard(this, it) }
        }
        toggle(card, getString(R.string.settings_gwm_hud), getString(R.string.settings_gwm_hud_description),
            AirPlayPersistence.loadGwmHudEnabled(this)) { on ->
            AirPlayPersistence.saveGwmHudEnabled(this, on)
            if (on && !Settings.canDrawOverlays(this)) openOverlayPermission()
            render()
        }
        if (AirPlayPersistence.loadGwmHudEnabled(this)) {
            val hudSelected = AirPlayPersistence.loadGwmHudDisplayId(this)
            val hudIds = (displays.map { it.displayId } + hudSelected)
                .filter { it > android.view.Display.DEFAULT_DISPLAY }.distinct().sorted()
            val hudOptions = hudIds.map { id ->
                displays.firstOrNull { it.displayId == id }?.let { display ->
                    val size = ClusterMapPresentation.sizeOf(display)
                    "$id · ${display.name} · ${size.x}×${size.y}"
                } ?: getString(R.string.settings_gwm_display_missing, id)
            }
            choice(card, getString(R.string.settings_gwm_hud_display), hudOptions,
                hudIds.indexOf(hudSelected).coerceAtLeast(0), reconnects = false) { index ->
                AirPlayPersistence.saveGwmHudDisplayId(this, hudIds[index])
                render()
            }
            choice(card, getString(R.string.settings_gwm_hud_position), listOf(
                getString(R.string.settings_gwm_hud_left),
                getString(R.string.settings_gwm_hud_centre),
                getString(R.string.settings_gwm_hud_right),
            ), AirPlayPersistence.loadGwmHudAnchor(this), reconnects = false) { index ->
                AirPlayPersistence.saveGwmHudAnchor(this, index)
            }
            card.addView(button(getString(R.string.settings_gwm_hud_test), false) {
                testGwmHud(hudSelected)
            }, matchButton(10, 56))
        }
        val overlayAllowed = Settings.canDrawOverlays(this)
        card.addView(label(getString(
            if (overlayAllowed) R.string.settings_gwm_overlay_granted else R.string.settings_gwm_overlay_missing),
            14, if (overlayAllowed) MUTED else WARNING))
        if (!overlayAllowed) {
            card.addView(button(getString(R.string.settings_gwm_overlay_allow), false) { openOverlayPermission() }, matchButton(10, 56))
        }
        if (AdbClusterRouter.enabled(this)) {
            card.addView(label(getString(R.string.settings_gwm_adb_route_conflict), 14, WARNING))
        }

        card.addView(button(getString(R.string.settings_gwm_scan_displays), false) {
            gwmScanResult = buildString {
                append(org.dplay.gwm.GwmDisplayAdapter(this@DiPlayActivity).dump())
                append(ClusterMapPresentation.diagnosticReport(this@DiPlayActivity))
                append('\n')
                append(GwmVehicleData.describe(this@DiPlayActivity))
            }.trim()
            render()
            val app = applicationContext
            Thread({
                val probe = HotspotBandProbe.run(app)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    gwmScanResult = listOfNotNull(gwmScanResult, probe).joinToString("\n\n")
                    render()
                }
            }, "hotspot-band-probe").start()
        }, matchButton(10, 56))
        gwmScanResult?.let { card.addView(label(it, 13, MUTED).apply { setTextIsSelectable(true) }) }
        card.addView(label(getString(R.string.settings_gwm_climate_test), 16, TEXT, true))
        card.addView(label(getString(R.string.settings_gwm_climate_test_description), 14, MUTED))
        card.addView(row().apply {
            fun climate(text: String, action: (android.content.Context) -> String) = button(text, false) {
                val app = applicationContext
                Thread({
                    val result = action(app)
                    runOnUiThread { if (!isFinishing && !isDestroyed) { gwmScanResult = result; render() } }
                }, "climate-test").start()
            }
            addView(climate("−1 °C") { ClimateTest.temperatureStep(it, -1) }, LinearLayout.LayoutParams(0, dp(56), 1f))
            addView(View(this@DiPlayActivity), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
            addView(climate("+1 °C") { ClimateTest.temperatureStep(it, 1) }, LinearLayout.LayoutParams(0, dp(56), 1f))
            addView(View(this@DiPlayActivity), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
            addView(climate(getString(R.string.settings_gwm_climate_ac)) { ClimateTest.toggleAc(it) }, LinearLayout.LayoutParams(0, dp(56), 1f))
            addView(View(this@DiPlayActivity), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
            addView(climate(getString(R.string.settings_gwm_climate_seat_vent)) { ClimateTest.stepDriverVentilation(it) }, LinearLayout.LayoutParams(0, dp(56), 1f))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(CONTROL_GAP_DP) })

        if (ids.isNotEmpty()) {
            card.addView(button(getString(R.string.settings_gwm_launch_test), false) { launchGwmDisplayTest(selected) }, matchButton(10, 56))
        }

        val probing = gwmSteeringObserver != null
        card.addView(button(getString(
            if (probing) R.string.settings_gwm_stop_steering_probe else R.string.settings_gwm_start_steering_probe), false) {
            if (gwmSteeringObserver != null) stopGwmSteeringProbe() else startGwmSteeringProbe()
            render()
        }, matchButton(10, 56))
        gwmSteeringLabel = label(gwmSteeringText(), 13, MUTED).also { card.addView(it) }
    }

    /** Shows a sample arrow on the HUD for ten seconds, so the display and permission can be checked parked. */
    private fun testGwmHud(displayId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            toast(getString(R.string.settings_gwm_hud_test_failed, "Android 8.0+"))
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            openOverlayPermission()
            return
        }
        val overlay = GwmHudOverlay(applicationContext)
        runCatching {
            overlay.show(displayId, GwmHeadUpView.Anchor.entries[AirPlayPersistence.loadGwmHudAnchor(this)])
            overlay.view?.setGuidance(com.shilapi.xcertplay.hud.ClusterTurnGuidance(
                icon = 3, roundaboutExit = 0, distanceMeters = 300, road = "Test St",
                arrivalEpochSeconds = System.currentTimeMillis() / 1000L + 600L,
            ))
        }.onSuccess {
            toast(getString(R.string.settings_gwm_hud_test_shown, displayId))
            handler.postDelayed({ overlay.hide() }, 10_000L)
        }.onFailure {
            overlay.hide()
            toast(getString(R.string.settings_gwm_hud_test_failed, "${it.javaClass.simpleName}: ${it.message}"))
        }
    }

    private fun gwmSteeringText(): String =
        if (gwmSteeringEvents.isEmpty()) getString(R.string.settings_gwm_steering_idle) else gwmSteeringEvents.joinToString("\n")

    private fun startGwmSteeringProbe() {
        if (gwmSteeringObserver != null) return
        gwmSteeringEvents.clear()
        gwmSteeringObserver = org.dplay.gwm.GwmSteeringKeyObserver { observation ->
            runOnUiThread {
                if (gwmSteeringObserver == null) return@runOnUiThread
                gwmSteeringEvents.addFirst(observation.toString())
                while (gwmSteeringEvents.size > 8) gwmSteeringEvents.removeLast()
                gwmSteeringLabel?.text = gwmSteeringText()
            }
        }.also { it.start() }
    }

    private fun stopGwmSteeringProbe() {
        gwmSteeringObserver?.stop()
        gwmSteeringObserver = null
    }

    private fun launchGwmDisplayTest(displayId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            toast(getString(R.string.settings_gwm_test_failed, displayId, "Android 8.0+"))
            return
        }
        val options = android.app.ActivityOptions.makeBasic().setLaunchDisplayId(displayId)
        val intent = Intent(this, GwmDisplayTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        runCatching { startActivity(intent, options.toBundle()) }.onFailure {
            toast(getString(R.string.settings_gwm_test_failed, displayId, it.javaClass.simpleName))
        }
    }

    private fun openOverlayPermission() {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        if (runCatching { startActivity(intent) }.isFailure) {
            android.widget.Toast.makeText(this, R.string.center_map_no_permission_screen, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    override fun onStart() {
        super.onStart()
        // Results from the image picker and crop screens arrive before onResume.
        enforceInterfaceSize()
        CenterMapOverlay.onDiPlayScreenShown()
        LauncherBubble.attach(this)
        LauncherBubble.onAppScreenShown()
    }

    override fun onStop() {
        cancelUsbPermissionSetup()
        clusterSafeAreaDialog?.dismiss()
        startupHotspotCancelled = true
        super.onStop()
        if (!isFinishing && !isChangingConfigurations) {
            CenterMapOverlay.scheduleShow()
            LauncherBubble.scheduleShow()
        }
    }

    override fun onResume() {
        super.onResume()
        WheelKeyService.restoreIfNeeded(this)
        applyFullscreenMode()
        // Returning from another activity can bring the head unit's own density back.
        if (enforceInterfaceSize()) render()
        if (Build.VERSION.SDK_INT < 33 && AppLocale.preference(this) != languagePreferenceAtCreate) {
            recreate()
            return
        }
        handler.removeCallbacks(tick); handler.post(tick)
        // Back with the hotspot access now allowed: the start-up attempt that lacked it runs again.
        if (hotspotStartupResult == CarHotspotTethering.Result.PERMISSION_REQUIRED && CarHotspotTethering.permitted(this)) {
            hotspotStartupResult = null
            startupHotspotCancelled = false
            startCarHotspotOnLaunch()
        }
        // The background check runs two minutes after opening, usually while CarPlay is in front: what it
        // found shows when DiPlay comes back, not only after the activity is created again.
        availableUpdate = UpdateAvailability.available(this, version())
        // Back from the car settings: refresh the car hotspot reminder on the home page.
        if (!initialLaunch && !adbSwitchChangePending && !pausedForAdbSwitchChange &&
            (page == "home" || page == "settings" || page == "connection" || page == "setup")) render()
        startAppearanceUpdates()
        pausedForAdbSwitchChange = false
        if (initialLaunch) {
            initialLaunch = false
            startCarHotspotOnLaunch()
            val carPlayFirst = com.andrerinas.openheadunit.DiConnectAndroidAuto.opensWithCarPlay(this)
            if ((setupError == null || !carPlayFirst) && !CarPlayBackgroundSession.hasSession() &&
                DiPlayPreferences.autoConnect(this) && intent.getStringExtra("page") == null && page != "setup") {
                handler.post {
                    if (carPlayFirst) connect(DiPlayPreferences.autoConnectWireless(this))
                    else connectAndroidAuto(choosePhoneIfNeeded = false)
                }
            }
        }
    }
    override fun onPause() {
        appearanceUpdatesResumed = false
        appearanceObserverRemoval?.invoke()
        appearanceObserverRemoval = null
        handler.removeCallbacks(appearancePoll)
        cancelKeyLearning()
        pausedForAdbSwitchChange = adbSwitchChangePending
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        stopGwmSteeringProbe()
        settingsSearchPopup?.dismiss()
        appearanceObserverRemoval?.invoke()
        appearanceObserverRemoval = null
        handler.removeCallbacks(appearancePoll)
        hotspotJoinControls?.close()
        cancelUsbPermissionSetup()
        cancelKeyLearning()
        stopBackupServer()
        handler.removeCallbacks(automaticVehicleValidation)
        adbCheckGeneration++
        synchronized(vehicleOperationLock) {
            vehicleProbeGeneration++
            vehicleValidationGeneration++
        }
        adbCheckInProgress = false
        vehicleProbeAuthorizationInProgress = false
        vehicleProbeInProgress = false
        automaticVehicleValidationInProgress = false
        super.onDestroy()
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        applyFullscreenMode()
        if (updateInterfaceSize(newConfig)) return
        render()
    }

    private val isCompactLayout: Boolean
        // Window size only: a multi-window task can fill the whole screen, and in multi-window the
        // configuration already reports the window's own size.
        get() = resources.configuration.screenWidthDp < 550 ||
            resources.configuration.screenHeightDp < 450

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyFullscreenMode()
        // Some head units put their own density back without any other callback.
        if (hasFocus && enforceInterfaceSize()) render()
    }

    private fun applyFullscreenMode() {
        val multiWindow = Build.VERSION.SDK_INT >= 24 && isInMultiWindowMode
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = palette.systemBarIconsAreDark
            isAppearanceLightNavigationBars = palette.systemBarIconsAreDark
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (AirPlayPersistence.loadHideTopBar(this@DiPlayActivity) && !multiWindow) {
                hide(WindowInsetsCompat.Type.statusBars())
            } else {
                show(WindowInsetsCompat.Type.statusBars())
            }
            if (AirPlayPersistence.loadHideBottomBar(this@DiPlayActivity) && !multiWindow) {
                hide(WindowInsetsCompat.Type.navigationBars())
            } else {
                show(WindowInsetsCompat.Type.navigationBars())
            }
        }
        ViewCompat.requestApplyInsets(window.decorView)
    }

    private val isNaturallyExpandedSettingsLayout: Boolean
        get() = resources.configuration.let {
            SettingsLayoutPolicy.isExpanded(it.screenWidthDp, it.screenHeightDp, it.fontScale)
        }

    private val isExpandedSettingsLayout: Boolean
        get() = SettingsLayoutPreferences.isActive(this) || isNaturallyExpandedSettingsLayout

    private data class FocusSnapshot(
        val tag: Any?,
        val contentDescription: String?,
        val label: String?,
    )

    private fun focusLabel(view: View): String? = when (view) {
        is TextView -> view.text?.toString()
        is ViewGroup -> descendants(view).filterIsInstance<TextView>()
            .firstOrNull { it.text.isNotEmpty() }?.text?.toString()
        else -> null
    }

    private fun render() = render(appearanceOnly = false)

    private fun render(appearanceOnly: Boolean, preferredFocusTag: Any? = null, revealThemeId: String? = null) {
        enforceInterfaceSize()
        refreshAppearance()
        applyWindowAppearance()
        // A pending assignment belongs to the widgets being replaced, never to another page.
        if (!appearanceOnly) cancelKeyLearning()
        // The backup server lives only while its page is shown, however the driver left it.
        if (page != "backup" && backupServer != null) stopBackupServer()
        val focusSnapshot = if (appearanceOnly) {
            currentFocus?.let { focused ->
                FocusSnapshot(
                    tag = preferredFocusTag ?: focused.tag,
                    contentDescription = focused.contentDescription?.toString(),
                    label = focusLabel(focused),
                )
            } ?: preferredFocusTag?.let { FocusSnapshot(it, null, null) }
        } else null
        // A restore still waiting for layout keeps its target: the old page was never laid out.
        val sameDestination = renderedPage == page &&
            (page != "settings" || renderedSettingsCategory == settingsCategory)
        val previousScrollY = (pendingScrollY ?: rootScroll?.scrollY)?.takeIf { sameDestination && revealThemeId == null }
        // The rail is one destination even when its selected category changes.
        val keepRailPosition = renderedPage == "settings" && page == "settings"
        val previousRailScrollY = (pendingRailScrollY ?: settingsRailScroll?.scrollY)
            ?.takeIf { keepRailPosition }
        val restoreRailFocus = keepRailPosition &&
            (pendingRailFocus || settingsRailScroll?.hasFocus() == true)
        settingsRailScroll = null
        // The results hang off the old header; the new header reopens them if the search continues.
        settingsSearchPopup?.dismiss()
        settingsSearchPopup = null
        settingsSearchRestoreFocus = settingsSearchRestoreFocus ||
            (settingsSearchExpanded && settingsSearchBox?.hasFocus() == true)
        settingsSearchBox = null
        if (page != "settings") clearSettingsSearchState()
        status = null; connectButton = null; androidAutoButton = null; disconnectButton = null; lastRunning = null; carButtonCard = null
        reconnectBar = null
        readinessCard = null
        exportButton = null
        bydAdbControls = null
        adbSwitches.clear()
        adbStatus = null
        val compact = isCompactLayout && when (page) {
            "settings" -> !SettingsLayoutPreferences.isActive(this)
            else -> true
        }
        showConnectionDetails = null
        if (!editorialStart) connectionDetails = false
        val scroll = object : ScrollView(this) {
            override fun onMeasure(w: Int, h: Int) {
                // The shell already deducted the safe insets and measured navigation.
                if (editorialStart) startViewportHeight = MeasureSpec.getSize(h)
                super.onMeasure(w, h)
            }
        }.apply {
            when (page) {
                "settings" -> background = cockpitBackdrop()
                "themes" -> Unit // The gallery draws its own canvas.
                "home" -> setBackgroundColor(galleryBase())
                else -> setBackgroundColor(BG)
            }
            isFillViewport = true
            clipToPadding = false
        }
        rootScroll = scroll
        val content = column()
        scroll.addView(content)
        val header by lazy { if (page == "settings") settingsHeader(compact) else standardHeader(compact) }
        val pageBody: View = if (page == "settings" && isExpandedSettingsLayout) {
            content.setPadding(0, 0, 0, dp(32))
            settingsCategoryContent(content)
            expandedSettingsShell(header, scroll)
        } else {
            if (editorialStart) content.setPadding(dp(24), dp(4), dp(24), 0)
            else if (compact) content.setPadding(dp(12), dp(10), dp(12), dp(12))
            else content.setPadding(dp(32), dp(24), dp(32), dp(32))
            if (page != "themes") {
                content.addView(header)
                if (page == "home" && !editorialStart) {
                    content.addView(View(this).apply { setBackgroundColor(BORDER) },
                        LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(8) })
                }
                content.addView(space(when {
                    editorialStart -> 2
                    page == "home" -> 10
                    compact && (page == "settings" || page == "home") -> SETTINGS_BLOCK_GAP_DP
                    compact -> 8
                    else -> 24
                }))
            }
            if (page == "settings") content.addView(reconnectBar(), LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(SETTINGS_BLOCK_GAP_DP)
            })
            when (page) {
                "connection" -> connectionSetup(content)
                "setup" -> setupGuide(content)
                "themes" -> themes(content, revealThemeId)
                "settings" -> settingsCategoryContent(content)
                "backup" -> backup(content)
                else -> home(content)
            }
            if (page == "themes") FrameLayout(this).apply {
                // Editorial gallery: keep the application shell separate from live cluster artwork.
                setBackgroundColor(galleryBase())
                content.background = editorialGalleryBackdrop()
                content.layoutDirection = resources.configuration.layoutDirection
                addView(scroll, FrameLayout.LayoutParams(-1, -1))
            } else if (editorialStart) column().apply {
                setBackgroundColor(galleryBase())
                layoutDirection = resources.configuration.layoutDirection
                addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
                addView(View(context).apply { setBackgroundColor(BORDER) }, LinearLayout.LayoutParams(-1, dp(1)))
                addView(editorialNavigation(R.string.connect) { destination ->
                    when (destination) {
                        R.string.car_home -> startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                        R.string.connect -> showConnectionDetails?.invoke(false)
                        R.string.di_connect_themes -> { page = "themes"; render() }
                        R.string.settings -> { page = "settings"; render() }
                    }
                })
            } else scroll
        }
        val root = if (page == "settings") settingsWithNavigation(pageBody) else pageBody
        // Keep the background full screen, but all controls inside the camera and
        // visible system/keyboard bounds. Insets are physical pixels, not scaled dp.
        val baseLeft = root.paddingLeft
        val baseTop = root.paddingTop
        val baseRight = root.paddingRight
        val baseBottom = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(baseLeft + safe.left, baseTop + safe.top,
                baseRight + safe.right, baseBottom + safe.bottom)
            insets
        }
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        renderedPage = page
        renderedSettingsCategory = settingsCategory.takeIf { page == "settings" }
        refreshStatus()
        focusSnapshot?.let { snapshot ->
            root.doOnLayout {
                descendants(root).firstOrNull { candidate ->
                    candidate.isFocusable && when {
                        snapshot.tag != null -> candidate.tag == snapshot.tag
                        snapshot.contentDescription != null ->
                            candidate.contentDescription?.toString() == snapshot.contentDescription
                        snapshot.label != null -> focusLabel(candidate) == snapshot.label
                        else -> false
                    }
                }?.requestFocus()
            }
        }
        pendingScrollY = previousScrollY
        // A stopped window still dispatches pre-draw but skips layout, so wait for a real layout;
        // the listener stays on this view and goes away with it.
        previousScrollY?.let { y ->
            // Settings restores header focus in the outer shell. Restore the viewport
            // afterwards, so focus cannot pull a repainted compact page back to its top.
            val restoreAfter = if (page == "settings") root else scroll
            restoreAfter.doOnLayout {
                if (rootScroll === scroll) {
                    scroll.scrollTo(0, y)
                    pendingScrollY = null
                }
            }
        }
        val rail = settingsRailScroll
        pendingRailScrollY = previousRailScrollY.takeIf { rail != null }
        pendingRailFocus = restoreRailFocus && rail != null
        rail?.doOnLayout {
            if (settingsRailScroll !== rail) return@doOnLayout
            previousRailScrollY?.let { rail.scrollTo(0, it) }
            val destinations = (rail.getChildAt(0) as ViewGroup).getChildAt(0) as ViewGroup
            val selected = (0 until destinations.childCount)
                .map(destinations::getChildAt).firstOrNull { it.isSelected }
            if (selected != null) {
                if (restoreRailFocus) selected.requestFocus()
                selected.requestRectangleOnScreen(android.graphics.Rect(0, 0, selected.width, selected.height), true)
            }
            pendingRailScrollY = null
            pendingRailFocus = false
        }
    }

    private fun standardHeader(compact: Boolean): LinearLayout = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        val logoSize = dp(if (compact) 30 else 36)
        addView(ImageView(this@DiPlayActivity).apply {
            setImageResource(R.drawable.ic_di_connect_badge)
            contentDescription = getString(R.string.diplay)
        }, LinearLayout.LayoutParams(logoSize, logoSize))
        addView(label(getString(R.string.diplay), if (compact) 20 else 26, TEXT, true,
            centreGlyphs = resources.configuration.locales[0].language != "zh").apply {
            setPadding(if (compact) dp(8) else dp(12), 0, 0, 0)
            // In compact headers the app icon carries the identity; reserve the flexible gap.
            if (compact) visibility = View.INVISIBLE
            if (editorialStart && resources.configuration.screenWidthDp < 850 * resources.configuration.fontScale) {
                visibility = View.GONE
            }
        }, if (editorialStart) LinearLayout.LayoutParams(-2, -2)
            else LinearLayout.LayoutParams(0, if (compact) dp(44) else dp(52), 1f))
        addView(appearanceButton(), LinearLayout.LayoutParams(dp(if (compact) 44 else 52), dp(if (compact) 44 else 52)).apply {
            marginEnd = dp(if (compact) 8 else 12)
        })
        if (editorialStart) return@apply
        addView(headerButton(if (page == "home") getString(R.string.car_home) else getString(R.string.back),
            if (page == "home") R.drawable.ic_dp_car else R.drawable.ic_dp_back, compact) {
            if (page == "home") startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
            else navigateBack()
        }, LinearLayout.LayoutParams(-2, if (compact) dp(44) else dp(52)))
    }

    private fun navigateBack() {
        // Back closes an open search first, like a system search bar.
        if (page == "settings" && settingsSearchExpanded) {
            closeSettingsSearch()
            return
        }
        val returnCategory = connectionSettingsReturnCategory
        when {
            page == "backup" -> {
                stopBackupServer()
                page = "settings"
                settingsCategory = backupOpenedFrom
            }
            page == "setup" && setupStep > SetupGuide.STEP_CAR -> setupStep--
            page == "setup" -> {
                closeSetupGuide()
                return
            }
            page == "connection" && returnCategory != null -> {
                page = "settings"
                settingsCategory = returnCategory
                connectionSettingsReturnCategory = null
            }
            page == "settings" && !isExpandedSettingsLayout && settingsCategory != SettingsCategory.OVERVIEW -> {
                settingsCategory = SettingsCategory.OVERVIEW
            }
            else -> {
                page = "home"
                connectionSettingsReturnCategory = null
            }
        }
        render()
    }

    private fun openConnectionSetupFromSettings() {
        connectionSettingsReturnCategory = settingsCategory
        page = "connection"
        render()
    }

    private fun settingsWithNavigation(body: View) = column().apply {
        layoutDirection = resources.configuration.layoutDirection
        background = body.background
        body.background = null
        addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(View(context).apply { setBackgroundColor(BORDER) }, LinearLayout.LayoutParams(-1, dp(1)))
        val iconsOnly = resources.configuration.let { it.screenWidthDp < 700 * it.fontScale }
        addView(editorialNavigation(R.string.settings, iconsOnly) { destination ->
            if (destination != R.string.settings) {
                setSearchKeyboard(settingsSearchBox, false)
                when (destination) {
                    R.string.car_home -> startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                    R.string.connect -> { page = "home"; render() }
                    R.string.di_connect_themes -> { page = "themes"; render() }
                }
            }
        }.apply {
            tag = "settings-navigation"
            setBackgroundColor(galleryBase())
        })
    }

    private fun settingsHeader(compact: Boolean): LinearLayout = row().run {
        val controlHeight = dp(if (compact) 44 else 52)
        val iconOnlySearch = compact || resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        gravity = Gravity.CENTER_VERTICAL
        addView(headerButton(getString(R.string.back), R.drawable.ic_dp_back, compact, ::navigateBack),
            LinearLayout.LayoutParams(-2, if (compact) dp(44) else dp(52)))
        val headline = when {
            compact || settingsSearchExpanded -> 20
            resources.configuration.screenWidthDp >= 1400 -> 34
            isExpandedSettingsLayout -> 26
            else -> 28
        }
        val separateTitle = compact && !settingsSearchExpanded && resources.configuration.let {
            it.screenWidthDp < 360 * it.fontScale
        }
        val settingsTitle = label(getString(R.string.settings), headline, TEXT, true).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            setAllCaps(true)
            includeFontPadding = false
            letterSpacing = -.035f
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
            setPadding(dp(12), 0, dp(12), 0)
            maxLines = if (compact && !settingsSearchExpanded) 3 else 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        // Reserve the action buttons first; only the title may shrink in a narrow header.
        if (separateTitle) addView(space(1), LinearLayout.LayoutParams(0, 1, 1f))
        else addView(settingsTitle, LinearLayout.LayoutParams(
            if (settingsSearchExpanded) -2 else 0, -2,
            if (settingsSearchExpanded) 0f else 1f,
        ))
        val searchGap = dp(if (compact) SETTINGS_HEADER_COMPACT_GAP_DP else SETTINGS_HEADER_GAP_DP)
        if (settingsSearchExpanded) {
            val searchField = settingsSearchField(compact)
            addView(searchField, LinearLayout.LayoutParams(0, controlHeight, 1f).apply {
                marginEnd = searchGap
            })
            searchField.doOnLayout {
                // Give a squeezed editor the title's space, using the current locale and font scale.
                val hintWidth = searchField.paint.measureText(searchField.hint.toString())
                val requiredWidth = hintWidth + searchField.compoundPaddingLeft + searchField.compoundPaddingRight
                if (searchField.width < requiredWidth) {
                    settingsTitle.visibility = View.GONE
                    searchField.layoutParams = (searchField.layoutParams as LinearLayout.LayoutParams).apply {
                        marginStart = searchGap
                    }
                }
            }
        } else {
            val openSearch = {
                // Indexing rebuilds the settings widgets. Do it before focusing an editor,
                // so the first keystroke never replaces the IME's input connection.
                settingsSearchIndex = buildSettingsSearchIndex()
                settingsSearchExpanded = true
                settingsSearchRestoreFocus = true
                render()
            }
            val searchButton = if (iconOnlySearch) {
                iconButton(R.drawable.ic_dp_search, getString(R.string.settings_search), openSearch).apply {
                    imageTintList = ColorStateList.valueOf(TEXT)
                }
            } else {
                headerButton(getString(R.string.settings_search_hint), R.drawable.ic_dp_search, compact, openSearch)
            }.apply {
                tag = SETTINGS_SEARCH_BUTTON_TAG
                contentDescription = getString(R.string.settings_search)
            }
            addView(searchButton, LinearLayout.LayoutParams(if (iconOnlySearch) controlHeight else -2, controlHeight).apply {
                marginEnd = searchGap
            })
        }
        addView(appearanceButton(), LinearLayout.LayoutParams(controlHeight, controlHeight))
        if (separateTitle) {
            val tools = this
            column().apply {
                addView(tools)
                settingsTitle.setPadding(0, dp(8), 0, 0)
                addView(settingsTitle, LinearLayout.LayoutParams(-1, -2))
            }
        } else this
    }

    private fun appearanceButton(): ImageButton = iconButton(
        icon = if (appNight) R.drawable.ic_dp_night else R.drawable.ic_dp_day,
        description = getString(if (appNight) R.string.settings_switch_to_light_appearance
            else R.string.settings_switch_to_dark_appearance),
    ) {
        AirPlayPersistence.saveAppAppearance(
            this,
            if (appNight) AppAppearance.LIGHT else AppAppearance.DARK,
        )
        rememberLaunchAppearance()
        requestAppearanceRender(focusAppearanceButton = true)
    }.apply {
        tag = APPEARANCE_BUTTON_TAG
    }

    /** Di-Connect's main action: CarPlay stops first, then Android Auto connects by cable or wirelessly. */
    private fun connectAndroidAuto(choosePhoneIfNeeded: Boolean = true) {
        CarPlayBackgroundSession.stop {
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                when (com.andrerinas.openheadunit.DiConnectAndroidAuto.connect(this)) {
                    com.andrerinas.openheadunit.DiConnectAndroidAuto.Route.NEEDS_PHONE -> { if (choosePhoneIfNeeded) chooseAndroidAutoPhone(connectAfter = true) }
                    com.andrerinas.openheadunit.DiConnectAndroidAuto.Route.OPENED -> { }
                    else -> { status?.text = getString(R.string.di_connect_aa_connecting) }
                }
            }
        }
    }

    /** The paired Android phone for wireless Android Auto, in the same dialog style as the iPhone choice. */
    private fun chooseAndroidAutoPhone(connectAfter: Boolean) {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            androidAutoBluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT); return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: BluetoothAdapter.getDefaultAdapter()
        val devices = runCatching { adapter?.takeIf { it.isEnabled }?.bondedDevices?.sortedBy { it.name ?: "" } }.getOrNull().orEmpty()
        if (devices.isEmpty()) {
            appDialogBuilder().setTitle(getString(R.string.di_connect_choose_android_phone))
                .setMessage(getString(R.string.di_connect_pair_android_phone))
                .setPositiveButton(getString(R.string.open_bluetooth)) { _, _ -> openBluetoothSettings() }
                .setNegativeButton(getString(R.string.got_it), null).show(); return
        }
        appDialogBuilder().setTitle(getString(R.string.di_connect_choose_android_phone))
            .setItems(devices.map { device ->
                val name = device.name ?: getString(R.string.paired_device)
                if (devices.count { it.name == device.name } > 1) "$name · ${device.address.takeLast(5)}" else name
            }.toTypedArray()) { _, index ->
                val device = devices[index]
                com.andrerinas.openheadunit.DiConnectAndroidAuto.savePhone(this, device.address, device.name ?: getString(R.string.paired_device))
                render()
                if (connectAfter) connectAndroidAuto(choosePhoneIfNeeded = false)
            }.setNeutralButton(getString(R.string.pair_another)) { _, _ -> openBluetoothSettings() }
            .setNegativeButton(getString(R.string.cancel), null).show()
    }

    private fun diConnectEntryEnabled(): Boolean = runCatching {
        packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            .metaData?.getBoolean("di_connect_entry_point", false) == true
    }.getOrDefault(false)

    /**
     * The full-size Home from the October 2026 concept, laid out for the landscape head unit: the
     * car with the connection status over it, three tiles (Android Auto, CarPlay, Vehicle) under
     * it, and the phone, automatic connection and the other actions in a glass panel beside it.
     * Every control keeps the action, text and field it had on the previous Home, so status
     * updates, tests and saved settings work unchanged; compact windows keep the previous Home.
     */
    // ---- Climate Control page (Nov 2026) ---------------------------------------------------------
    // Live controls read from and written to the car's gwm_adapter service, as the climate strip
    // does. The page shows only the controls the car answers for, so a key this car lacks never
    // appears. Keys beyond the strip's come from a GWM voice-control app that drives the H7.
    private val climateAuto = "car.hvac.auto_enable"
    private val climateMaxAc = "car.hvac.acmax_enable"
    private val climateFrontDemist = "car.hvac.front_defrost_enable"
    private val climateRearDemist = "car.hvac.rear_defrost_enable"
    private val climateSync = "car.hvac.sync_enable"
    private val climateEco = "car.hvac.eco_enable"
    private val climateIoniser = "car.hvac.anion_enable"
    private val climateKeys get() = arrayOf(
        com.andrerinas.openheadunit.gwm.GwmClimateBar.DRIVER_TEMP, com.andrerinas.openheadunit.gwm.GwmClimateBar.PASS_TEMP,
        com.andrerinas.openheadunit.gwm.GwmClimateBar.DRIVER_VENT, com.andrerinas.openheadunit.gwm.GwmClimateBar.PASS_VENT,
        com.andrerinas.openheadunit.gwm.GwmClimateBar.FAN, com.andrerinas.openheadunit.gwm.GwmClimateBar.AC,
        climateAuto, climateMaxAc, climateFrontDemist, climateRearDemist, climateSync, climateEco, climateIoniser)
    private var climateValues: Map<String, Float>? = null
    private var climateReading = false
    private var climateReadAt = 0L

    private fun climatePageShown() = page == "settings" && settingsCategory == SettingsCategory.CLIMATE && !isFinishing && !isDestroyed

    private fun readClimate(delayMs: Long = 0) {
        if (climateReading) return
        climateReading = true
        val app = applicationContext
        Thread({
            if (delayMs > 0) runCatching { Thread.sleep(delayMs) }
            val values = com.andrerinas.openheadunit.gwm.GwmClimateBar.readKeys(app, climateKeys)
            runOnUiThread {
                climateReading = false
                climateReadAt = android.os.SystemClock.elapsedRealtime()
                val changed = values != climateValues
                climateValues = values
                if (changed && climatePageShown()) render()
            }
        }, "climate-page-read").start()
    }

    /** Shows the new value at once, sends it, and reads the car back a moment later. */
    private fun writeClimate(vararg changes: Pair<String, Float>) {
        val current = climateValues ?: return
        climateValues = current + changes
        render()
        Thread({
            changes.forEach { (key, value) ->
                val wire = if (value % 1f == 0f) value.toInt().toString() else String.format(Locale.US, "%.1f", value)
                com.andrerinas.openheadunit.gwm.GwmClimateBar.write(key, wire)
            }
            runOnUiThread { readClimate(delayMs = 1200) }
        }, "climate-page-write").start()
    }

    private fun climateLive(card: LinearLayout) {
        if (!GwmMode.active(this)) {
            card.addView(label(getString(R.string.settings_climate_unavailable), 15, MUTED))
            return
        }
        val values = climateValues
        if (values == null) {
            card.addView(label(getString(R.string.settings_climate_reading), 15, MUTED))
            readClimate()
            return
        }
        if (values.isEmpty()) {
            card.addView(label(getString(R.string.settings_climate_unavailable), 15, MUTED))
            card.addView(button(getString(R.string.settings_climate_retry), false) { climateValues = null; render() }, matchButton(CONTROL_GAP_DP, 52))
            return
        }
        // Re-read when the page is shown again, so changes made on the car's own buttons show up.
        if (android.os.SystemClock.elapsedRealtime() - climateReadAt > 4000) readClimate()
        card.addView(label(getString(R.string.settings_climate_live_description), 14, MUTED).apply { setPadding(0, 0, 0, dp(12)) })
        val bar = com.andrerinas.openheadunit.gwm.GwmClimateBar
        val syncOn = values[climateSync]?.toInt() == 1

        // Temperatures: passenger on the left and driver on the right, as the seats sit in a
        // right-hand-drive car and on the climate strip.
        card.addView(row().apply {
            isBaselineAligned = false
            listOf(bar.PASS_TEMP to R.string.settings_climate_passenger, bar.DRIVER_TEMP to R.string.settings_climate_driver)
                .forEachIndexed { index, (key, title) ->
                    val temp = values[key] ?: return@forEachIndexed
                    if (index > 0 && childCount > 0) addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                    addView(column().apply {
                        background = rounded(BUTTON, BORDER)
                        gravity = Gravity.CENTER_HORIZONTAL
                        setPadding(dp(16), dp(14), dp(16), dp(14))
                        addView(label(getString(title), 15, MUTED, true).apply { gravity = Gravity.CENTER })
                        addView(label(String.format(Locale.US, "%.1f°C", temp), 40, TEXT, true).apply {
                            gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(10))
                        })
                        addView(row().apply {
                            fun step(text: String, delta: Float) = addView(button(text, false) {
                                val target = ((climateValues?.get(key) ?: temp) + delta).coerceIn(16f, 32f)
                                // With Sync on, the car copies the driver's temperature to the passenger itself.
                                writeClimate(key to target)
                            }, LinearLayout.LayoutParams(0, dp(60), 1f))
                            step("−", -.5f)
                            addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                            step("+", .5f)
                        })
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                }
        })

        // On/off controls the car answers for, four to a row.
        val switches = listOf(
            climateAuto to R.string.settings_climate_auto, bar.AC to R.string.settings_climate_ac,
            climateMaxAc to R.string.settings_climate_max_ac, climateSync to R.string.settings_climate_sync,
            climateFrontDemist to R.string.settings_climate_front_demist, climateRearDemist to R.string.settings_climate_rear_demist,
            climateEco to R.string.settings_climate_eco, climateIoniser to R.string.settings_climate_ioniser,
        ).filter { values.containsKey(it.first) }
        switches.chunked(4).forEach { group ->
            card.addView(row().apply {
                isBaselineAligned = false
                group.forEachIndexed { i, (key, title) ->
                    if (i > 0) addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                    val on = values[key]?.toInt() == 1
                    addView(button(getString(title), on) { writeClimate(key to if (on) 0f else 1f) }.apply {
                        contentDescription = "${getString(title)} · ${getString(if (on) R.string.di_connect_on else R.string.di_connect_off)}"
                    }, LinearLayout.LayoutParams(0, dp(64), 1f))
                }
                for (i in group.size until 4) {
                    addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                    addView(View(this@DiPlayActivity), LinearLayout.LayoutParams(0, dp(64), 1f))
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(CONTROL_GAP_DP) })
        }
        if (syncOn) card.addView(label(getString(R.string.settings_climate_sync_note), 13, MUTED).apply { setPadding(0, dp(8), 0, 0) })

        // Fan speed, 1 to 7 on the H7.
        values[bar.FAN]?.let { fan ->
            val level = fan.toInt()
            card.addView(row().apply {
                isBaselineAligned = false
                gravity = Gravity.CENTER_VERTICAL
                addView(label("${getString(R.string.settings_climate_fan)} · $level", 18, TEXT, true), LinearLayout.LayoutParams(0, -2, 1f))
                addView(button("−", false) { writeClimate(bar.FAN to (level - 1).coerceIn(1, 7).toFloat()) }, LinearLayout.LayoutParams(dp(96), dp(56)))
                addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                addView(button("+", false) { writeClimate(bar.FAN to (level + 1).coerceIn(1, 7).toFloat()) }, LinearLayout.LayoutParams(dp(96), dp(56)))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(SETTINGS_BLOCK_GAP_DP) })
            card.addView(android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 7; progress = level
                progressTintList = ColorStateList.valueOf(ACCENT)
                progressBackgroundTintList = ColorStateList.valueOf(BUTTON)
            }, LinearLayout.LayoutParams(-1, dp(10)).apply { topMargin = dp(8) })
        }

        // Seat ventilation: off, 1, 2, 3 for each front seat.
        val vents = listOf(bar.PASS_VENT to R.string.settings_climate_seat_passenger, bar.DRIVER_VENT to R.string.settings_climate_seat_driver)
            .filter { values.containsKey(it.first) }
        if (vents.isNotEmpty()) card.addView(row().apply {
            isBaselineAligned = false
            vents.forEachIndexed { i, (key, title) ->
                if (i > 0) addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                val level = values[key]?.toInt() ?: 0
                val shown = if (level <= 0) getString(R.string.settings_climate_off) else level.toString()
                addView(button("${getString(title)} · $shown", level > 0) {
                    writeClimate(key to (if (level >= 3 || level < 0) 0 else level + 1).toFloat())
                }, LinearLayout.LayoutParams(0, dp(60), 1f))
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(SETTINGS_BLOCK_GAP_DP) })
    }

    // ---- Appearance page (Nov 2026) ----------------------------------------------------------------
    private fun accentPicker(card: LinearLayout) {
        card.addView(label(getString(R.string.settings_accent), 17, TEXT, true).apply { setPadding(0, dp(14), 0, dp(4)) })
        card.addView(label(getString(R.string.settings_accent_description), 14, MUTED).apply { setPadding(0, 0, 0, dp(10)) })
        val current = DiConnectAccent.index(this)
        // Flow the swatches using the actual panel width; never squeeze the tap targets.
        card.addView(object : ViewGroup(this) {
            private val pitch = dp(48) + 2 * dp(2)
            private fun columns(width: Int) = (width / pitch).coerceAtLeast(1)

            override fun onMeasure(w: Int, h: Int) {
                val width = View.MeasureSpec.getSize(w)
                val count = columns(width)
                measureChildren(w, h)
                setMeasuredDimension(width, ((childCount + count - 1) / count) * pitch)
            }

            override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
                val count = columns(width)
                for (i in 0 until childCount) {
                    val child = getChildAt(i)
                    val start = (i % count) * pitch + dp(2)
                    val x = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) width - start - child.measuredWidth else start
                    val y = (i / count) * pitch + dp(2)
                    child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight)
                }
            }
        }.apply {
            DiConnectAccent.CHOICES.forEachIndexed { i, choice ->
                addView(View(this@DiPlayActivity).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(choice.accent)
                        setStroke(dp(if (i == current) 4 else 1), if (i == current) TEXT else BORDER)
                    }
                    isClickable = true
                    isFocusable = true
                    foreground = focusRing(26)
                    contentDescription = "${getString(R.string.settings_accent)} ${i + 1}"
                    setOnClickListener {
                        DiConnectAccent.save(this@DiPlayActivity, i)
                        checkForAppearanceChange()
                        render()
                    }
                }, ViewGroup.LayoutParams(dp(48), dp(48)))
            }
        })
    }

    private fun gwmHotspotControls(card: LinearLayout) {
        toggle(card, getString(R.string.settings_gwm_hotspot_5ghz), getString(R.string.settings_gwm_hotspot_5ghz_description),
            HotspotBandGuard.enabled(this)) { HotspotBandGuard.setEnabled(this, it); render() }
        card.addView(hotspotBandCheckButton(primary = true), homeConnectionAction(CONTROL_GAP_DP))
        card.addView(button(getString(R.string.open_car_hotspot_settings), false) { openCarWifiSettings() },
            matchButton(CONTROL_GAP_DP, 56))
        appendHotspotBandFeedback(card)
        card.addView(label(getString(R.string.settings_gwm_hotspot_band_help), 14, MUTED).apply {
            setPadding(0, dp(8), 0, dp(CONTROL_GAP_DP))
        })
        toggle(card, getString(R.string.settings_gwm_wifi_off_during_aa), getString(R.string.settings_gwm_wifi_off_during_aa_description),
            com.andrerinas.openheadunit.gwm.GwmCarWifi.enabled(this)) { com.andrerinas.openheadunit.gwm.GwmCarWifi.setEnabled(this, it) }
        toggle(card, getString(R.string.settings_gwm_bt_music_off_during_aa), getString(R.string.settings_gwm_bt_music_off_during_aa_description),
            com.andrerinas.openheadunit.gwm.GwmBluetoothMedia.enabled(this)) { com.andrerinas.openheadunit.gwm.GwmBluetoothMedia.setEnabled(this, it) }
        toggle(card, getString(R.string.settings_gwm_voice_key), getString(R.string.settings_gwm_voice_key_description),
            com.andrerinas.openheadunit.gwm.GwmVoiceKey.enabled(this)) { com.andrerinas.openheadunit.gwm.GwmVoiceKey.setEnabled(this, it) }
    }

    /** Same existing read-only check on wide Start, compact Start and Settings. */
    private fun appendHotspotBandCheck(card: LinearLayout) {
        card.addView(hotspotBandCheckButton(), homeConnectionAction(CONTROL_GAP_DP))
        appendHotspotBandFeedback(card)
    }

    private fun hotspotBandCheckButton(primary: Boolean = false) =
        button(getString(R.string.settings_gwm_hotspot_5ghz_now), primary, ::checkHotspotBandNow).apply {
            isEnabled = !hotspotBandCheckInProgress
        }

    private fun appendHotspotBandFeedback(card: LinearLayout) {
        val message = if (hotspotBandCheckInProgress) getString(R.string.settings_gwm_hotspot_5ghz_working)
            else hotspotBandCheckResult
        message?.let { result ->
            card.addView(label(result, 15, TEXT).apply {
                setTextIsSelectable(true)
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                setPadding(0, dp(8), 0, 0)
            })
        }
    }

    private fun checkHotspotBandNow() {
        if (hotspotBandCheckInProgress) return
        hotspotBandCheckInProgress = true
        render()
        val app = applicationContext
        Thread({
            val result = HotspotBandGuard.checkBand(app)
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    hotspotBandCheckResult = result
                    hotspotBandCheckInProgress = false
                    render()
                }
            }
        }, "hotspot-band-now").start()
    }

    /** Decorative paper fold. The status labels below remain owned by refreshStatus(). */
    private fun connectFold(): View {
        val cobalt = editorialGalleryAccent()
        val base = galleryBase()
        val deep = cockpitTone(base, cobalt, .16f)
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        return object : View(this) {
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val front = android.graphics.Path().apply {
                moveTo(0f, 0f); lineTo(.78f, .39f)
                cubicTo(.95f, .48f, .84f, .59f, .70f, .59f)
                lineTo(0f, .82f); close()
            }
            private val curl = android.graphics.Path().apply {
                moveTo(0f, .65f); lineTo(.66f, .43f)
                cubicTo(.93f, .34f, .95f, .56f, .71f, .69f)
                lineTo(.24f, 1f); lineTo(0f, 1f); close()
            }
            private val tail = android.graphics.Path().apply {
                moveTo(.21f, 1f); lineTo(.77f, .5f); lineTo(1f, 1f); close()
            }
            private val underside = android.graphics.LinearGradient(.38f,.51f,.52f,.89f,
                intArrayOf(base, deep, cobalt), null, android.graphics.Shader.TileMode.CLAMP)
            private val edge = android.graphics.LinearGradient(.49f,.76f,.86f,.95f,
                deep, cobalt, android.graphics.Shader.TileMode.CLAMP)
            override fun onDraw(canvas: android.graphics.Canvas) {
                val saved = canvas.save()
                if (rtl) canvas.translate(width.toFloat(), 0f)
                canvas.scale(if (rtl) -width.toFloat() else width.toFloat(), height.toFloat())
                paint.shader = edge
                canvas.drawPath(tail, paint)
                paint.shader = null
                paint.color = cobalt
                canvas.drawPath(front, paint)
                paint.shader = underside
                canvas.drawPath(curl, paint)
                canvas.restoreToCount(saved)
            }
        }.apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    }

    private fun connectHeading(compact: Boolean) = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        val narrow = compact || resources.configuration.fontScale > 1.15f
        val fold = connectFold()
        val copy = column().apply {
            addView(label(getString(R.string.connect), if (narrow) 28 else 54, TEXT, true).apply {
                setAllCaps(true)
                includeFontPadding = false
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
            })
            addView(row().apply {
                gravity = Gravity.CENTER_VERTICAL
                homeStatusDot = View(context).also {
                    addView(it, LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(8) })
                }
                homeCardTitle = label(getString(R.string.di_connect_home_title), 13, MUTED, true)
                addView(homeCardTitle)
            })
            status = label(getString(R.string.ready_when_you_are), if (narrow) 17 else 20, TEXT, true)
            addView(status)
        }
        val foldParams = LinearLayout.LayoutParams(dp(if (narrow) 53 else 120), dp(if (narrow) 82 else 124))
        val copyParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
            setMargins(dp(12), 0, dp(4), 0)
        }
        val reverse = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL &&
            context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL == 0
        if (reverse) addView(copy, copyParams)
        addView(fold, foldParams)
        if (!reverse) addView(copy, copyParams)
    }

    private fun startAction(title: String, primary: Boolean, click: () -> Unit) =
        editorialGalleryControl(title, primary, click = click).apply {
            // Emphasis identifies the primary action, never a selected transport.
            isSelected = false
            minimumWidth = dp(48)
            minWidth = dp(48)
            gravity = Gravity.CENTER
        }

    private fun homeConnectionSetupButton() = startAction(getString(R.string.connection_setup), false) {
        connectionSettingsReturnCategory = null
        page = "connection"
        render()
    }

    private fun homeConnectionAction(top: Int = 0) =
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }

    // The approved 800 × 450 composition has a 307 × 319 fold. Draw only the
    // paper, keeping the controls, text and status native and independently sized.
    private fun startPaper() = object : View(this) {
        private val ink = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val cobalt = Color.rgb(25, 64, 255)
        private val shadow = Color.rgb(0, 2, 32)
        private val face = android.graphics.Path().apply {
            moveTo(0f, 0f); lineTo(235f, 136f)
            cubicTo(254f, 146f, 254f, 165f, 234f, 196f)
            lineTo(0f, 236f); close()
        }
        private val curl = android.graphics.Path().apply {
            moveTo(0f, 195f); lineTo(195f, 139f)
            cubicTo(249f, 123f, 264f, 154f, 235f, 194f)
            cubicTo(207f, 232f, 137f, 277f, 77f, 319f)
            lineTo(0f, 319f); close()
        }
        private val tail = android.graphics.Path().apply {
            moveTo(60f, 319f); lineTo(218f, 166f); lineTo(307f, 319f); close()
        }
        private val clamp = android.graphics.Shader.TileMode.CLAMP
        private val under = android.graphics.LinearGradient(105f, 165f, 151f, 278f,
            intArrayOf(shadow, Color.rgb(0, 7, 68), Color.rgb(0, 36, 220), cobalt), null, clamp)
        private val edge = android.graphics.LinearGradient(190f, 253f, 274f, 296f,
            intArrayOf(shadow, Color.rgb(0, 25, 173), cobalt), floatArrayOf(.10f, .16f, 1f), clamp)
        private val top = android.graphics.LinearGradient(0f, 185f, 82f, 61f,
            cobalt, Color.rgb(0, 44, 245), clamp)
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(canvas: android.graphics.Canvas) {
            val save = canvas.save()
            val rtl = resources.configuration.layoutDirection == LAYOUT_DIRECTION_RTL
            if (rtl) canvas.translate(width.toFloat(), 0f)
            canvas.scale(width / (if (rtl) -307f else 307f), height / 319f)
            ink.shader = edge
            canvas.drawPath(tail, ink)
            ink.shader = top
            canvas.drawPath(face, ink)
            ink.shader = under
            canvas.drawPath(curl, ink)
            canvas.restoreToCount(save)
        }
    }

    private fun transportColor(androidAuto: Boolean) = when {
        androidAuto && appNight -> Color.rgb(65, 234, 147)
        androidAuto -> Color.rgb(0, 111, 65)
        appNight -> Color.rgb(85, 139, 255)
        else -> Color.rgb(22, 65, 222)
    }

    private fun projectionMark(markColor: Int) = object : View(this) {
        private val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = markColor
            strokeWidth = 3.6f
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(canvas: android.graphics.Canvas) {
            val save = canvas.save()
            canvas.scale(width / 80f, height / 58f)
            canvas.drawRoundRect(3f, 3f, 77f, 43f, 4f, 4f, stroke)
            canvas.drawLine(40f, 44f, 40f, 55f, stroke)
            canvas.drawLine(25f, 55f, 55f, 55f, stroke)
            for (r in 6..18 step 6) {
                canvas.drawArc(40f-r, 34f-r, 40f+r, 34f+r, 227f, 86f, false, stroke)
            }
            canvas.restoreToCount(save)
        }
    }

    private fun editorialNavigation(selectedId: Int, iconsOnly: Boolean = false, onDestination: (Int) -> Unit) = row().apply {
        isBaselineAligned = false
        val scale = (resources.configuration.screenWidthDp / 960f).coerceIn(1f, 1.8f)
        fun destination(id: Int, icon: Int) {
            val current = id == selectedId
            if (iconsOnly) {
                val fill = if (DiConnectAccent.index(this@DiPlayActivity) == 0) Color.rgb(38, 69, 246)
                    else DiConnectAccent.fill(this@DiPlayActivity)
                addView(iconButton(icon, getString(id)) { onDestination(id) }.apply {
                    isSelected = current
                    imageTintList = ColorStateList.valueOf(if (current) Color.WHITE else TEXT)
                    background = RippleDrawable(ColorStateList.valueOf(RIPPLE),
                        ColorDrawable(if (current) fill else Color.TRANSPARENT), null)
                    foreground = focusRing(2)
                }, LinearLayout.LayoutParams(0, dp(48), 1f))
                return
            }
            val action = startAction(getString(id), current) { onDestination(id) }.apply {
                isSelected = current
                background = ColorDrawable(if (!current) Color.TRANSPARENT
                    else if (DiConnectAccent.index(this@DiPlayActivity) == 0) Color.rgb(38, 69, 246)
                    else DiConnectAccent.fill(this@DiPlayActivity))
                textSize = 16f * scale
                setPaddingRelative(dp(6), dp(6), dp(6), dp(6))
                val mark = requireNotNull(context.getDrawable(icon)).mutate()
                val size = (dp(22) * scale).roundToInt()
                mark.setBounds(0, 0, size, size)
                mark.setTint(if (current) Color.WHITE else TEXT)
                compoundDrawablePadding = dp(8)
                setCompoundDrawablesRelative(mark, null, null, null)
                addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
                    val groupWidth = size + compoundDrawablePadding + paint.measureText(text.toString()).toInt()
                    val inset = maxOf(dp(6), (right - left - groupWidth) / 2 - dp(3))
                    if (paddingStart != inset) setPaddingRelative(inset, paddingTop, inset, paddingBottom)
                }
                minimumHeight = (dp(52) * scale).roundToInt()
            }
            addView(action, LinearLayout.LayoutParams(0, -1, 1f))
        }
        destination(R.string.car_home, R.drawable.ic_dp_home)
        destination(R.string.connect, R.drawable.ic_dp_display)
        destination(R.string.di_connect_themes, R.drawable.ic_dp_dashboard)
        destination(R.string.settings, R.drawable.ic_dp_advanced)
    }

    private fun homeConcept(content: LinearLayout) {
        fun homeButton(title: String, primary: Boolean, click: () -> Unit) = startAction(title, primary, click)
        content.clipToPadding = false
        val config = resources.configuration
        val windowDp = config.screenWidthDp
        val unit = minOf(windowDp / 800f, config.screenHeightDp / 450f).coerceIn(.8f, 3f)
        val large = config.fontScale > 1.15f
        val direction = config.layoutDirection
        fun scaled(size: Int) = dp((size * unit).roundToInt())
        fun tile(target: Button, auto: Boolean): View = column().apply {
            val color = transportColor(auto)
            gravity = Gravity.CENTER
            minimumHeight = scaled(184)
            background = GradientDrawable().apply {
                setColor(cockpitTone(galleryBase(), color, .055f))
                setStroke(maxOf(dp(2), scaled(2)), color)
            }
            isClickable = true
            isFocusable = true
            foreground = focusRing(1)
            setPadding(dp(6), dp(12), dp(6), dp(8))
            addView(projectionMark(color), LinearLayout.LayoutParams(scaled(78), scaled(56)))
            val brand = if (auto) "Android Auto" else "Apple CarPlay"
            addView(label(brand, ((if (large) 18 else 26) * unit).roundToInt(), TEXT, true).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, homeConnectionAction(10))
            target.background = null
            target.setTextColor(TEXT)
            target.foreground = focusRing(2)
            target.minHeight = dp(48)
            target.minimumHeight = dp(48)
            target.textSize = maxOf(16f, 16f * unit)
            target.gravity = Gravity.CENTER
            target.setPadding(dp(4), dp(4), dp(4), dp(4))
            addView(target, LinearLayout.LayoutParams(-1, -2))
            setOnClickListener { if (target.isEnabled) target.performClick() }
        }

        val stack = windowDp < 850 || (large && windowDp < 1150)
        val body = if (stack) column() else row().apply { gravity = Gravity.TOP }
        val stage = column()
        val connectionCard = column()
        connectButton = homeButton(getString(R.string.connect_phone), false) {
            if (CarPlayBackgroundSession.hasSession()) openProjection()
            else if (diConnectEntryEnabled() && !SetupGuide.seen(this)) { page = "setup"; render() }
            else connect(true)
        }
        androidAutoButton = homeButton(getString(R.string.di_connect_connect_android_auto), true) { connectAndroidAuto() }
        val vehicle = homeButton(getString(R.string.settings_vehicle), false) {
            page = "settings"
            openSettingsCategory(SettingsCategory.VEHICLE)
        }
        val hasDirectHotspotShortcut = GwmMode.active(this)
        val gutter = content.paddingLeft
        val hero = column().apply {
            layoutDirection = direction
            addView(label(getString(R.string.connect), ((if (large) 51 else 76) * unit).roundToInt(), TEXT, true).apply {
                setAllCaps(true)
                includeFontPadding = false
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                textScaleX = 1.15f
                letterSpacing = -.045f
                androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
            })
            val choices = column().apply {
                addView(object : LinearLayout(this@DiPlayActivity) {
                    // Match the taller card only after both translated labels have wrapped.
                    override fun onMeasure(w: Int, h: Int) {
                        super.onMeasure(w, h)
                        for (index in listOf(0, 2)) {
                            val tile = getChildAt(index)
                            if (tile.measuredHeight != measuredHeight) {
                                tile.measure(MeasureSpec.makeMeasureSpec(tile.measuredWidth, MeasureSpec.EXACTLY),
                                    MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY))
                            }
                        }
                    }
                }.apply {
                    orientation = LinearLayout.HORIZONTAL
                    isBaselineAligned = false
                    addView(tile(androidAutoButton!!, true), LinearLayout.LayoutParams(0, -2, 1f))
                    addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                    addView(tile(connectButton!!, false), LinearLayout.LayoutParams(0, -2, 1f))
                })
                val stackedActions = large || windowDp < 850
                addView((if (stackedActions) column() else row()).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    isBaselineAligned = false
                    addView(homeButton(getString(R.string.connection_setup) + "  ›", false) {
                        showConnectionDetails?.invoke(true)
                    }.apply {
                        tag = "start-details"
                        if (setupError != null || HotspotBandGuard.needsHelp() && GwmMode.active(context)) {
                            setTextColor(WARNING)
                            text = getString(R.string.connection_setup) + "  •  ›"
                        }
                        background = null
                        textSize = maxOf(18f, unit * 17f)
                        setPadding(0, 0, dp(10), 0)
                    }, if (!stackedActions && hasDirectHotspotShortcut) LinearLayout.LayoutParams(0, -2, .43f)
                        else LinearLayout.LayoutParams(-2, -2))
                    if (hasDirectHotspotShortcut) {
                        addView(homeButton(getString(R.string.open_car_hotspot_settings), false, ::openCarWifiSettings).apply {
                            textSize = maxOf(16f, unit * 15f)
                            setPaddingRelative(dp(6), dp(5), dp(6), dp(5))
                        }, if (stackedActions) homeConnectionAction(6) else LinearLayout.LayoutParams(0, -2, .57f))
                    } else if (!stackedActions) {
                        addView(View(context).apply { setBackgroundColor(TEXT) }, LinearLayout.LayoutParams(0, dp(1), 1f))
                    }
                }, homeConnectionAction(10))
            }
            addView(choices, homeConnectionAction(8))
        }
        val primary = object : FrameLayout(this) {
            override fun onMeasure(w: Int, h: Int) {
                val width = MeasureSpec.getSize(w)
                val paper = getChildAt(0)
                paper.layoutParams.width = (width * .36f).toInt()
                val cards = hero.getChildAt(1)
                val margins = cards.layoutParams as LinearLayout.LayoutParams
                val inset = ((width * .38f).toInt() - gutter).coerceAtLeast(0)
                if (direction == View.LAYOUT_DIRECTION_RTL) margins.rightMargin = inset else margins.leftMargin = inset
                val header = content.getChildAt(0)
                val available = (startViewportHeight - content.paddingTop - header.measuredHeight - dp(2)).coerceAtLeast(0)
                if (minimumHeight != available) minimumHeight = available
                super.onMeasure(w, h)
            }
        }.apply {
            layoutDirection = direction
            addView(startPaper(), FrameLayout.LayoutParams(0, -1,
                if (direction == View.LAYOUT_DIRECTION_RTL) Gravity.RIGHT else Gravity.LEFT).apply {
                topMargin = scaled(if (large) 65 else 57)
            })
            addView(hero, FrameLayout.LayoutParams(-1, -2).apply {
                leftMargin = gutter
                rightMargin = gutter
            })
        }
        content.addView(primary, homeConnectionAction().apply { leftMargin = -gutter; rightMargin = -gutter })
        val secondaryScale = (unit / 1.35f).coerceIn(1f, 1.65f)
        val masthead = content.getChildAt(0) as LinearLayout
        masthead.addView(row().apply {
            gravity = Gravity.CENTER_VERTICAL
            homeStatusDot = View(context).also { addView(it, LinearLayout.LayoutParams(dp(10), dp(10))) }
            homeCardTitle = label(getString(R.string.di_connect_home_title), (15 * secondaryScale).roundToInt(), MUTED, true)
            addView(homeCardTitle, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(10) })
            status = label(getString(R.string.ready_when_you_are), (18 * secondaryScale).roundToInt(), TEXT, true).apply { gravity = Gravity.END }
            addView(status, LinearLayout.LayoutParams(0, -2, 1f))
        }, masthead.childCount - 1, LinearLayout.LayoutParams(0, -2, 3f).apply {
            marginStart = dp(12)
            marginEnd = dp(12)
        })
        connectionCard.addView(homeConnectionSetupButton(), homeConnectionAction())
        if (hasDirectHotspotShortcut) appendHotspotBandCheck(connectionCard)
        setupError?.let { connectionCard.addView(label(it, 16, WARNING).apply { setPadding(0, dp(16), 0, 0) }) }
        stage.addView(connectionCard)
        stage.addView(label("Your drive. Connected.", 18, MUTED, true), homeConnectionAction(16))

        // Right: phone, automatic connection, USB and the rest, in the same order.
        val panel = column().apply {
            setPaddingRelative(dp(16), dp(6), dp(4), dp(8))
        }
        val connectionHint = when (AirPlayPersistence.loadWirelessHotspotMode(this)) {
            WirelessHotspotMode.EXISTING_WIFI -> getString(R.string.existing_wifi_hint)
            WirelessHotspotMode.MANUAL -> getString(R.string.hotspot_hint_manual)
            WirelessHotspotMode.LOCAL_ONLY_HOTSPOT -> getString(R.string.hotspot_hint_local)
            else -> getString(R.string.hotspot_hint_p2p)
        }
        homeConnectionHint = label(connectionHint, 14, MUTED)
        panel.addView(homeConnectionHint)
        val startupProblem = hotspotStartupResult?.takeIf {
            it != CarHotspotTethering.Result.READY && it != CarHotspotTethering.Result.CANCELLED &&
                CarHotspotSettings.shouldEnable(this, true, AirPlayPersistence.loadWirelessHotspotMode(this)) &&
                com.shilapi.xcertplay.network.CarHotspotStatus.isEnabled(this) != true
        }
        if (startupProblem != null) {
            val allowOnSystemScreen = startupProblem == CarHotspotTethering.Result.PERMISSION_REQUIRED &&
                !CarHotspotSetup.isBydHeadUnit(this) && CarHotspotTethering.appStartSupported()
            panel.addView(label(if (allowOnSystemScreen) getString(R.string.settings_write_settings_missing)
                else hotspotResultText(startupProblem), 15, WARNING).apply { setPadding(0, dp(12), 0, 0) })
            if (allowOnSystemScreen) {
                panel.addView(homeButton(getString(R.string.settings_write_settings_allow), false) { openWriteSettingsAccess() },
                    homeConnectionAction(CONTROL_GAP_DP))
            } else if (!hasDirectHotspotShortcut) {
                panel.addView(homeButton(getString(R.string.open_car_hotspot_settings), false, ::openCarWifiSettings),
                    homeConnectionAction(CONTROL_GAP_DP))
            }
        } else if (carHotspotOff()) {
            val name = AirPlayPersistence.loadManualHotspotSsid(this)
            val off = if (name.isBlank()) getString(R.string.hotspot_details_off) else getString(R.string.msg_car_hotspot_off, name)
            panel.addView(label(off, 15, WARNING).apply { setPadding(0, dp(12), 0, 0) })
            if (!hasDirectHotspotShortcut) panel.addView(homeButton(getString(R.string.open_car_hotspot_settings), false, ::openCarWifiSettings),
                homeConnectionAction(CONTROL_GAP_DP))
        }
        if (GwmMode.active(this) && HotspotBandGuard.needsHelp()) {
            panel.addView(label(getString(R.string.settings_gwm_hotspot_5ghz_home), 15, WARNING).apply { setPadding(0, dp(12), 0, 0) })
        }
        panel.addView(homeButton(getString(R.string.choose_iphone), false) { choosePhone() }, homeConnectionAction(14))
        disconnectButton = homeButton(getString(R.string.disconnect), false) {
            disconnectButton?.isEnabled = false
            CarPlayBackgroundSession.stop { runOnUiThread { refreshStatus() } }
        }.apply { visibility = View.GONE }
        panel.addView(disconnectButton, homeConnectionAction(CONTROL_GAP_DP))
        panel.addView(space(6))
        toggle(panel, getString(R.string.connect_when_diplay_opens), getString(R.string.default_connection_description),
            DiPlayPreferences.autoConnect(this)) { DiPlayPreferences.saveAutoConnect(this, it) }
        panel.addView(homeButton(getString(R.string.connect_with_usb), false) { connect(false) }, homeConnectionAction(10))

        val side = column()
        side.addView(panel)
        side.addView(vehicle, homeConnectionAction(CONTROL_GAP_DP))
        side.addView(homeButton(getString(R.string.di_connect_restart), false) { confirmRestart() }, homeConnectionAction(14))
        availableUpdate?.let { release ->
            val message = getString(R.string.update_available_home)
            val tint = { alpha: Int -> (WARNING and 0x00FFFFFF) or (alpha shl 24) }
            // Keep a single action in the shared header across both Connect views.
            val update = label(message, (16 * secondaryScale).roundToInt(), WARNING, true).apply {
                gravity = Gravity.CENTER
                minHeight = dp(56)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                isClickable = true
                isFocusable = true
                contentDescription = message
                background = RippleDrawable(
                    ColorStateList.valueOf(RIPPLE),
                    GradientDrawable().apply { setColor(tint(0x26)); cornerRadius = dp(16).toFloat(); setStroke(dp(1), tint(0x80)) },
                    GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(16).toFloat() },
                )
                foreground = focusRing(radiusDp = 16)
                setOnClickListener { openAvailableUpdate(release) }
            }
            if (large || windowDp < 850) {
                content.addView(update, content.indexOfChild(primary), homeConnectionAction(6))
            } else {
                masthead.addView(update, masthead.childCount - 1,
                    LinearLayout.LayoutParams(dp(windowDp / 5), -2).apply { marginEnd = dp(12) })
            }
        }
        side.addView(label(getString(R.string.home_public_preview, version()), 12, MUTED).apply {
            letterSpacing = .08f
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        })

        if (stack) {
            body.addView(stage)
            body.addView(side, homeConnectionAction(CONTROL_GAP_DP))
        } else {
            body.addView(stage, LinearLayout.LayoutParams(0, -2, 1f))
            body.addView(space(24), LinearLayout.LayoutParams(dp(24), 1))
            body.addView(side, LinearLayout.LayoutParams(0, -2, 1.2f))
        }
        // Scale only the secondary start controls on low-density, large physical displays.
        fun scaleDetails(view: View) {
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) scaleDetails(view.getChildAt(i))
            } else if (view is TextView && view !is Switch) {
                view.textSize = androidx.core.util.TypedValueCompat.pxToSp(view.textSize, resources.displayMetrics) * secondaryScale
                if (view is Button) view.minHeight = (dp(48) * secondaryScale).roundToInt()
            }
        }
        if (secondaryScale > 1f) scaleDetails(body)
        content.addView(body, homeConnectionAction(CONTROL_GAP_DP))
        fun present(details: Boolean) {
            connectionDetails = details
            primary.visibility = if (details) View.GONE else View.VISIBLE
            body.visibility = if (details) View.VISIBLE else View.GONE
        }
        present(connectionDetails)
        showConnectionDetails = { details ->
            present(details)
            pendingScrollY = null
            rootScroll?.scrollTo(0, 0)
        }
    }

    private fun home(content: LinearLayout) {
        if (!isCompactLayout && resources.configuration.screenWidthDp >= 700) { homeConcept(content); return }
        val compact = isCompactLayout
        fun homeButton(title: String, primary: Boolean, click: () -> Unit) = startAction(title, primary, click)
        val wide = resources.configuration.screenWidthDp >= 850
        val body = column()
        val left = column()
        if (!compact) {
            left.addView(label(getString(R.string.your_phone_your_drive), 12, ACCENT, true).apply { letterSpacing = .16f })
            left.addView(label("Your drive. Connected.", if (wide) 42 else 36, TEXT, true).apply { setPadding(0, dp(12), 0, dp(10)) })
            left.addView(label("Your maps, music and calls. Android Auto and Apple CarPlay, together in Di-Connect.", 19, MUTED))
        }
        val card = column().apply {
            addView(connectHeading(compact), homeConnectionAction())
            addView(space(14))
        }
        connectButton = homeButton(getString(R.string.connect_phone), false) {
            if (CarPlayBackgroundSession.hasSession()) openProjection()
            else if (diConnectEntryEnabled() && !SetupGuide.seen(this)) { page = "setup"; render() }
            else connect(true)
        }
        androidAutoButton = homeButton(getString(R.string.di_connect_connect_android_auto), true) { connectAndroidAuto() }
        listOf(androidAutoButton, connectButton).forEachIndexed { index, action ->
            action?.apply {
                val tint = transportColor(index == 0)
                background = GradientDrawable().apply {
                    setColor(cockpitTone(galleryBase(), tint, .08f))
                    setStroke(dp(2), tint)
                }
                setTextColor(TEXT)
            }
        }
        card.addView(androidAutoButton, homeConnectionAction())
        card.addView(connectButton, homeConnectionAction(CONTROL_GAP_DP))
        card.addView(homeConnectionSetupButton(), homeConnectionAction(CONTROL_GAP_DP))
        val hasDirectHotspotShortcut = GwmMode.active(this)
        if (hasDirectHotspotShortcut) {
            card.addView(homeButton(getString(R.string.open_car_hotspot_settings), false, ::openCarWifiSettings),
                homeConnectionAction(CONTROL_GAP_DP))
            appendHotspotBandCheck(card)
        }
        val connectionHint = when (AirPlayPersistence.loadWirelessHotspotMode(this)) {
            WirelessHotspotMode.EXISTING_WIFI -> getString(R.string.existing_wifi_hint)
            WirelessHotspotMode.MANUAL -> getString(R.string.hotspot_hint_manual)
            WirelessHotspotMode.LOCAL_ONLY_HOTSPOT -> getString(R.string.hotspot_hint_local)
            else -> getString(R.string.hotspot_hint_p2p)
        }
        homeConnectionHint = if (compact) null else label(connectionHint, 15, MUTED).apply { setPadding(0, dp(14), 0, 0) }
        homeConnectionHint?.let(card::addView)
        val startupProblem = hotspotStartupResult?.takeIf {
            it != CarHotspotTethering.Result.READY && it != CarHotspotTethering.Result.CANCELLED &&
                CarHotspotSettings.shouldEnable(this, true, AirPlayPersistence.loadWirelessHotspotMode(this)) &&
                com.shilapi.xcertplay.network.CarHotspotStatus.isEnabled(this) != true
        }
        if (startupProblem != null) {
            // Off BYD units the access is allowed on Android's "Modify system settings" screen; ADB plays no part.
            val allowOnSystemScreen = startupProblem == CarHotspotTethering.Result.PERMISSION_REQUIRED &&
                !CarHotspotSetup.isBydHeadUnit(this) && CarHotspotTethering.appStartSupported()
            card.addView(label(if (allowOnSystemScreen) getString(R.string.settings_write_settings_missing)
                else hotspotResultText(startupProblem), 15, WARNING))
            if (!compact && allowOnSystemScreen) {
                card.addView(homeButton(getString(R.string.settings_write_settings_allow), false) { openWriteSettingsAccess() },
                    matchButton(CONTROL_GAP_DP, 56))
            } else if (!compact && !hasDirectHotspotShortcut) {
                card.addView(homeButton(getString(R.string.open_car_hotspot_settings), false, ::openCarWifiSettings),
                    matchButton(CONTROL_GAP_DP, 56))
            }
        } else if (carHotspotOff()) {
            // No name is saved before Connection setup, and the sentence that quotes it would show “”.
            val name = AirPlayPersistence.loadManualHotspotSsid(this)
            val off = if (name.isBlank()) getString(R.string.hotspot_details_off) else getString(R.string.msg_car_hotspot_off, name)
            card.addView(label(off, 15, WARNING).apply { setPadding(0, dp(14), 0, 0) })
            if (!compact && !hasDirectHotspotShortcut) {
                card.addView(homeButton(getString(R.string.open_car_hotspot_settings), false, ::openCarWifiSettings),
                    matchButton(CONTROL_GAP_DP, 56))
            }
        }
        card.addView(homeButton(getString(R.string.choose_iphone), false) { choosePhone() }, homeConnectionAction(if (compact) CONTROL_GAP_DP else 16))
        disconnectButton = homeButton(getString(R.string.disconnect), false) {
            disconnectButton?.isEnabled = false
            CarPlayBackgroundSession.stop { runOnUiThread { refreshStatus() } }
        }.apply { visibility = View.GONE }
        card.addView(disconnectButton, homeConnectionAction(if (compact) CONTROL_GAP_DP else 16))
        val right = column().apply { gravity = Gravity.CENTER_HORIZONTAL }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_di_connect_badge)
            contentDescription = getString(R.string.diplay)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val branding = column().apply {
            gravity = Gravity.CENTER
            if (compact) addView(logo, LinearLayout.LayoutParams(dp(96), dp(96)))
            else addView(VehicleHeroView(this@DiPlayActivity, BG, ACCENT), LinearLayout.LayoutParams(-1, dp(if (wide) 240 else 200)))
        }
        right.addView(homeButton(getString(R.string.connect_with_usb), false) { connect(false) }, homeConnectionAction())
        if (!compact) right.addView(label("Connect a compatible phone using a USB data port.", 14, MUTED).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(10), dp(8), dp(16)) })
        else right.addView(space(12))
        right.addView(homeButton(getString(R.string.settings), false) { page = "settings"; render() }, homeConnectionAction())
        if (!compact) right.addView(label(getString(R.string.make_diplay_feel_right_for_your_car), 14, MUTED).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(24)) })
        else right.addView(space(12))
        right.addView(label(getString(R.string.home_public_preview, version()), 12, MUTED).apply { letterSpacing = .08f })
        availableUpdate?.let { release ->
            val message = getString(R.string.update_available_home)
            val tint = { alpha: Int -> (WARNING and 0x00FFFFFF) or (alpha shl 24) }
            val chip = GradientDrawable().apply {
                setColor(tint(0x26))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), tint(0x80))
            }
            right.addView(label(message, 14, WARNING, true).apply {
                gravity = Gravity.CENTER
                minHeight = dp(60)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                isClickable = true
                isFocusable = true
                contentDescription = message
                background = RippleDrawable(
                    ColorStateList.valueOf(RIPPLE),
                    chip,
                    GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(16).toFloat() },
                )
                foreground = focusRing(radiusDp = 16)
                setOnClickListener { openAvailableUpdate(release) }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        }
        val themes = homeButton(getString(R.string.di_connect_themes), false) { page = "themes"; render() }
        val restart = homeButton(getString(R.string.di_connect_restart), false) { confirmRestart() }
        val quickActions = if (compact && resources.configuration.fontScale >= 1.3f) column().apply {
            addView(themes, homeConnectionAction())
            addView(restart, homeConnectionAction(CONTROL_GAP_DP))
        } else row().apply {
            gravity = Gravity.END
            isBaselineAligned = false
            addView(themes, LinearLayout.LayoutParams(0, -2, 1f))
            addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
            addView(restart, LinearLayout.LayoutParams(0, -2, 1f))
        }
        right.addView(quickActions, homeConnectionAction(SETTINGS_BLOCK_GAP_DP))
        if (compact && resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            val compactRight = column().apply {
                addView(space(8))
                addView(branding)
                addView(space(24))
                addView(right)
            }
            body.addView(row().apply {
                gravity = Gravity.TOP
                addView(card, LinearLayout.LayoutParams(0, -2, 1.6f))
                addView(space(16), LinearLayout.LayoutParams(dp(16), 1))
                addView(compactRight, LinearLayout.LayoutParams(0, -2, 1f))
            })
        } else if (!compact && wide) {
            // Both rows share column widths. The USB button starts at the wireless
            // card's top edge, independently of hero wrapping or font scaling.
            fun columns(first: View, second: View, stretchSecond: Boolean = false) = row().apply {
                gravity = Gravity.TOP
                addView(first, LinearLayout.LayoutParams(0, -2, 1.6f))
                addView(space(40), LinearLayout.LayoutParams(dp(40), 1))
                addView(second, LinearLayout.LayoutParams(0, if (stretchSecond) -1 else -2, 1f))
            }
            val leftStack = column().apply {
                addView(left)
                addView(space(16))
                addView(card)
            }
            val rightStack = column().apply {
                addView(branding)
                addView(space(12))
                addView(right)
            }
            body.addView(columns(leftStack, rightStack))
        } else {
            body.addView(card)
            body.addView(space(26))
            if (!compact) {
                body.addView(left)
                body.addView(space(26))
            }
            body.addView(branding)
            body.addView(space(24))
            body.addView(right)
        }
        setupError?.let { body.addView(label(it, 16, WARNING).apply { setPadding(0, dp(16), 0, 0) }) }
        content.addView(body)
    }

    private fun cockpitBackdrop(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(cockpitTone(BG, ACCENT, if (appNight) .10f else .05f), BG),
    )

    private fun cockpitTone(base: Int, tint: Int, amount: Float): Int =
        androidx.core.graphics.ColorUtils.blendARGB(base, tint, amount)

    private fun settingsPanelRadius() = dp(3).toFloat()

    private fun settingsPanel(highlighted: Boolean = false) = GradientDrawable().apply {
        val accent = editorialGalleryAccent()
        setColor(if (highlighted) cockpitTone(galleryBase(), accent, .09f) else galleryBase())
        cornerRadius = settingsPanelRadius()
        setStroke(dp(1), if (highlighted) accent else BORDER)
    }

    // Only the category scrolls, so the rail keeps showing where the driver is.
    private fun expandedSettingsShell(header: View, categoryScroll: ScrollView): LinearLayout = column().apply {
        background = cockpitBackdrop()
        categoryScroll.background = null
        val gap = if (resources.configuration.screenHeightDp < 600) 6 else 12
        setPadding(dp(16), dp(gap), dp(16), 0)
        addView(header)
        addView(View(context).apply { setBackgroundColor(editorialGalleryAccent()) },
            LinearLayout.LayoutParams(-1, dp(2)).apply { topMargin = dp(gap); bottomMargin = dp(gap) })
        addView(reconnectBar(), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
        val split = row().apply { gravity = Gravity.TOP }
        // The rail scrolls on its own only when the window is too short for every destination.
        split.addView(ScrollView(this@DiPlayActivity).apply {
            addView(column().apply {
                setPadding(0, 0, 0, dp(12))
                addView(settingsRail())
            })
            settingsRailScroll = this
        },
            LinearLayout.LayoutParams(dp(SettingsLayoutPolicy.railWidthDp(resources.configuration.fontScale)), -2))
        split.addView(View(this@DiPlayActivity).apply { setBackgroundColor(BORDER) },
            LinearLayout.LayoutParams(dp(1), -1).apply { marginStart = dp(6); marginEnd = dp(14) })
        split.addView(categoryScroll, LinearLayout.LayoutParams(0, -1, 1f))
        addView(split, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun settingsRail(): LinearLayout = column().apply {
        setPaddingRelative(0, 0, dp(6), 0)
        SettingsCategory.entries.forEach { category ->
            addView(settingsRailDestination(category), LinearLayout.LayoutParams(-1, -2).apply {
                // Break the index into connection, vehicle, personalisation and support groups.
                if (category in setOf(SettingsCategory.OVERVIEW, SettingsCategory.AUDIO,
                        SettingsCategory.VEHICLE, SettingsCategory.LANGUAGE)) bottomMargin = dp(10)
            })
        }
    }

    private fun settingsRailDestination(category: SettingsCategory): View {
        val selected = settingsCategory == category
        val title = settingsCategoryTitle(category)
        val fill = if (DiConnectAccent.index(this) == 0) Color.rgb(38, 69, 246) else DiConnectAccent.fill(this)
        val ink = if (selected && !appNight) fill else TEXT
        return row().apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            isClickable = true
            isFocusable = true
            isSelected = selected
            foreground = focusRing((settingsPanelRadius() / resources.displayMetrics.density).roundToInt())
            contentDescription = getString(R.string.settings_open_category, title)
            background = android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(RIPPLE),
                ColorDrawable(if (selected) cockpitTone(galleryBase(), fill, .20f) else Color.TRANSPARENT),
                null,
            )
            setPaddingRelative(0, 0, dp(6), 0)
            addView(View(this@DiPlayActivity).apply {
                background = GradientDrawable().apply {
                    setColor(if (selected) editorialGalleryAccent() else Color.TRANSPARENT)
                    cornerRadius = dp(2).toFloat()
                }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(3), dp(28)).apply { marginEnd = dp(10) })
            addView(ImageView(this@DiPlayActivity).apply {
                setImageResource(settingsCategoryIcon(category))
                imageTintList = ColorStateList.valueOf(if (selected) ACCENT else MUTED)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(21), dp(21)).apply { marginEnd = dp(12) })
            addView(label(title, 16, ink, selected,
                centreGlyphs = usesChineseGlyphAlignment(resources.configuration.locales[0].language, title)),
                LinearLayout.LayoutParams(0, -2, 1f))
            setOnClickListener {
                openSettingsCategory(category)
            }
        }
    }

    private fun settingsCategoryIcon(category: SettingsCategory): Int = when (category) {
        SettingsCategory.OVERVIEW -> R.drawable.ic_dp_overview
        SettingsCategory.CONNECTION -> R.drawable.ic_dp_connection
        SettingsCategory.DISPLAY -> R.drawable.ic_dp_display
        SettingsCategory.AUDIO -> R.drawable.ic_dp_audio
        SettingsCategory.CLUSTER -> R.drawable.ic_dp_dashboard
        SettingsCategory.CLIMATE -> R.drawable.ic_dc_fan
        SettingsCategory.NAVIGATION -> R.drawable.ic_dp_navigation
        SettingsCategory.VEHICLE -> R.drawable.ic_dp_car
        SettingsCategory.DIAGNOSTICS -> R.drawable.ic_dp_diagnostics
        SettingsCategory.ADVANCED -> R.drawable.ic_dp_advanced
        SettingsCategory.APPEARANCE -> R.drawable.ic_dp_night
        SettingsCategory.LANGUAGE -> R.drawable.ic_dp_language
        SettingsCategory.ABOUT -> R.drawable.ic_dp_about
    }

    private fun settingsCategoryTitle(category: SettingsCategory): String = getString(when (category) {
        SettingsCategory.OVERVIEW -> R.string.settings_overview
        SettingsCategory.CONNECTION -> R.string.connection
        SettingsCategory.DISPLAY -> R.string.settings_display
        SettingsCategory.AUDIO -> R.string.audio
        SettingsCategory.CLUSTER -> R.string.settings_cluster
        SettingsCategory.CLIMATE -> R.string.settings_climate
        SettingsCategory.NAVIGATION -> R.string.settings_navigation
        SettingsCategory.VEHICLE -> R.string.settings_vehicle
        SettingsCategory.DIAGNOSTICS -> R.string.diagnostics
        SettingsCategory.ADVANCED -> R.string.settings_advanced
        SettingsCategory.APPEARANCE -> R.string.settings_appearance
        SettingsCategory.LANGUAGE -> R.string.language_section_title
        SettingsCategory.ABOUT -> R.string.about
    })

    private fun settingsCategoryContent(content: LinearLayout) {
        when (settingsCategory) {
            SettingsCategory.OVERVIEW -> settingsOverview(content)
            SettingsCategory.CONNECTION -> connectionSettings(content)
            SettingsCategory.DISPLAY -> displaySettings(content)
            SettingsCategory.AUDIO -> audioSettings(content)
            SettingsCategory.CLUSTER -> {
                settingsPageTitle(content, getString(R.string.settings_cluster), getString(R.string.settings_cluster_summary))
                content.addView(button(getString(R.string.di_connect_themes), true) { page = "themes"; render() },
                    LinearLayout.LayoutParams(-1, dp(56)).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
                renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.CLUSTER))
            }
            SettingsCategory.CLIMATE -> {
                settingsPageTitle(content, getString(R.string.settings_climate), getString(R.string.settings_climate_summary))
                renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.CLIMATE))
            }
            SettingsCategory.NAVIGATION -> navigationSettings(content)
            SettingsCategory.VEHICLE -> vehicleSettings(content)
            SettingsCategory.DIAGNOSTICS -> diagnosticsSettings(content)
            SettingsCategory.ADVANCED -> advancedSettings(content)
            SettingsCategory.APPEARANCE -> {
                settingsPageTitle(content, getString(R.string.settings_appearance), getString(R.string.settings_appearance_summary))
                renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.APPEARANCE))
            }
            SettingsCategory.LANGUAGE -> {
                settingsPageTitle(content, getString(R.string.language_section_title), getString(R.string.settings_language_summary))
                renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.LANGUAGE))
            }
            SettingsCategory.ABOUT -> about(content)
        }
    }

    private fun settingsOverview(content: LinearLayout) {
        settingsPageTitle(content, getString(R.string.settings_overview), getString(R.string.settings_overview_subtitle))
        val readiness = card().apply {
            background = settingsPanel(highlighted = true)
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        readinessCard = readiness
        renderedReadiness = null
        refreshReadiness()
        content.addView(readiness, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
        content.addView(startAction(getString(R.string.setup_guide), false) { openSetupGuide(fromSettings = true) },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        content.addView(label(getString(R.string.setup_guide_description), 14, MUTED).apply {
            setPadding(0, 0, 0, dp(20))
        })

        val destinations = listOf(
            SettingsCategory.CONNECTION to R.string.settings_connection_summary,
            SettingsCategory.DISPLAY to R.string.settings_display_summary,
            SettingsCategory.AUDIO to R.string.settings_audio_summary,
            SettingsCategory.CLUSTER to R.string.settings_cluster_summary,
            SettingsCategory.CLIMATE to R.string.settings_climate_summary,
            SettingsCategory.APPEARANCE to R.string.settings_appearance_summary,
            SettingsCategory.NAVIGATION to R.string.settings_navigation_summary,
            SettingsCategory.VEHICLE to R.string.settings_vehicle_summary,
            SettingsCategory.LANGUAGE to R.string.settings_language_summary,
            SettingsCategory.ABOUT to R.string.about_diplay,
            SettingsCategory.DIAGNOSTICS to R.string.settings_diagnostics_summary,
            SettingsCategory.ADVANCED to R.string.settings_advanced_subtitle,
        )
        val categoryGap = dp(SETTINGS_BLOCK_GAP_DP)
        val twoColumns = pairedSettings
        if (twoColumns) {
            val columns = row().apply { gravity = Gravity.TOP }
            val setup = column()
            setup.addView(settingsSectionHeading(R.string.settings_your_setup))
            destinations.forEach { item ->
                setup.addView(settingsSummaryCard(item.first, getString(item.second)),
                    LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = categoryGap })
            }
            columns.addView(setup, LinearLayout.LayoutParams(0, -2, 1f))
            columns.addView(space(14), LinearLayout.LayoutParams(dp(14), 1))
            val quick = column()
            quick.addView(settingsSectionHeading(R.string.settings_quick_settings))
            quick.addView(quickSettingsCard())
            columns.addView(quick, LinearLayout.LayoutParams(0, -2, 1f))
            content.addView(columns, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
        } else {
            content.addView(settingsSectionHeading(R.string.settings_your_setup))
            destinations.forEach { item ->
                content.addView(settingsSummaryCard(item.first, getString(item.second)),
                    LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = categoryGap })
            }
            content.addView(settingsSectionHeading(R.string.settings_quick_settings).apply { setPadding(0, dp(10), 0, dp(8)) })
            content.addView(quickSettingsCard(), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
        }

        renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.OVERVIEW))
    }

    private fun currentReadiness() = SettingsReadiness.of(
        setupError = setupError != null,
        active = CarPlayBackgroundSession.active,
        running = CarPlayBackgroundSession.hasSession(),
        wireless = AirPlayPersistence.loadWirelessEnabled(this),
        phoneChosen = DiPlayPreferences.phoneAddress(this) != null,
        hotspotSetupNeeded = AirPlayPersistence.loadWirelessHotspotMode(this) == WirelessHotspotMode.MANUAL &&
            carHotspotDetailsMissing(),
    )

    private fun refreshReadiness() {
        val card = readinessCard ?: return
        val state = currentReadiness()
        if (state == renderedReadiness) return
        renderedReadiness = state
        card.removeAllViews()
        val title = getString(when (state) {
            SettingsReadiness.SETUP_ERROR, SettingsReadiness.HOTSPOT_SETUP -> R.string.setup_needs_attention
            SettingsReadiness.CONNECTED -> R.string.carplay_connected
            SettingsReadiness.CONNECTING -> R.string.connecting_to_your_iphone
            SettingsReadiness.CHOOSE_IPHONE -> R.string.settings_choose_iphone_title
            SettingsReadiness.READY_WIRELESS, SettingsReadiness.READY_USB -> R.string.ready
        })
        val detail = when (state) {
            SettingsReadiness.SETUP_ERROR -> setupError.orEmpty()
            SettingsReadiness.HOTSPOT_SETUP -> getString(R.string.save_the_name_and_password_from_the_car_s_hotspot_settings)
            SettingsReadiness.CONNECTED -> getString(R.string.settings_ready_connected)
            SettingsReadiness.CONNECTING -> getString(R.string.settings_connecting_description)
            SettingsReadiness.CHOOSE_IPHONE -> getString(R.string.settings_choose_iphone_description)
            SettingsReadiness.READY_WIRELESS -> getString(R.string.settings_ready_wireless, DiPlayPreferences.phoneName(this))
            SettingsReadiness.READY_USB -> getString(R.string.settings_ready_usb)
        }
        val tint = when {
            state.needsAction -> WARNING
            state == SettingsReadiness.CONNECTED -> READY
            else -> TEXT
        }
        card.addView(label(title, 22, tint, true))
        card.addView(label(detail, 15, MUTED).apply { setPadding(0, dp(6), 0, 0) })
        when (state) {
            SettingsReadiness.CHOOSE_IPHONE -> card.addView(startAction(getString(R.string.settings_choose_iphone_action), true) {
                choosePhone()
            }, homeConnectionAction(12))
            SettingsReadiness.SETUP_ERROR, SettingsReadiness.HOTSPOT_SETUP -> card.addView(startAction(getString(R.string.open_connection_setup), true) {
                openConnectionSetupFromSettings()
            }, homeConnectionAction(12))
            else -> Unit
        }
    }

    private fun quickSettingsCard(): LinearLayout = card().apply {
        background = settingsPanel()
    }.also(::buildQuickSettings).also(::normalizeSpacing).also(::fitSettingsLabels)

    private fun buildQuickSettings(card: LinearLayout): Unit = card.run {
        toggle(this, getString(R.string.connect_when_diplay_opens),
            getString(R.string.default_connection_description),
            DiPlayPreferences.autoConnect(this@DiPlayActivity)) { DiPlayPreferences.saveAutoConnect(this@DiPlayActivity, it) }
        appearanceControl(this)
        toggle(this, getString(R.string.full_screen), getString(R.string.settings_full_screen_description),
            AirPlayPersistence.loadHideTopBar(this@DiPlayActivity) && AirPlayPersistence.loadHideBottomBar(this@DiPlayActivity)) { enabled ->
            AirPlayPersistence.saveHideTopBar(this@DiPlayActivity, enabled)
            AirPlayPersistence.saveHideBottomBar(this@DiPlayActivity, enabled)
            applyFullscreenMode()
        }
        toggle(this, getString(R.string.report_location_to_iphone),
            "${getString(R.string.location_reporting_reconnects)} ${getString(R.string.sends_precise_android_location_as_carplay_gps_data_when_th)}",
            AirPlayPersistence.loadLocationReportingEnabled(this@DiPlayActivity), save = ::onLocationReportingChanged)
        Unit
    }

    private fun openSettingsCategory(category: SettingsCategory) {
        setSearchKeyboard(settingsSearchBox, false)
        clearSettingsSearchState()
        settingsCategory = category
        render()
    }

    private fun settingsSectionHeading(title: Int) = label(getString(title), 22, TEXT, true).apply {
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
        setPadding(0, 0, 0, dp(10))
    }

    private fun settingsSummaryCard(category: SettingsCategory, summary: String): LinearLayout = card().apply {
        val warning = category == SettingsCategory.ADVANCED
        val tint = if (warning) WARNING else ACCENT
        background = settingsPanel()
        setPadding(dp(12), dp(10), dp(12), dp(10))
        isClickable = true
        isFocusable = true
        foreground = android.graphics.drawable.LayerDrawable(arrayOf(
            android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(RIPPLE), null, null),
            focusRing((settingsPanelRadius() / resources.displayMetrics.density).roundToInt())))
        contentDescription = getString(R.string.settings_open_category, settingsCategoryTitle(category))
        addView(row().apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(context).apply {
                setImageResource(settingsCategoryIcon(category))
                imageTintList = ColorStateList.valueOf(tint)
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(12) })
            addView(column().apply {
                addView(label(settingsCategoryTitle(category), 19, if (warning) WARNING else TEXT, true).apply {
                    typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                })
                addView(label(summary, 15, MUTED).apply { setPadding(0, dp(3), 0, 0) })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(ImageView(this@DiPlayActivity).apply {
                setImageResource(R.drawable.ic_dp_chevron)
                imageTintList = ColorStateList.valueOf(MUTED)
                if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) scaleX = -1f
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginStart = dp(12) })
        })
        setOnClickListener { openSettingsCategory(category) }
    }

    // Reserve room for two readable panels after the rail and page gutters.
    private val pairedSettings: Boolean
        get() = page == "settings" && isExpandedSettingsLayout && resources.configuration.let {
            it.screenWidthDp - SettingsLayoutPolicy.railWidthDp(it.fontScale) - 68 >= 640 * it.fontScale.coerceAtLeast(1f)
        }

    private fun settingsPageTitle(content: LinearLayout, title: String, subtitle: String) {
        val wide = pairedSettings
        val heading = label(title, if (wide) 23 else 22, TEXT, true).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
        }
        val summary = label(subtitle, 15, MUTED)
        val line = if (wide) row().apply { gravity = Gravity.CENTER_VERTICAL; isBaselineAligned = false } else column()
        if (wide) {
            line.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
            summary.gravity = Gravity.END
            line.addView(summary, LinearLayout.LayoutParams(0, -2, 1.7f).apply { marginStart = dp(12) })
        } else {
            line.addView(heading)
            line.addView(summary)
        }
        content.addView(line, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }

    private fun connectionSettings(content: LinearLayout) {
        settingsPageTitle(content, getString(R.string.connection), getString(R.string.settings_connection_summary))
        val sections = SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.CONNECTION)
        if (!pairedSettings) return renderSections(content, sections)
        // Build once, in the usual order. Let the two stacks flow without matching
        // heights: an expanded authentication section must not push Auto controls down.
        val cards = column()
        renderSections(cards, sections)
        val first = column()
        val second = column()
        var left = true
        while (cards.childCount > 0) {
            val panel = cards.getChildAt(0)
            cards.removeViewAt(0)
            (if (left) first else second).addView(panel)
            left = !left
        }
        content.addView(settingsColumns(first, second))
    }

    private fun displaySettings(content: LinearLayout) {
        settingsPageTitle(content, getString(R.string.settings_display), getString(R.string.settings_display_summary))
        renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.DISPLAY))
    }

    private fun nightModeLabels() = CarPlayNightMode.entries.map { mode ->
        getString(when (mode) {
            CarPlayNightMode.SYSTEM -> R.string.carplay_night_system
            CarPlayNightMode.AMBIENT -> R.string.carplay_night_ambient
            CarPlayNightMode.DAY -> R.string.carplay_night_day
            CarPlayNightMode.NIGHT -> R.string.carplay_night_night
            CarPlayNightMode.SCHEDULE -> R.string.carplay_night_schedule
        })
    }

    private fun appearanceControl(parent: LinearLayout) {
        val modes = CarPlayNightMode.entries
        choice(parent, getString(R.string.carplay_night_mode), nightModeLabels(),
            modes.indexOf(AirPlayPersistence.loadCarPlayNightMode(this)), reconnects = false) { index ->
            AirPlayPersistence.saveCarPlayNightMode(this, modes[index])
        }
    }

    private fun audioSettings(content: LinearLayout) {
        settingsPageTitle(content, getString(R.string.audio), getString(R.string.settings_audio_summary))
        renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.AUDIO))
    }

    private fun navigationSettings(content: LinearLayout) {
        settingsPageTitle(content, getString(R.string.settings_navigation), getString(R.string.settings_navigation_summary))
        renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.NAVIGATION))
        // The BYD card is hidden without its receiver; say so instead of leaving a gap.
        if (!BydOutputSettings.available(this)) {
            content.addView(label(getString(R.string.settings_byd_navigation_unavailable), 15, MUTED).apply {
                setPadding(dp(4), 0, dp(4), dp(SETTINGS_BLOCK_GAP_DP))
            })
        }
    }

    private fun vehicleSettings(content: LinearLayout) {
        settingsPageTitle(content, getString(R.string.settings_vehicle), getString(R.string.settings_vehicle_summary))
        renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.VEHICLE))
        section(content, getString(R.string.settings_advanced), R.drawable.ic_dp_advanced) { card ->
            card.addView(label(getString(R.string.settings_vehicle_description), 16, MUTED))
            card.addView(button(getString(R.string.settings_open_advanced), false) {
                settingsCategory = SettingsCategory.ADVANCED
                render()
            }, matchButton(14, 56))
        }
    }

    private fun showSetupObservation() {
        fun idle() = !CarPlayBackgroundSession.hasSession() && !CarPlayBackgroundSession.active &&
            !com.andrerinas.openheadunit.DiConnectAndroidAuto.isConnected(this)
        if (!idle()) {
            toast(getString(R.string.cp_trace_disconnect))
            return
        }
        val trace = SetupObservation.local
        val read = trace.pending()
        appDialogBuilder().setTitle(R.string.cp_setup_trace)
            .setMessage(if (read) R.string.cp_trace_read else R.string.cp_trace_confirm)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.cp_trace_parked) { _, _ ->
                if (!idle()) {
                    toast(getString(R.string.cp_trace_disconnect))
                } else if (read) {
                    trace.consume()?.let { report ->
                        appDialogBuilder().setTitle(R.string.cp_setup_trace).setMessage(report)
                            .setPositiveButton(android.R.string.ok, null).show()
                    }
                } else {
                    trace.arm()?.let { id ->
                        toast(getString(R.string.cp_trace_armed))
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                            { trace.discard(id) }, SetupObservation.RETENTION_MS)
                    }
                }
            }.show()
    }

    private fun diagnosticsSettings(content: LinearLayout) {
        settingsPageTitle(content, getString(R.string.diagnostics), getString(R.string.settings_diagnostics_summary))
        renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.DIAGNOSTICS))
    }

    internal data class SettingsSearchResult(val title: String, val category: SettingsCategory)

    // Renders every category into a detached view and records what the builders label.
    // render() afterwards replaces every widget reference those detached builds assigned.
    // ponytail: indexes the default state only; controls behind an expander (vehicle data) are not found.
    private fun buildSettingsSearchIndex(): List<SettingsSearchResult> {
        val selected = settingsCategory
        // Category names first, so a card that only links to a category cannot claim its name.
        val index = SettingsCategory.entries.associateByTo(linkedMapOf(), ::settingsCategoryTitle)
        try {
            for (category in SettingsCategory.entries.filter { it != SettingsCategory.OVERVIEW } + SettingsCategory.OVERVIEW) {
                settingsCategory = category
                val titles = mutableListOf(settingsCategoryTitle(category))
                searchIndexSink = titles
                settingsCategoryContent(column())
                titles.forEach { index.putIfAbsent(it, category) }
            }
        } finally {
            searchIndexSink = null
            settingsCategory = selected
        }
        render()
        return index.map { SettingsSearchResult(it.key, it.value) }
    }

    private fun searchSettings(index: List<SettingsSearchResult>, query: String): List<SettingsSearchResult> {
        val words = query.trim().lowercase(Locale.getDefault()).split(Regex("\\s+")).filter(String::isNotEmpty)
        if (words.isEmpty()) return emptyList()
        return index.filter { result ->
            val haystack = "${result.title} ${settingsCategoryTitle(result.category)}".lowercase(Locale.getDefault())
            words.all(haystack::contains)
        }
    }

    private fun openSearchResult(result: SettingsSearchResult) {
        setSearchKeyboard(settingsSearchBox, false)
        clearSettingsSearchState()
        openSettingsCategory(result.category)
        val scroll = rootScroll ?: return
        val match = descendants(scroll).filterIsInstance<TextView>().firstOrNull {
            it.text.toString() == result.title || it.text.startsWith(result.title + VALUE_SEPARATOR)
        } ?: return
        val target = generateSequence<View>(match) { it.parent as? View }.firstOrNull { it.isClickable } ?: match
        scroll.doOnLayout {
            var top = 0
            var view: View? = target
            while (view != null && view !== scroll) { top += view.top; view = view.parent as? View }
            scroll.smoothScrollTo(0, (top - dp(24)).coerceAtLeast(0))
            target.requestFocus()
            target.isPressed = true
            handler.postDelayed({ target.isPressed = false }, SEARCH_HIGHLIGHT_MILLIS)
        }
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
    }

    /**
     * The settings header search box; matches drop down under it as the driver types.
     * The index is built before expanding the field, so typing keeps the same editor
     * and keyboard input connection.
     */
    private fun settingsSearchField(compact: Boolean): EditText = SettingsSearchEditText(this).apply {
        settingsSearchBox = this
        setSingleLine()
        hint = getString(R.string.settings_search_hint)
        contentDescription = getString(R.string.settings_search)
        textSize = if (compact) 16f else 18f
        setTextColor(TEXT)
        setHintTextColor(MUTED)
        // The editor scrolls long text sideways and its drawing canvas scrolls with it, but Android
        // draws the background unscrolled. The icon and focus ring live there, so they stay put
        // without compensating for scroll or for the text's vertical centring.
        val iconSize = headerIconSize(compact)
        val icon = getDrawable(R.drawable.ic_dp_search)?.mutate()?.apply { setTint(MUTED) }
        background = android.graphics.drawable.LayerDrawable(
            listOfNotNull(buttonShape(BUTTON, BORDER), icon, buttonFocusRing()).toTypedArray(),
        ).apply {
            if (icon != null) {
                setLayerGravity(1, Gravity.START or Gravity.CENTER_VERTICAL)
                setLayerSize(1, iconSize, iconSize)
                setLayerInsetRelative(1, dp(16), 0, 0, 0)
            }
        }
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        includeFontPadding = false
        setPaddingRelative(dp(16) + if (icon != null) iconSize + dp(10) else 0, 0, dp(16), 0)
        inputType = android.text.InputType.TYPE_CLASS_TEXT
        // Landscape head units would otherwise cover the results with a full-screen editor.
        imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        // Touch focus waits for a tap, so opening settings never focuses the box or raises the keyboard.
        isFocusableInTouchMode = settingsSearchRestoreFocus
        setText(settingsSearchQuery)
        setSelection(text.length)
        setOnClickListener {
            if (!isFocusableInTouchMode) {
                isFocusableInTouchMode = true
                requestFocus()
                setSearchKeyboard(this, true)
            }
            showSettingsSearchResults()
        }
        setOnFocusChangeListener { _, focused -> if (focused) showSettingsSearchResults() }
        setOnEditorActionListener { _, actionId, event ->
            val search = actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH ||
                event?.keyCode == KeyEvent.KEYCODE_ENTER
            if (!search) return@setOnEditorActionListener false
            if (event == null || event.action == KeyEvent.ACTION_DOWN) settingsSearchResults().firstOrNull()?.let(::openSearchResult)
            true
        }
        doAfterTextChanged { onSettingsSearchChanged(this) }
        // The keyboard resizes the window, not this field, so follow window layouts. A listener added
        // here would join the window's observer and outlive every rebuilt field; register it only
        // while this field is attached.
        val followWindow = android.view.ViewTreeObserver.OnGlobalLayoutListener {
            if (settingsSearchBox === this && settingsSearchPopup?.isShowing == true) {
                positionSettingsSearchResults(this, settingsSearchPopup!!)
            }
        }
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = view.viewTreeObserver.addOnGlobalLayoutListener(followWindow)
            override fun onViewDetachedFromWindow(view: View) = view.viewTreeObserver.removeOnGlobalLayoutListener(followWindow)
        })
        if (settingsSearchRestoreFocus) {
            settingsSearchRestoreFocus = false
            post {
                if (settingsSearchBox !== this) return@post
                requestFocus()
                setSearchKeyboard(this, true)
                showSettingsSearchResults()
            }
        }
    }

    private fun onSettingsSearchChanged(box: EditText) {
        if (box !== settingsSearchBox) return
        settingsSearchQuery = box.text.toString()
        if (settingsSearchQuery.isEmpty()) {
            // Keep this search's index when the query is cleared. Closing search invalidates it.
            settingsSearchPopup?.dismiss()
            return
        }
        if (settingsSearchIndex != null) {
            showSettingsSearchResults()
            return
        }
        if (settingsSearchIndexing) return
        settingsSearchIndexing = true
        // Not from inside the text watcher: indexing replaces this box.
        handler.post {
            settingsSearchIndexing = false
            if (page != "settings" || settingsSearchQuery.isEmpty() || settingsSearchIndex != null) return@post
            settingsSearchRestoreFocus = true
            settingsSearchIndex = buildSettingsSearchIndex()
        }
    }

    private fun settingsSearchResults(): List<SettingsSearchResult> =
        settingsSearchIndex?.let { searchSettings(it, settingsSearchQuery) }.orEmpty()

    private fun showSettingsSearchResults() {
        val box = settingsSearchBox ?: return
        if (settingsSearchIndex == null || settingsSearchQuery.isBlank() || !box.isAttachedToWindow) {
            settingsSearchPopup?.dismiss()
            return
        }
        val results = settingsSearchResults()
        val list = column().apply { setPadding(dp(8), dp(8), dp(8), dp(8)) }
        if (results.isEmpty()) {
            list.addView(label(getString(R.string.settings_search_empty), 15, MUTED).apply {
                setPadding(dp(12), dp(12), dp(12), dp(12))
            })
        }
        results.forEach { list.addView(settingsSearchRow(it)) }
        val existing = settingsSearchPopup?.takeIf { it.isShowing }
        val scroll = (existing?.contentView as? ScrollView) ?: ScrollView(this)
        scroll.removeAllViews()
        scroll.addView(list)
        if (existing != null) {
            positionSettingsSearchResults(box, existing)
            return
        }
        settingsSearchPopup = PopupWindow(scroll, box.width, 0, false).apply {
            setBackgroundDrawable(rounded(SURFACE, BORDER))
            elevation = dp(8).toFloat()
            // Tapping elsewhere closes the list and keeps the query; tapping the box reopens it.
            isOutsideTouchable = true
            inputMethodMode = PopupWindow.INPUT_METHOD_NEEDED
            // The list is placed in screen coordinates. Android 10 made this call public; before it the
            // same switch is setLayoutInScreenEnabled, and calling the new name stops the app.
            if (Build.VERSION.SDK_INT >= 29) setIsLaidOutInScreen(true)
            else runCatching {
                PopupWindow::class.java.getMethod("setLayoutInScreenEnabled", Boolean::class.javaPrimitiveType)
                    .invoke(this, true)
            }
            positionSettingsSearchResults(box, this)
        }
    }

    private fun positionSettingsSearchResults(box: EditText, popup: PopupWindow) {
        val visible = android.graphics.Rect()
        box.getWindowVisibleDisplayFrame(visible)
        val location = IntArray(2)
        box.getLocationOnScreen(location)
        val top = location[1] + box.height + dp(SETTINGS_SEARCH_RESULTS_GAP_DP)
        val width = minOf(box.width, visible.width())
        val footer = box.rootView.findViewWithTag<View>("settings-navigation")
        if (footer != null && footer.isLaidOut) {
            val origin = IntArray(2)
            footer.getLocationOnScreen(origin)
            if (origin[1] > top) visible.bottom = minOf(visible.bottom, origin[1])
        }
        val maxHeight = minOf(
            visible.bottom - top,
            dp(if (resources.configuration.screenHeightDp < 600)
                SETTINGS_SEARCH_RESULTS_SHORT_HEIGHT_DP else SETTINGS_SEARCH_RESULTS_HEIGHT_DP),
        )
        // Never let Android flip the list above its anchor and cover the field.
        if (width <= 0 || maxHeight <= 0) {
            popup.dismiss()
            return
        }
        val left = location[0].coerceIn(visible.left, visible.right - width)
        val content = popup.contentView
        content.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST))
        val height = content.measuredHeight.coerceIn(1, maxHeight)
        if (popup.isShowing) {
            popup.update(left, top, width, height)
        } else {
            popup.width = width
            popup.height = height
            popup.showAtLocation(box.rootView, Gravity.TOP or Gravity.LEFT, left, top)
        }
    }

    private fun settingsSearchRow(result: SettingsSearchResult): View = column().apply {
        val category = settingsCategoryTitle(result.category)
        isClickable = true
        isFocusable = true
        contentDescription = "${result.title}, $category"
        foreground = android.graphics.drawable.LayerDrawable(arrayOf(
            android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(RIPPLE), null, null), focusRing(12)))
        minimumHeight = dp(56)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(8), dp(12), dp(8))
        addView(label(result.title, 17, TEXT, true))
        addView(label(category, 13, MUTED))
        setOnClickListener { openSearchResult(result) }
    }

    private fun closeSettingsSearch() {
        val box = settingsSearchBox
        setSearchKeyboard(box, false)
        clearSettingsSearchState()
        box?.clearFocus()
        render()
        descendants(window.decorView).firstOrNull { it.tag == SETTINGS_SEARCH_BUTTON_TAG }?.requestFocus()
    }

    private fun clearSettingsSearchState() {
        settingsSearchQuery = ""
        settingsSearchExpanded = false
        settingsSearchIndex = null
        settingsSearchRestoreFocus = false
        settingsSearchPopup?.dismiss()
    }

    private fun setSearchKeyboard(view: View?, show: Boolean) {
        view ?: return
        val keyboard = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        if (show) keyboard.showSoftInput(view, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        else keyboard.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun advancedSettings(content: LinearLayout) {
        settingsPageTitle(content, getString(R.string.settings_advanced), getString(R.string.settings_advanced_subtitle))
        val caution = card().apply {
            addView(label(getString(R.string.settings_advanced_caution_title), 18, WARNING, true))
            addView(label(getString(R.string.settings_advanced_caution_description), 14, MUTED).apply {
                setPadding(0, dp(6), 0, 0)
            })
        }
        content.addView(caution, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
        renderSections(content, SettingsInformationArchitecture.sectionsByCategory.getValue(SettingsCategory.ADVANCED))
        advancedVehicleDataSettings(content)
    }

    private fun advancedVehicleDataSettings(content: LinearLayout) {
        section(content, getString(R.string.settings_vehicle), R.drawable.ic_dp_dashboard) { card ->
            card.addView(button(getString(if (bydVehicleAdvancedExpanded)
                R.string.hide_advanced_vehicle_data else R.string.advanced_vehicle_data), false) {
                bydVehicleAdvancedExpanded = !bydVehicleAdvancedExpanded
                render()
            }, matchButton(0, 56))
            if (bydVehicleAdvancedExpanded) {
                advancedVehicleData(card)
                if (!BydOutputSettings.available(this)) clusterSongSwitch(card)
            }
        }
    }

    private fun renderSections(
        content: LinearLayout,
        sections: Set<SettingsSection>,
    ) {
        val previous = settingsSectionFilter
        settingsSectionFilter = sections
        try {
            allSettingsSections(content)
        } finally {
            settingsSectionFilter = previous
        }
    }

    private fun allSettingsSections(content: LinearLayout) {
        filteredSection(content, SettingsSection.CARPLAY_CONTROLS,
            getString(R.string.carplay_controls), R.drawable.ic_dp_controls) { card ->
            val gestureFingers = listOf(0, 2, 3, 4)
            choice(card, getString(R.string.settings_gesture_fingers_label),
                gestureFingers.map { if (it == 0) getString(R.string.settings_gesture_disabled) else getString(R.string.settings_gesture_fingers_option, it) },
                gestureFingers.indexOf(AirPlayPersistence.loadSettingsGestureFingers(this)).coerceAtLeast(0),
                reconnects = false) {
                AirPlayPersistence.saveSettingsGestureFingers(this, gestureFingers[it])
            }
            card.addView(label(getString(R.string.settings_gesture_fingers_hint), 14, MUTED).apply {
                setPadding(0, dp(10), 0, 0)
            })
            toggle(card, getString(R.string.right_hand_drive), getString(R.string.place_carplay_s_controls_closer_to_the_driver), AirPlayPersistence.loadRightHandDrive(this)) { AirPlayPersistence.saveRightHandDrive(this, it); markReconnectNeeded() }
        }
        filteredSection(content, SettingsSection.WHEEL_KEYS,
            getString(R.string.settings_wheel_keys), R.drawable.ic_dp_controls, ::wheelKeysSettings)
        filteredSection(content, SettingsSection.ANDROID_AUTO,
            getString(R.string.settings_di_connect_android_auto), R.drawable.ic_dp_connection) { card ->
            card.addView(label(getString(R.string.settings_di_connect_android_auto_description), 16, MUTED))
            val phone = com.andrerinas.openheadunit.DiConnectAndroidAuto.phoneName(this) ?: getString(R.string.settings_di_connect_aa_phone_none)
            card.addView(button("${getString(R.string.settings_di_connect_aa_phone)} · $phone", false) {
                chooseAndroidAutoPhone(connectAfter = false)
            }, matchButton(12, 60))
            card.addView(button(getString(R.string.settings_di_connect_aa_advanced), false) {
                com.andrerinas.openheadunit.DiConnectAndroidAuto.openAdvancedSettings(this)
            }, matchButton(12, 60))
            card.addView(space(12))
            toggle(card, getString(R.string.settings_aa_hud_remaining_distance),
                getString(R.string.settings_aa_hud_remaining_distance_description),
                AndroidAutoHudLayout.showRemainingDistance(AndroidAutoHudLayout.preferences(this))) {
                AndroidAutoHudLayout.saveShowRemainingDistance(this, it)
            }
        }
        filteredSection(content, SettingsSection.CONNECTION_SETUP,
            getString(R.string.connection_setup), R.drawable.ic_dp_connection) { card ->
            card.addView(label(getString(R.string.choose_how_to_connect_follow_the_setup_steps_and_save_your), 16, MUTED))
            card.addView(button(getString(R.string.open_connection_setup), false, ::openConnectionSetupFromSettings), matchButton(12, 60))
            card.addView(space(12))
            // Also here, not only in the CarPlay menu: with the CH341 removed CarPlay cannot connect,
            // so that menu could not be reached to switch back (#696).
            val mfiTargets = listOf(MfiTarget.LOCAL, MfiTarget.USB_CH341)
            val storedMfiTarget = AirPlayPersistence.loadMfiTarget(this)
            if (storedMfiTarget in mfiTargets) {
                choice(card, getString(R.string.mfi_certificate_signing_target), listOf(
                    getString(R.string.local_offline),
                    getString(R.string.usb_ch341),
                ), mfiTargets.indexOf(storedMfiTarget)) { index ->
                    val target = mfiTargets[index]
                    AirPlayPersistence.saveMfiTarget(this, target)
                    setupError = runCatching { DiPlayBootstrap.ensure(this, target) }.exceptionOrNull()?.let {
                        android.util.Log.e("DiPlaySetup", "CarPlay authentication could not be loaded", it)
                        getString(R.string.setup_error_auth)
                    }
                }
                card.addView(label(getString(R.string.settings_mfi_target_description), 14, MUTED))
            }
            if (storedMfiTarget == MfiTarget.LOCAL) {
                card.addView(space(12))
                card.addView(label(getString(R.string.settings_auth_import_title), 16, ACCENT, bold = true))
                val installed = AuthenticationImport.installed(this)
                card.addView(label(getString(
                    if (installed) R.string.settings_auth_status_installed else R.string.settings_auth_status_missing),
                    14, if (installed) MUTED else WARNING))
                card.addView(button(getString(R.string.settings_auth_import_files), !installed) {
                    launchAuthPicker { authFilesPicker.launch(arrayOf("*/*")) }
                }, matchButton(10, 60))
                card.addView(button(getString(R.string.settings_auth_import_apk), false) {
                    launchAuthPicker { authApkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) }
                }, matchButton(10, 60))
                card.addView(label(getString(R.string.settings_auth_import_description), 14, MUTED).apply { setPadding(0, dp(10), 0, 0) })
            }
        }
        pairedSection(content, SettingsSection.DIAGNOSTICS,
            getString(R.string.diagnostics), R.drawable.ic_dp_diagnostics) { card, storage ->
            exportButton = button(if (exportInProgress) getString(R.string.saving_report) else getString(R.string.save_diagnostic_report), false) {
                saveReportToDownloads()
            }.apply { isEnabled = !exportInProgress }
            card.addView(exportButton, matchButton(10, 60))
            card.addView(button(getString(R.string.cp_setup_trace), false) {
                showSetupObservation()
            }, matchButton(10, 60))
            if (H7FuelDoorSide.leftForBuild()) {
                card.addView(button(getString(R.string.h7_power_capture), false) {
                    appDialogBuilder().setTitle(getString(R.string.h7_power_capture))
                        .setMessage(getString(R.string.h7_power_capture_message))
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            if (H7DisplayPowerEvidence.start(this@DiPlayActivity)) toast(getString(R.string.h7_power_capture_started))
                        }
                        .setNegativeButton(android.R.string.cancel, null).show()
                }.apply { isEnabled = !H7DisplayPowerEvidence.isRunning() }, matchButton(10, 60))
            }
            card.addView(button(getString(R.string.haval_connection_report), false) {
                showHavalConnectionReport()
            }, matchButton(10, 60))
            storage.addView(button(getString(R.string.choose_save_location), false) { chooseReportDestination() }, matchButton(10, 60))
            storage.addView(button(getString(R.string.settings_report_on_phone), false) { openBackup(SettingsCategory.DIAGNOSTICS) }, matchButton(10, 60))
            val destination = getString(R.string.reports_save_to_downloads_diplay)
            storage.addView(label(destination + getString(R.string.nothing_is_sent_automatically_protocol_payloads_and_creden), 14, MUTED).apply { setPadding(0, dp(12), 0, 0) })
            toggle(storage, getString(R.string.settings_fps_counter), getString(R.string.settings_fps_counter_description),
                AirPlayPersistence.loadFpsCounter(this)) { AirPlayPersistence.saveFpsCounter(this, it) }
        }
        filteredSection(content, SettingsSection.AUTOMATIC_CONNECTION,
            getString(R.string.automatic_connection), R.drawable.ic_dp_automation) { card ->
            toggle(card, getString(R.string.connect_when_diplay_opens), getString(R.string.default_connection_description), DiPlayPreferences.autoConnect(this)) { DiPlayPreferences.saveAutoConnect(this, it) }
            choice(card, getString(R.string.settings_di_connect_open_with), listOf(getString(R.string.di_connect_android_auto), getString(R.string.carplay)),
                if (com.andrerinas.openheadunit.DiConnectAndroidAuto.opensWithCarPlay(this)) 1 else 0, reconnects = false) { index -> com.andrerinas.openheadunit.DiConnectAndroidAuto.saveOpensWithCarPlay(this, index == 1) }
            toggle(card, getString(R.string.connect_when_iphone_bluetooth_connects),
                getString(R.string.connect_when_iphone_bluetooth_connects_description),
                DiPlayPreferences.connectOnPhoneBluetooth(this)) { enabled ->
                DiPlayPreferences.saveConnectOnPhoneBluetooth(this, enabled)
                if (enabled && Build.VERSION.SDK_INT >= 31 &&
                    checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    bluetoothAutoConnectPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else if (enabled && DiPlayPreferences.phoneAddress(this) == null) choosePhone()
            }
            val connectionModes = DefaultConnectionMode.entries
            choice(card, getString(R.string.default_connection_mode), listOf(
                getString(R.string.default_connection_last_used),
                getString(R.string.default_connection_wireless),
                getString(R.string.default_connection_usb)
            ), connectionModes.indexOf(DiPlayPreferences.defaultConnectionMode(this)), reconnects = false) {
                DiPlayPreferences.saveDefaultConnectionMode(this, connectionModes[it])
            }
            adbToggle(card, R.string.open_after_the_car_starts,
                R.string.availability_depends_on_your_head_unit_s_startup_settings,
                read = { AirPlayPersistence.loadAutoStartOnBoot(this) },
                needsAdb = { CarHotspotSettings.enabled(this) &&
                    AirPlayPersistence.loadWirelessHotspotMode(this) == WirelessHotspotMode.MANUAL },
                permissions = { listOf(CarHotspotSetup.Permission.BOOT_LAUNCH) }) {
                AirPlayPersistence.saveAutoStartOnBoot(this, it)
            }
            val autoConfirmActive = UsbPermissionSetup.Permission.ACCESSIBILITY.granted(this)
            toggle(
                card,
                getString(R.string.usb_auto_confirm_title),
                getString(R.string.usb_auto_confirm_subtitle),
                autoConfirmActive,
            ) { enabled ->
                if (enabled) promptEnableUsbAutoConfirm()
                else {
                    if (!UsbAutoConfirmService.openSettings(this)) toast(getString(R.string.wheel_keys_no_settings))
                    render()
                }
            }
            if (!autoConfirmActive) {
                card.addView(
                    button(
                        getString(R.string.btn_auto_apply_permissions),
                        true,
                    ) {
                        autoApplyPermissions()
                    },
                    matchButton(8, 54),
                )
            } else {
                card.addView(label(getString(R.string.usb_auto_confirm_active_hint), 14, READY).apply {
                    setPadding(0, dp(4), 0, dp(8))
                })
            }
            card.addView(button(getString(R.string.boot_start_repair), false) { repairBootStart() }, matchButton(6, 56))
            card.addView(label(getString(R.string.boot_start_repair_desc), 14, MUTED).apply { setPadding(0, dp(8), 0, dp(6)) })
            card.addView(button(chooseIphoneTitle(), false) { choosePhone() }, matchButton(12, 60))
        }
        filteredSection(content, SettingsSection.USB_CONNECTION,
            getString(R.string.settings_usb_connection), R.drawable.ic_dp_connection) { card ->
            val currents = UsbChargingCurrent.entries
            choice(card, getString(R.string.settings_usb_charging), listOf(
                getString(R.string.settings_usb_charging_normal),
                getString(R.string.settings_usb_charging_reduced),
                getString(R.string.settings_usb_charging_low),
            ), currents.indexOf(AirPlayPersistence.loadUsbChargingCurrent(this)), reconnects = false) {
                AirPlayPersistence.saveUsbChargingCurrent(this, currents[it])
                if (!AirPlayPersistence.loadWirelessEnabled(this)) markReconnectNeeded()
            }
            card.addView(label(getString(R.string.settings_usb_charging_description), 14, MUTED))
        }
        if (settingsSectionFilter?.contains(SettingsSection.BYD_ADB) != false) bydAdbSettings(content)
        pairedSection(content, SettingsSection.DISPLAY_AND_PERFORMANCE,
            getString(R.string.display_and_performance), R.drawable.ic_dp_display) { card, layout ->
            val nightModes = CarPlayNightMode.entries
            val nightMode = AirPlayPersistence.loadCarPlayNightMode(this)
            val ambientControls = column().apply {
                visibility = if (nightMode == CarPlayNightMode.AMBIENT) View.VISIBLE else View.GONE
            }
            val scheduleControls = column().apply {
                visibility = if (nightMode == CarPlayNightMode.SCHEDULE) View.VISIBLE else View.GONE
            }
            choice(
                card,
                getString(R.string.carplay_night_mode),
                nightModeLabels(),
                nightModes.indexOf(nightMode),
                reconnects = false,
            ) { index ->
                AirPlayPersistence.saveCarPlayNightMode(this, nightModes[index])
                ambientControls.visibility = if (nightModes[index] == CarPlayNightMode.AMBIENT) View.VISIBLE else View.GONE
                scheduleControls.visibility = if (nightModes[index] == CarPlayNightMode.SCHEDULE) View.VISIBLE else View.GONE
                handler.post(::checkForAppearanceChange)
            }
            val sentenceSeparator = if (resources.configuration.locales[0].language == "zh") "" else " "
            card.addView(label(getString(R.string.carplay_night_hint) + sentenceSeparator +
                getString(R.string.carplay_night_time_note), 14, MUTED).apply {
                setPadding(0, 0, 0, dp(18))
            })
            ambientControls.addView(label(getString(R.string.carplay_night_ambient_hint), 14, MUTED).apply {
                setPadding(0, 0, 0, dp(18))
            })
            ambientLightThresholdControl(ambientControls)
            nightDelaySettingControl(ambientControls, R.string.ambient_delay_title, R.string.ambient_delay_hint,
                0..60, 2, R.string.ambient_delay_summary, { AirPlayPersistence.loadAmbientDelaySeconds(this) },
                save = { AirPlayPersistence.saveAmbientDelaySeconds(this, it) })
            card.addView(ambientControls)
            scheduleControls.addView(label(getString(R.string.carplay_night_schedule_hint), 14, MUTED).apply {
                setPadding(0, 0, 0, dp(18))
            })
            scheduleTimeControl(scheduleControls, start = true)
            scheduleTimeControl(scheduleControls, start = false)
            card.addView(scheduleControls)
            card.addView(button(getString(R.string.picture_adjustments), false) {
                OwnScreenStart.start(this, Intent(this, CarPlayHostActivity::class.java)
                    .putExtra("picture_controls", true).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            }, matchButton(0, 56).apply { bottomMargin = dp(24) })
            carPlaySizeControl(card)
            resolutionSettingControl(
                card, R.string.resolution, R.string.custom_resolution_hint,
                CarPlayDisplayScale.MIN_PERCENT..CarPlayDisplayScale.MAX_PERCENT, 100,
                R.string.custom_resolution_summary,
                { AirPlayPersistence.loadDisplayScalePercent(this) }, reconnects = true,
                save = { AirPlayPersistence.saveDisplayScalePercent(this, it) },
            )
            frameRateControl(card)
            carPlayDockControl(layout)
            addSystemBarControls(
                hideTopBar = AirPlayPersistence.loadHideTopBar(this),
                hideBottomBar = AirPlayPersistence.loadHideBottomBar(this),
                onHideTopBarChanged = { AirPlayPersistence.saveHideTopBar(this, it); applyFullscreenMode() },
                onHideBottomBarChanged = { AirPlayPersistence.saveHideBottomBar(this, it); applyFullscreenMode() },
            ) { label, checked, onChanged ->
                toggle(layout, getString(label), getString(R.string.hide_the_car_s_system_bars_while_carplay_is_open), checked, save = onChanged)
            }
            toggle(layout, getString(R.string.adapt_pip_resolution), getString(R.string.adapt_pip_resolution_description), AirPlayPersistence.loadAdaptPipResolution(this)) {
                AirPlayPersistence.saveAdaptPipResolution(this, it)
            }
            layout.addView(button("${getString(R.string.settings_interface_size)} · ${InterfaceSize.displayName(this, InterfaceSize.preference(this))}", false) {
                InterfaceSize.showPicker(this)
            }, matchButton(12, 60))
            layout.addView(label(getString(R.string.settings_interface_size_hint), 14, MUTED))
            if (!isNaturallyExpandedSettingsLayout) toggle(layout, getString(R.string.settings_force_full_settings),
                getString(R.string.settings_force_full_settings_hint), SettingsLayoutPreferences.forceFull(this)) {
                SettingsLayoutPreferences.saveForceFull(this, it)
                render()
            }
        }
        filteredSection(content, SettingsSection.EXPERIMENTAL_DISPLAY,
            getString(R.string.settings_experimental_display), R.drawable.ic_dp_display) { card ->
            toggle(card, getString(R.string.settings_harman_fullscreen_experimental),
                getString(R.string.settings_harman_fullscreen_experimental_description),
                AirPlayPersistence.loadHarmanFullscreen(this)) { enabled ->
                AirPlayPersistence.saveHarmanFullscreen(this, enabled)
            }
            toggle(card, getString(R.string.split_screen_areas), getString(R.string.split_screen_areas_description),
                SplitScreenSettings.enabled(this)) {
                SplitScreenSettings.setEnabled(this, it)
                markReconnectNeeded()
            }
            toggle(card, getString(R.string.carplay_rotation), getString(R.string.carplay_rotation_description),
                CarPlayRotation.enabled(this)) {
                CarPlayRotation.setEnabled(this, it)
                render()
                markReconnectNeeded()
            }
            toggle(card, getString(R.string.side_panel), getString(R.string.side_panel_description), SidePanelSettings.enabled(this)) {
                SidePanelSettings.setEnabled(this, it)
                markReconnectNeeded()
            }
            if (CarPlayRotation.enabled(this)) {
                val pictures = CarPlayRotation.Picture.entries
                choice(card, getString(R.string.carplay_rotation_picture), listOf(
                    getString(R.string.carplay_rotation_smoother),
                    getString(R.string.carplay_rotation_sharper),
                ), pictures.indexOf(CarPlayRotation.picture(this)), reconnects = false) {
                    CarPlayRotation.setPicture(this, pictures[it])
                    markReconnectNeeded()
                }
            }
        }
        // Opt-in controls that can cost sound or video on some head units.
        filteredSection(content, SettingsSection.ADVANCED_MEDIA,
            getString(R.string.settings_advanced_media), R.drawable.ic_dp_advanced) { card ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && CarHotspotSetup.isBydHeadUnit(this)) {
                toggle(card, getString(R.string.settings_hide_byd_call_popup),
                    getString(R.string.settings_hide_byd_call_popup_description),
                    AirPlayPersistence.loadHideBydCallPopup(this)) {
                    AirPlayPersistence.saveHideBydCallPopup(this, it)
                }
            }
            toggle(card, getString(R.string.efficient_video), getString(R.string.use_hevc_leave_off_for_the_widest_head_unit_compatibility), AirPlayPersistence.loadHevcEnabled(this)) {
                AirPlayPersistence.saveHevcEnabled(this, it)
                markReconnectNeeded()
                render()
            }
            val hevc = AirPlayPersistence.loadHevcEnabled(this)
            val selectedMime = if (hevc) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
            val mtkDecoder = if (hevc && AirPlayPersistence.loadHevcSoftwareDecoderEnabled(this)) null
                else selectedMtkDecoderName(selectedMime)
            if (mtkDecoder != null) {
                toggle(card, getString(R.string.settings_mtk_decoder_tuning),
                    getString(R.string.settings_mtk_decoder_tuning_description, mtkDecoder),
                    AirPlayPersistence.loadMtkDecoderTuning(this)) {
                    AirPlayPersistence.saveMtkDecoderTuning(this, it)
                    markReconnectNeeded()
                }
            }
            toggle(card, getString(R.string.smooth_video), getString(R.string.smooth_video_description),
                AirPlayPersistence.loadSmoothVideo(this)) {
                AirPlayPersistence.saveSmoothVideo(this, it)
                reconnectIfRunning()
            }
            toggle(card, getString(R.string.settings_direct_video_output),
                getString(R.string.settings_direct_video_output_description),
                AirPlayPersistence.loadDirectVideoOutput(this)) {
                AirPlayPersistence.saveDirectVideoOutput(this, it)
                reconnectIfRunning()
            }
            toggle(card, getString(R.string.settings_low_latency_decoder),
                getString(R.string.settings_low_latency_decoder_description),
                AirPlayPersistence.loadLowLatencyDecoder(this)) {
                AirPlayPersistence.saveLowLatencyDecoder(this, it)
                markReconnectNeeded()
            }
            toggle(card, getString(R.string.call_echo_cancellation), getString(R.string.call_echo_cancellation_description),
                AirPlayPersistence.loadCallEchoCancellation(this)) {
                AirPlayPersistence.saveCallEchoCancellation(this, it)
                markReconnectNeeded()
            }
            toggle(card, getString(R.string.call_voice_filter), getString(R.string.call_voice_filter_description),
                AirPlayPersistence.loadCallVoiceFilter(this)) {
                AirPlayPersistence.saveCallVoiceFilter(this, it)
                markReconnectNeeded()
            }
            toggle(card, getString(R.string.phone_audio_route), getString(R.string.phone_audio_route_description),
                BydOutputSettings.phoneAudioRoute(this)) {
                BydOutputSettings.setPhoneAudioRoute(this, it)
                PhoneAudioRoute.settingsChanged(this)
            }
            toggle(card, getString(R.string.phone_audio_route_apps), getString(R.string.phone_audio_route_apps_description),
                BydOutputSettings.phoneAudioRouteApps(this)) {
                BydOutputSettings.setPhoneAudioRouteApps(this, it)
                PhoneAudioRoute.settingsChanged(this)
                // The watcher for other apps' calls needs DiPlay running outside a CarPlay session too, which
                // the accessibility service provides.
                if (it && !WheelKeyService.connected()) {
                    Thread({ WheelKeyService.enableOverAdb(this) }, "diplay-phone-audio-enable").start()
                }
            }
            audioFocusControls(card)
            if (resources.getBoolean(R.bool.config_advanced_audio_channel_mapping)) {
                toggle(card, getString(R.string.advanced_audio_channel_mapping),
                    getString(R.string.use_usage_content_type_routing_instead_of_stream_type),
                    AirPlayPersistence.loadAdvancedAudioChannelMapping(this)) {
                    AirPlayPersistence.saveAdvancedAudioChannelMapping(this, it)
                    markReconnectNeeded()
                }
            }
            toggle(card, getString(R.string.main_buffered_audio), getString(R.string.main_buffered_audio_description),
                AirPlayPersistence.loadMainBufferedAudio(this)) {
                AirPlayPersistence.saveMainBufferedAudio(this, it)
                reconnectIfRunning()
            }
            toggle(card, getString(R.string.settings_speech_without_low_rates), getString(R.string.settings_speech_without_low_rates_description),
                AirPlayPersistence.loadSpeechWithout8And16Khz(this)) {
                AirPlayPersistence.saveSpeechWithout8And16Khz(this, it)
                reconnectIfRunning()
            }
            toggle(card, getString(R.string.settings_car_bluetooth_audio), getString(R.string.settings_car_bluetooth_audio_description),
                AirPlayPersistence.loadCarBluetoothAudio(this)) {
                AirPlayPersistence.saveCarBluetoothAudio(this, it)
                reconnectIfRunning()
            }
        }
        filteredSection(content, SettingsSection.CAR_BUTTON,
            getString(R.string.car_button_in_carplay), R.drawable.ic_dp_car) { card -> carButtonCard = card; carButtonControls(card) }
        pairedSection(content, SettingsSection.AUDIO_ROUTING,
            getString(R.string.audio_routing), R.drawable.ic_dp_audio) { card, playback ->
            mediaChannelControl(card)
            navigationChannelControl(card)
            val gainSlider = overlaySliderRow(
                getString(R.string.settings_navigation_attenuation),
                (com.shilapi.xcertplay.media.NavigationAudioGain.MIN_DB..
                    com.shilapi.xcertplay.media.NavigationAudioGain.MAX_DB).toList(),
                AirPlayPersistence.loadNavigationAudioAttenuationDb(this),
            ) { db -> getString(R.string.settings_navigation_attenuation_value, db) }
            val gainTitle = getString(R.string.settings_navigation_attenuation)
            gainSlider.slider.contentDescription = gainTitle + ": " +
                getString(R.string.settings_navigation_attenuation_value,
                    AirPlayPersistence.loadNavigationAudioAttenuationDb(this))
            gainSlider.onSave = { db ->
                AirPlayPersistence.saveNavigationAudioAttenuationDb(this, db)
                CarPlayBackgroundSession.snapshot()?.sink?.setNavigationAttenuationDb(db)
                gainSlider.slider.contentDescription = gainTitle + ": " +
                    getString(R.string.settings_navigation_attenuation_value, db)
            }
            card.addView(gainSlider)
            card.addView(label(getString(R.string.settings_navigation_attenuation_description), 14, MUTED).apply {
                setPadding(0, dp(SETTINGS_BLOCK_GAP_DP), 0, 0)
            })
            musicBufferChoice(playback, wireless = true)
            musicBufferChoice(playback, wireless = false)
            toggle(playback, getString(R.string.settings_call_speakerphone), getString(R.string.settings_call_speakerphone_description),
                AirPlayPersistence.loadCallSpeakerphone(this)) { AirPlayPersistence.saveCallSpeakerphone(this, it) }
        }
        filteredSection(content, SettingsSection.NAVIGATION_WHEEL,
            getString(R.string.settings_navigation_wheel_volume), R.drawable.ic_dp_audio) { card ->
            navigationWheelControls(card)
        }
        filteredSection(content, SettingsSection.AMBIENT_LIGHTING, getString(R.string.settings_ambient_title)) { card ->
            card.addView(button(ambientConfigurationLabel(AmbientMusicSettings.load(this)), false) {
                showAmbientConfiguration()
            }, matchButton(0, 60))
            carRhythmControl(card)
            toggle(card, getString(R.string.settings_ambient_car_rhythm_feed),
                getString(R.string.settings_ambient_car_rhythm_feed_description), AmbientMusicSettings.load(this).carRhythmFeed) { on ->
                AmbientMusicSettings.save(this, AmbientMusicSettings.load(this).copy(carRhythmFeed = on))
            }
        }
        filteredSection(content, SettingsSection.LOCATION,
            getString(R.string.location), R.drawable.ic_dp_navigation) { card ->
            toggle(card, getString(R.string.report_location_to_iphone),
                getString(R.string.sends_precise_android_location_as_carplay_gps_data_when_th),
                AirPlayPersistence.loadLocationReportingEnabled(this), save = ::onLocationReportingChanged)
            card.addView(label(getString(R.string.location_reporting_reconnects), 14, MUTED))
        }
        // A launcher shortcut. Some head units' launchers list only their own cards, so a normally
        // installed app never appears on the home screen; this app draws its own way back instead (#650).
        filteredSection(content, SettingsSection.LAUNCHER_BUBBLE,
            getString(R.string.settings_launcher_bubble), R.drawable.ic_dp_bubble) { card ->
            toggle(card, getString(R.string.settings_launcher_bubble),
                getString(R.string.settings_launcher_bubble_description),
                AirPlayPersistence.loadLauncherBubble(this)) { enabled ->
                AirPlayPersistence.saveLauncherBubble(this, enabled)
                if (enabled && !LauncherBubble.permitted(this)) openOverlayPermission()
                if (!enabled) LauncherBubble.hide()
            }
            if (AirPlayPersistence.loadLauncherBubble(this)) {
                val sizes = LauncherBubbleLayout.sizePercents
                choice(card, getString(R.string.settings_launcher_bubble_size),
                    sizes.map { getString(R.string.percent_value, it) },
                    sizes.indexOf(AirPlayPersistence.loadLauncherBubbleSize(this)), reconnects = false) {
                    AirPlayPersistence.saveLauncherBubbleSize(this, sizes[it])
                }
                val overlay = LauncherBubble.permitted(this)
                card.addView(label(if (overlay) getString(R.string.center_map_overlay_allowed)
                    else getString(R.string.center_map_overlay_missing, packageName), 14, if (overlay) MUTED else WARNING))
            }
        }
        filteredSection(content, SettingsSection.GWM_HOTSPOT,
            getString(R.string.settings_gwm_hotspot_5ghz_now), R.drawable.ic_dp_connection) { card -> gwmHotspotControls(card) }
        filteredSection(content, SettingsSection.START_APP,
            getString(R.string.settings_start_app), R.drawable.ic_dp_audio) { card ->
            val apps = DiConnectStartApp.choices(this)
            val current = DiConnectStartApp.packageName(this)
            choice(card, getString(R.string.settings_start_app),
                listOf(getString(R.string.settings_start_app_none)) + apps.map { it.first },
                apps.indexOfFirst { it.second == current } + 1, reconnects = false) { index ->
                DiConnectStartApp.save(this, if (index == 0) null else apps[index - 1].second)
            }
            card.addView(label(getString(R.string.settings_start_app_description), 14, MUTED))
        }
        filteredSection(content, SettingsSection.CLIMATE_LIVE,
            getString(R.string.settings_climate_live), R.drawable.ic_dc_fan) { card -> climateLive(card) }
        pairedSection(content, SettingsSection.APPEARANCE,
            getString(R.string.settings_appearance), R.drawable.ic_dp_night) { card, homeOptions ->
            val appearances = AppAppearance.entries
            choice(
                card,
                getString(R.string.settings_app_appearance),
                listOf(
                    getString(R.string.settings_app_appearance_dark),
                    getString(R.string.settings_app_appearance_light),
                    getString(R.string.settings_app_appearance_auto),
                ),
                appearances.indexOf(AirPlayPersistence.loadAppAppearance(this)),
                reconnects = false,
            ) { index ->
                AirPlayPersistence.saveAppAppearance(this, appearances[index])
                rememberLaunchAppearance()
                handler.post { checkForAppearanceChange() }
            }
            card.addView(label(getString(R.string.settings_app_appearance_description), 14, MUTED))
            accentPicker(card)
            homeOptions.addView(label(getString(R.string.settings_home_preview_description), 14, MUTED).apply { setPadding(0, dp(14), 0, 0) })
            homeOptions.addView(button(getString(R.string.settings_home_preview), false) {
                startActivity(android.content.Intent(this, HomeDashboardActivity::class.java))
            }, matchButton(CONTROL_GAP_DP, 52))
            choice(
                homeOptions,
                getString(R.string.settings_home_theme),
                listOf(getString(R.string.settings_home_theme_night), getString(R.string.settings_home_theme_headlights)),
                if (HomeTheme.followsHeadlights(this)) 1 else 0,
                reconnects = false,
            ) { index -> HomeTheme.saveFollowsHeadlights(this, index == 1) }
            homeOptions.addView(label(getString(R.string.settings_home_theme_description), 14, MUTED))
            homeOptions.addView(label(getString(R.string.settings_home_default_app_description), 14, MUTED).apply {
                setPadding(0, dp(SETTINGS_BLOCK_GAP_DP), 0, 0)
            })
            homeOptions.addView(button(getString(R.string.settings_home_default_app), false) {
                if (!HomeDashboardActivity.openDefaultHomePicker(this)) {
                    runCatching { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
                }
            }, matchButton(CONTROL_GAP_DP, 52))
        }
        filteredSection(content, SettingsSection.CLIMATE_STRIP,
            getString(R.string.settings_climate), R.drawable.ic_dc_fan) { card ->
            toggle(card, getString(R.string.settings_climate_strip), getString(R.string.settings_climate_strip_description),
                com.andrerinas.openheadunit.gwm.GwmClimateBar.enabled(this)) {
                com.andrerinas.openheadunit.gwm.GwmClimateBar.setEnabled(this, it)
            }
        }
        filteredSection(content, SettingsSection.GWM_CLUSTER,
            getString(R.string.settings_gwm_card_title), R.drawable.ic_dp_dashboard) { card -> gwmClusterSettings(card) }
        // Cluster video does not require a BYD navigation broadcast receiver.
        filteredSection(content, SettingsSection.CLUSTER_MAP,
            getString(R.string.carplay_map_on_instrument_cluster_experimental), R.drawable.ic_dp_dashboard) { card ->
            // DiLink 3 makes its own dashboard display; either DiLink 4 route stops that, so offer them only to
            // turn off, as the setup guide does (#722).
            val diLink3 = DiLinkGeneration.current(this) == DiLinkGeneration.DILINK_3
            if (diLink3) {
                if (AirPlayPersistence.loadDiLink4ClusterRouteEnabled(this)) clusterRouteConflict(card)
            } else {
                reconnectingToggle(card, getString(R.string.adb_cluster_activity_mode),
                    getString(R.string.adb_cluster_activity_description), AirPlayPersistence.loadAdbClusterEnabled(this)) {
                    AirPlayPersistence.saveAdbClusterEnabled(this, it)
                    ClusterActivityOutput.stopForSettings()
                    render()
                }
                reconnectingToggle(card, getString(R.string.platform21_cluster_mode),
                    getString(R.string.platform21_cluster_description), AirPlayPersistence.loadLegacyClusterEnabled(this)) {
                    AirPlayPersistence.saveLegacyClusterEnabled(this, it)
                    ClusterActivityOutput.stopForSettings()
                    render()
                }
            }
            val adbCluster = AdbClusterRouter.enabled(this)
            if (adbCluster) {
                card.addView(button(getString(R.string.adb_cluster_authorize), false) { authorizeClusterRouting() }, matchButton(10, 56))
                card.addView(button(getString(R.string.adb_cluster_open), false) { ClusterActivityOutput.retry(force = true) }, matchButton(10, 56))
            }
            if (adbCluster && !AirPlayPersistence.loadLegacyClusterEnabled(this) && com.shilapi.xcertplay.hud.BydOemClusterNavi.applicable(this)) {
                val holds = com.shilapi.xcertplay.hud.BydOemClusterHold.entries
                card.addView(label(getString(R.string.oem_cluster_map_description), 14, MUTED))
                choice(card, getString(R.string.oem_cluster_map), holds.map { it.localizedLabel(this) },
                    holds.indexOf(BydOutputSettings.oemClusterHold(this))) { index ->
                    BydOutputSettings.setOemClusterHold(this, holds[index])
                    ClusterActivityOutput.stopForSettings()
                    markReconnectNeeded()
                }
            }
            val clusterDisplay = ClusterMapPresentation.findDisplay(this)
            val clusterSize = clusterDisplay?.let { ClusterMapPresentation.sizeOf(it) }
            val diLink4 = adbCluster || (clusterDisplay != null && clusterSize != null &&
                DiLink4ClusterDisplay.matches(clusterDisplay.name, clusterSize.x, clusterSize.y))
            // A cluster whose stream is the whole panel: the safe area describes what the cluster
            // keeps visible, so the scale presets and the BYD small/full-navi stream pause do not apply.
            val fullPanelCluster = diLink4 || (clusterDisplay != null && clusterSize != null &&
                GeelyClusterDisplay.supported() && GeelyClusterDisplay.matches(clusterDisplay, clusterSize.x, clusterSize.y))
            val clusterMapEnabled = AirPlayPersistence.loadClusterMapEnabled(this)
            reconnectingToggle(card, getString(R.string.carplay_map_on_instrument_cluster_experimental),
                if (clusterDisplay != null || adbCluster) getString(R.string.shows_the_iphone_s_cluster_map_on_the_instrument_cluster_c)
                else getString(R.string.shows_the_iphone_s_cluster_map_virtual_stream_description),
                clusterMapEnabled) {
                AirPlayPersistence.saveClusterMapEnabled(this, it)
                render()
            }
            if (clusterMapEnabled) {
                clusterSpeedometerControls(card)
                clusterMusicControls(card)
                toggle(card, getString(R.string.center_map_card),
                    if (clusterDisplay != null || adbCluster) getString(R.string.center_map_card_description)
                    else getString(R.string.center_map_card_virtual_description),
                    AirPlayPersistence.loadCenterMapOverlay(this)) {
                    AirPlayPersistence.saveCenterMapOverlay(this, it)
                    if (it && !CenterMapOverlay.permitted(this)) openOverlayPermission()
                    render()
                }
                if (AirPlayPersistence.loadCenterMapOverlay(this)) {
                    toggle(card, getString(R.string.center_map_follows_dashboard), getString(R.string.center_map_follows_dashboard_description),
                        AirPlayPersistence.loadCenterMapFollowsDashboard(this)) {
                        AirPlayPersistence.saveCenterMapFollowsDashboard(this, it)
                    }
                    toggle(card, getString(R.string.center_map_auto_hide), getString(R.string.center_map_auto_hide_description),
                        AirPlayPersistence.loadCenterMapAutoHide(this)) {
                        AirPlayPersistence.saveCenterMapAutoHide(this, it)
                    }
                }
                toggle(card, getString(R.string.launcher_map_sharing), getString(R.string.launcher_map_sharing_description),
                    AirPlayPersistence.loadLauncherMapSharing(this)) {
                    AirPlayPersistence.saveLauncherMapSharing(this, it)
                }
                if (AirPlayPersistence.loadCenterMapOverlay(this)) {
                    val overlay = CenterMapOverlay.permitted(this)
                    card.addView(label(if (overlay) getString(R.string.center_map_overlay_allowed)
                        else getString(R.string.center_map_overlay_missing, packageName), 14, if (overlay) MUTED else WARNING))
                    val usage = HomeScreenMonitor.hasAccess(this)
                    card.addView(label(if (usage) getString(R.string.center_map_auto_hide_active)
                        else getString(R.string.center_map_auto_hide_needed), 14, if (usage) MUTED else WARNING))
                    if (!usage) {
                        card.addView(button(getString(R.string.btn_auto_apply_permissions), false) { autoApplyPermissions() }, matchButton(8, 54))
                    }
                }
                if (clusterDisplay != null || adbCluster) {
                    if (DiLink51ClusterLayout.supported() && !adbCluster) {
                        val automatic = DiLink51ClusterLayout.automatic(this)
                        toggle(card, getString(R.string.follow_instrument_theme_and_map_card),
                            getString(R.string.show_the_side_map_only_when_its_card_is_open_and_switch_to), automatic) {
                            DiLink51ClusterLayout.saveAutomatic(this, it)
                            render()
                            markReconnectNeeded()
                        }
                        val allowed = DiLink51ClusterMonitor.hasAccess(this)
                        card.addView(label(if (allowed) getString(R.string.usage_access_enabled)
                            else getString(R.string.usage_access_setup_needed_for_automatic_mode), 14, if (allowed) MUTED else WARNING))
                        card.addView(actionButton(getString(R.string.automatic_map_setup_adb), false) { showClusterAccessSetup() }, matchButton(10, 56))
                        if (!automatic) {
                            val themes = DiLink51ClusterLayout.Theme.entries
                            choice(card, getString(R.string.instrument_theme), themes.map { it.localizedLabel(this) }, themes.indexOf(DiLink51ClusterLayout.theme(this))) {
                                DiLink51ClusterLayout.saveTheme(this, themes[it])
                                markReconnectNeeded()
                            }
                            card.addView(label(getString(R.string.manual_mode_match_the_cluster_theme_here_the_map_cannot_fo), 14, MUTED))
                        }
                        val contrasts = DiLink51ClusterLayout.Contrast.entries
                        choice(card, getString(R.string.instrument_contrast), contrasts.map { it.localizedLabel(this) }, contrasts.indexOf(DiLink51ClusterLayout.contrast(this))) {
                            DiLink51ClusterLayout.saveContrast(this, contrasts[it])
                            markReconnectNeeded()
                        }
                    } else {
                        if (fullPanelCluster) clusterSafeAreaControls(card)
                        val sizes = CarPlayClusterDisplay.scalePresets
                        val contents = CarPlayClusterDisplay.Content.entries
                        val content = AirPlayPersistence.loadClusterContent(this)
                        val customCard = CarPlayClusterDisplay.usesCustomTurnCard(content)
                        val officialCardOnly = content == CarPlayClusterDisplay.Content.TURN_CARD
                        choice(card, getString(R.string.dashboard_shows), listOf(
                            getString(R.string.dashboard_content_map),
                            getString(R.string.dashboard_content_turn_card),
                            getString(R.string.dashboard_content_map_with_turn_card),
                            getString(R.string.dashboard_content_map_with_custom_turn_card),
                        ), contents.indexOf(content).coerceAtLeast(0), reconnects = false) {
                            val next = contents[it]
                            val request = ++clusterContentRequestVersion
                            AirPlayPersistence.saveClusterContent(this, next)
                            render()
                            if (content.url != next.url) {
                                // The iPhone's own contents switch live. DiPlay's card over the map, and the
                                // DiLink 5.1 layout (always the map), are set up at connection, so they reconnect.
                                val controller = CarPlayBackgroundSession.snapshot()?.controller
                                if (customCard || CarPlayClusterDisplay.usesCustomTurnCard(next) ||
                                    DiLink51ClusterLayout.supported() || controller == null) {
                                    markReconnectNeeded()
                                } else controller.showDashboardContent(next.url) { applied ->
                                    runOnUiThread {
                                        if (!applied && request == clusterContentRequestVersion &&
                                            !isFinishing && !isDestroyed &&
                                            AirPlayPersistence.loadClusterContent(this) == next &&
                                            CarPlayBackgroundSession.snapshot()?.controller === controller) {
                                            markReconnectNeeded()
                                        }
                                    }
                                }
                            }
                        }
                        if (customCard) {
                            card.addView(overlaySliderRow(
                                getString(R.string.turn_card_overlay_size),
                                ClusterTurnCardOverlay.sizePercents,
                                AirPlayPersistence.loadClusterTurnCardOverlaySizePercent(this),
                            ) { it -> getString(R.string.turn_card_overlay_size_option, it) }
                                .also { it.onSave = { v -> AirPlayPersistence.saveClusterTurnCardOverlaySizePercent(this, v) } })
                            card.addView(overlaySliderRow(
                                getString(R.string.turn_card_overlay_opacity),
                                ClusterTurnCardOverlay.opacityPercents,
                                AirPlayPersistence.loadClusterTurnCardOpacityPercent(this),
                            ) { it -> getString(R.string.turn_card_overlay_opacity_option, it) }
                                .also { it.onSave = { v -> AirPlayPersistence.saveClusterTurnCardOpacityPercent(this, v) } })
                            card.addView(overlaySliderRow(
                                getString(R.string.turn_card_overlay_horizontal),
                                ClusterTurnCardOverlay.xPercents,
                                AirPlayPersistence.loadClusterTurnCardOverlayXPercent(this),
                            ) { it -> overlayOffsetLabel(it, getString(R.string.marker_left), getString(R.string.marker_right), 50) }
                                .also { it.onSave = { v -> AirPlayPersistence.saveClusterTurnCardOverlayXPercent(this, v) } })
                            card.addView(overlaySliderRow(
                                getString(R.string.turn_card_overlay_vertical),
                                ClusterTurnCardOverlay.yPercents,
                                AirPlayPersistence.loadClusterTurnCardOverlayYPercent(this),
                            ) { it -> overlayOffsetLabel(it, getString(R.string.marker_up), getString(R.string.marker_down), 40) }
                                .also { it.onSave = { v -> AirPlayPersistence.saveClusterTurnCardOverlayYPercent(this, v) } })
                            card.addView(button(getString(R.string.reset_turn_card_overlay), false) {
                                AirPlayPersistence.saveClusterTurnCardOverlayXPercent(this, ClusterTurnCardOverlay.DEFAULT_X_PERCENT)
                                AirPlayPersistence.saveClusterTurnCardOverlayYPercent(this, ClusterTurnCardOverlay.DEFAULT_Y_PERCENT)
                                render()
                            }, matchButton(10, 56))
                            card.addView(label(getString(R.string.turn_card_overlay_note), 14, MUTED))
                        }
                        val turnCard = officialCardOnly
                        if (!fullPanelCluster) {
                            choice(card, getString(if (turnCard) R.string.turn_card_size else R.string.cluster_map_size),
                                listOf(getString(R.string.cluster_size_standard), getString(R.string.cluster_size_larger), getString(R.string.cluster_size_largest), getString(R.string.cluster_size_smallest)),
                                sizes.indexOf(AirPlayPersistence.loadClusterMapScalePercent(this)).coerceAtLeast(0)) {
                                AirPlayPersistence.saveClusterMapScalePercent(this, sizes[it])
                            }
                        }
                        if (!fullPanelCluster || AirPlayPersistence.loadClusterSafeAreaRect(this) == null) {
                            card.addView(overlaySliderRow(
                                getString(if (turnCard) R.string.turn_card_horizontal else R.string.car_marker_horizontal),
                                CarPlayClusterDisplay.markerXPercents,
                                AirPlayPersistence.loadClusterMarkerXPercent(this),
                            ) { it -> overlayOffsetLabel(it, getString(R.string.marker_left), getString(R.string.marker_right), 50) }
                                .also { it.onSave = { v -> AirPlayPersistence.saveClusterMarkerXPercent(this, v) } }
                                .also { it.onCommit = { markReconnectNeeded() } })
                            card.addView(overlaySliderRow(
                                getString(if (turnCard) R.string.turn_card_vertical else R.string.car_marker_vertical),
                                CarPlayClusterDisplay.markerYPercents,
                                AirPlayPersistence.loadClusterMarkerYPercent(this),
                            ) { it -> overlayOffsetLabel(it, getString(R.string.marker_up), getString(R.string.marker_down), 45) }
                                .also { it.onSave = { v -> AirPlayPersistence.saveClusterMarkerYPercent(this, v) } }
                                .also { it.onCommit = { markReconnectNeeded() } })
                            card.addView(button(getString(if (turnCard) R.string.reset_turn_card_to_centre else R.string.reset_car_marker_to_centre), false) {
                                AirPlayPersistence.saveClusterMarkerXPercent(this, 50)
                                AirPlayPersistence.saveClusterMarkerYPercent(this, 45)
                                render()
                                markReconnectNeeded()
                            }, matchButton(10, 56))
                            choice(card, getString(R.string.cluster_small_window_marker), listOf(
                                getString(R.string.cluster_small_window_off),
                                getString(R.string.cluster_small_window_on),
                                getString(R.string.cluster_small_window_auto),
                            ), AirPlayPersistence.loadClusterSmallWindowMode(this)) {
                                AirPlayPersistence.saveClusterSmallWindowMode(this, it)
                                render()
                                markReconnectNeeded()
                            }
                            card.addView(label(getString(R.string.cluster_small_window_marker_description), 14, MUTED).apply {
                                setPadding(0, dp(8), 0, dp(6))
                            })
                            if (AirPlayPersistence.loadClusterSmallWindowMode(this) == 2) {
                                val adbMode = BydNavigationOutputs.clusterNaviMode()
                                if (adbMode != null) {
                                    card.addView(label(getString(R.string.cluster_small_window_adb_ok, adbMode.label), 14, MUTED)
                                        .apply { setPadding(0, dp(4), 0, dp(4)) })
                                } else if (!DiLink51ClusterMonitor.hasAccess(this)) {
                                    card.addView(label(getString(R.string.cluster_small_window_access_missing), 14, WARNING)
                                        .apply { setPadding(0, dp(4), 0, dp(4)) })
                                    card.addView(button(getString(R.string.cluster_small_window_grant_access), false) {
                                        runCatching {
                                            openSystem(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                        }
                                    }, matchButton(6, 56))
                                } else {
                                    card.addView(label(getString(R.string.cluster_small_window_access_ok), 14, MUTED)
                                        .apply { setPadding(0, dp(4), 0, dp(4)) })
                                }
                            }
                            if (AirPlayPersistence.loadClusterSmallWindowMode(this) != 0) {
                                card.addView(overlaySliderRow(
                                    getString(R.string.cluster_small_window_horizontal),
                                    CarPlayClusterDisplay.markerXPercents,
                                    AirPlayPersistence.loadClusterSmallWindowMarkerXPercent(this),
                                ) { it -> overlayOffsetLabel(it, getString(R.string.marker_left), getString(R.string.marker_right), 50) }
                                    .also { it.onSave = { v -> AirPlayPersistence.saveClusterSmallWindowMarkerXPercent(this, v) } }
                                    .also { it.onCommit = { markReconnectNeeded() } })
                                card.addView(overlaySliderRow(
                                    getString(R.string.cluster_small_window_vertical),
                                    CarPlayClusterDisplay.markerYPercents,
                                    AirPlayPersistence.loadClusterSmallWindowMarkerYPercent(this),
                                ) { it -> overlayOffsetLabel(it, getString(R.string.marker_up), getString(R.string.marker_down), 45) }
                                    .also { it.onSave = { v -> AirPlayPersistence.saveClusterSmallWindowMarkerYPercent(this, v) } }
                                    .also { it.onCommit = { markReconnectNeeded() } })
                                if (AirPlayPersistence.loadClusterContent(this) ==
                                    com.shilapi.xcertplay.airplay.CarPlayClusterDisplay.Content.MAP_WITH_CUSTOM_CARD) {
                                    choice(card, getString(R.string.cluster_small_window_card_theme), listOf(
                                        getString(R.string.cluster_small_window_card_theme_follow),
                                        getString(R.string.turn_card_theme_day),
                                        getString(R.string.turn_card_theme_night),
                                    ), AirPlayPersistence.loadClusterSmallWindowCardTheme(this), reconnects = false) {
                                        AirPlayPersistence.saveClusterSmallWindowCardTheme(this, it)
                                    }
                                    val smallWindowPlacementPreview = ClusterCardPlacementPreview(this, ClusterCardPlacementPreview.Mode.SMALL).also {
                                        card.addView(it, LinearLayout.LayoutParams(-1, dp(240)))
                                    }
                                    card.addView(overlaySliderRow(
                                        getString(R.string.cluster_small_window_card_size),
                                        ClusterTurnCardOverlay.sizePercents,
                                        AirPlayPersistence.loadClusterSmallWindowCardSizePercent(this),
                                    ) { it -> getString(R.string.turn_card_overlay_size_option, it) }
                                        .also { it2 -> it2.onSave = { v -> AirPlayPersistence.saveClusterSmallWindowCardSizePercent(this, v); smallWindowPlacementPreview.invalidate() } })
                                    card.addView(overlaySliderRow(
                                        getString(R.string.cluster_small_window_card_horizontal),
                                        ClusterTurnCardOverlay.smallWindowXPercents,
                                        AirPlayPersistence.loadClusterSmallWindowCardXPercent(this),
                                    ) { it -> overlayOffsetLabel(it, getString(R.string.marker_left), getString(R.string.marker_right), 80) }
                                        .also { it2 -> it2.onSave = { v -> AirPlayPersistence.saveClusterSmallWindowCardXPercent(this, v); smallWindowPlacementPreview.invalidate() } })
                                    card.addView(overlaySliderRow(
                                        getString(R.string.cluster_small_window_card_vertical),
                                        ClusterTurnCardOverlay.smallWindowYPercents,
                                        AirPlayPersistence.loadClusterSmallWindowCardYPercent(this),
                                    ) { it -> overlayOffsetLabel(it, getString(R.string.marker_up), getString(R.string.marker_down), 25) }
                                        .also { it2 -> it2.onSave = { v -> AirPlayPersistence.saveClusterSmallWindowCardYPercent(this, v); smallWindowPlacementPreview.invalidate() } })
                                    card.addView(overlaySliderRow(
                                        getString(R.string.cluster_small_window_card_opacity),
                                        ClusterTurnCardOverlay.opacityPercents,
                                        AirPlayPersistence.loadClusterSmallWindowCardOpacityPercent(this),
                                    ) { it -> getString(R.string.turn_card_overlay_opacity_option, it) }
                                        .also { it2 -> it2.onSave = { v -> AirPlayPersistence.saveClusterSmallWindowCardOpacityPercent(this, v) } })
                                }
                                card.addView(label(getString(R.string.cluster_small_window_hint), 14, MUTED).apply { setPadding(0, dp(10), 0, 0) })
                            }
                        }
                        if (!fullPanelCluster) {
                            if (BydOutputSettings.projectionShapeAvailable(this)) {
                                // DiPlay switches the cluster to half screen whenever the map appears,
                                // which overrides the shape picked on the car, so the choice lives here.
                                val shapes = com.shilapi.xcertplay.hud.BydClusterProjectionShape.entries
                                choice(card, getString(R.string.cluster_projection_shape), listOf(
                                    getString(R.string.cluster_projection_shape_half),
                                    getString(R.string.cluster_projection_shape_full),
                                ), shapes.indexOf(BydOutputSettings.clusterProjectionShape(this)), reconnects = false) {
                                    BydOutputSettings.setClusterProjectionShape(this, shapes[it])
                                }
                                card.addView(label(getString(R.string.cluster_projection_shape_description), 14, MUTED))
                            }
                            toggle(card, getString(R.string.dashboard_map_only_in_small_and_full_navi),
                                getString(R.string.dashboard_map_only_in_small_and_full_navi_description),
                                BydOutputSettings.clusterStreamPause(this)) {
                                BydOutputSettings.setClusterStreamPause(this, it)
                                if (it) checkAdbState(mayAsk = true)
                            }
                        }
                    }
                }
            }
        }
        // FCE head units show this card for their cluster's navigation view, which has its own opt-in.
        val bydNavigation = BydOutputSettings.available(this)
        if (bydNavigation || BydOutputSettings.fceClusterAvailable()) filteredSection(content, SettingsSection.BYD_NAVIGATION,
            getString(R.string.byd_navigation), R.drawable.ic_dp_navigation) { card ->
            toggle(card, getString(R.string.navigation_on_hud_and_instrument_cluster),
                getString(R.string.show_phone_navigation_arrows_distance_and_street_names_on),
                com.shilapi.xcertplay.hud.BydOutputSettings.enabled(this)) { com.shilapi.xcertplay.hud.BydOutputSettings.setEnabled(this, it) }
            if (BydOutputSettings.fceClusterAvailable()) {
                toggle(card, getString(R.string.settings_fce_cluster_guidance),
                    getString(R.string.settings_fce_cluster_guidance_description),
                    BydOutputSettings.fceCluster(this)) { BydOutputSettings.setFceCluster(this, it) }
            }
            if (BydOutputSettings.standaloneHudAvailable(this)) {
                toggle(card, getString(R.string.song_on_hud), getString(R.string.song_on_hud_description),
                    BydOutputSettings.hudSong(this)) { BydOutputSettings.setHudSong(this, it) }
            }
            if (bydNavigation) clusterSongSwitch(card)
        }
        filteredSection(content, SettingsSection.PERMISSIONS_AND_HELP,
            getString(R.string.permissions_and_connection_help), R.drawable.ic_dp_permissions) { card ->
            card.addView(label(getString(R.string.nearby_devices_connects_your_iphone_microphone_enables_sir), 16, MUTED))
            card.addView(button(getString(R.string.app_permissions), false) { openSystem(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }, matchButton(16, 60))
            card.addView(button(getString(R.string.bluetooth_settings), false) { openBluetoothSettings() }, matchButton(10, 60))
            card.addView(button(getString(R.string.wireless_connection_help), false) { wirelessHelp() }, matchButton(10, 60))
        }
        languageSettings(content)
    }

    private fun about(content: LinearLayout) {
        settingsPageTitle(content, getString(R.string.about_diplay), getString(R.string.carplay_at_home_in_your_car))
        section(content, getString(R.string.about_public_preview_prefix, version())) { card ->
            card.addView(label(getString(R.string.an_independent_carplay_receiver_for_android_head_units_wir), 17, TEXT))
            card.addView(updateRow())
            toggle(card, getString(R.string.settings_background_update_checks),
                getString(R.string.settings_background_update_checks_description),
                UpdateAvailability.backgroundChecksEnabled(this)) { UpdateAvailability.saveBackgroundChecksEnabled(this, it) }
        }
        section(content, getString(R.string.backup_title)) { card ->
            card.addView(button(getString(R.string.backup_open), false) { openBackup() }, matchButton(0, 60))
            card.addView(label(getString(R.string.backup_open_description), 14, MUTED).apply { setPadding(0, dp(10), 0, 0) })
        }
        section(content, getString(R.string.made_possible_by_open_source)) { card ->
            card.addView(label(getString(R.string.receiver_based_on_xcertplay_licensed_under_gpl_3_0_diplay), 16, MUTED))
        }
    }

    private enum class UpdateStage { IDLE, CHECKING, AVAILABLE, DOWNLOADING, VERIFYING, READY, FAILED }

    private fun openBackup(from: SettingsCategory = SettingsCategory.ABOUT) {
        backupOpenedFrom = from
        page = "backup"
        render()
    }

    private fun backup(content: LinearLayout) {
        val preferredPrefix = when (AirPlayPersistence.loadWirelessHotspotMode(this)) {
            WirelessHotspotMode.WIFI_P2P -> "p2p"
            WirelessHotspotMode.LOCAL_ONLY_HOTSPOT -> "ap"
            WirelessHotspotMode.MANUAL, WirelessHotspotMode.EXISTING_WIFI -> "wlan"
        }
        val addresses = SettingsBackupServer.addressCandidates(preferredPrefix)
        // The same page serves both; opened from Diagnostics, it says what the driver came for.
        val forReport = backupOpenedFrom == SettingsCategory.DIAGNOSTICS
        content.addView(label(getString(if (forReport) R.string.settings_report_on_phone else R.string.backup_title), 40, TEXT, true))
        var endpoint = backupEndpoint
        if ((backupServer == null || endpoint == null) && addresses.isEmpty()) {
            content.addView(space(SETTINGS_BLOCK_GAP_DP))
            content.addView(label(getString(R.string.backup_no_network), 16, MUTED))
            return
        }
        if (backupServer == null || endpoint == null) {
            val created = SettingsBackupServer(
                page = backupPageHtml(),
                export = { SettingsBackupCodec.export(this, version()) },
                import = { SettingsBackupCodec.import(this, it) },
                report = { diagnosticReportText(applicationContext).toByteArray(Charsets.UTF_8) },
                codePage = assets.open("settings-code.html").use { it.readBytes() },
            )
            created.onCodeEntryClosed = {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed && backupServer === created) render()
                }
            }
            created.onIdle = {
                runOnUiThread {
                    if (isFinishing || isDestroyed || backupServer !== created) return@runOnUiThread
                    stopBackupServer()
                    page = "settings"
                    settingsCategory = backupOpenedFrom
                    render()
                }
            }
            created.onImported = { outcome ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    backupSummary = if (outcome.invalid) getString(R.string.backup_import_invalid)
                    else getString(R.string.backup_summary, outcome.applied, outcome.skipped)
                    if (!outcome.invalid && outcome.applied > 0) markReconnectNeeded()
                    render()
                }
            }
            endpoint = created.start()
            if (endpoint == null) {
                created.stop()
                content.addView(space(SETTINGS_BLOCK_GAP_DP))
                content.addView(label(getString(R.string.backup_no_network), 16, MUTED))
                return
            }
            backupServer = created
            backupEndpoint = endpoint
            backupSummary = null
        }
        val active = endpoint
        backupServer?.landing = if (forReport) "#report" else ""
        val qr = ImageView(this).apply {
            val side = dp(240)
            setImageBitmap(SettingsQrCode.encode(active.url(addresses.first()) + if (forReport) "#report" else "", side))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        content.addView(space(SETTINGS_BLOCK_GAP_DP))
        content.addView(card().apply {
            addView(label(getString(if (forReport) R.string.settings_report_on_phone_hint else R.string.backup_page_hint), 16, MUTED))
            addView(qr, LinearLayout.LayoutParams(dp(240) + dp(24), dp(240) + dp(24)).apply {
                topMargin = dp(SETTINGS_BLOCK_GAP_DP); gravity = Gravity.CENTER_HORIZONTAL
            })
            backupSummary?.let {
                addView(label(it, 15, TEXT).apply { setPadding(0, dp(16), 0, 0) })
            }
            // For a computer, or a phone whose camera will not read the code.
            addView(label(
                if (backupServer?.codeEntryOpen == true) {
                    getString(R.string.backup_type_address, active.typedAddress(addresses.first()),
                        active.code.chunked(3).joinToString(" "))
                } else getString(R.string.backup_code_entry_closed),
                16,
                TEXT,
            ).apply { setPadding(0, dp(16), 0, 0) })
            if (addresses.size > 1) {
                addView(label(
                    addresses.drop(1).joinToString("\n") { getString(R.string.backup_other_addresses, it) },
                    14,
                    MUTED,
                ).apply { setPadding(0, dp(16), 0, 0) })
            }
        })
    }

    private fun stopBackupServer() {
        backupServer?.stop()
        backupServer = null
        backupEndpoint = null
        backupSummary = null
    }

    private fun backupPageHtml(): ByteArray = assets.open("settings-backup.html").use { it.readBytes() }

    private fun updateRow(): View {
        val container = column().apply { setPadding(0, dp(12), 0, 0) }
        updateMessage?.let { container.addView(label(it, 14, MUTED)) }
        when (updateStage) {
            UpdateStage.IDLE, UpdateStage.FAILED ->
                container.addView(button(getString(R.string.update_check), false) { checkForUpdates() },
                    matchButton(if (updateMessage == null) 0 else 10, 60))
            UpdateStage.CHECKING -> container.addView(label(getString(R.string.update_checking), 14, MUTED))
            UpdateStage.AVAILABLE -> container.addView(
                button(getString(R.string.update_download), true) { downloadUpdate() },
                matchButton(10, 60))
            UpdateStage.DOWNLOADING -> container.addView(label(getString(R.string.update_downloading, updateProgress ?: 0), 14, MUTED))
            UpdateStage.VERIFYING -> container.addView(label(getString(R.string.update_verifying), 14, MUTED))
            UpdateStage.READY -> {
                container.addView(
                    button(getString(R.string.update_install, updateRelease?.tagName.orEmpty()), true) { installUpdate() },
                    matchButton(10, 60))
                updateSavedPath?.let { container.addView(label(getString(R.string.update_saved_to, it), 13, MUTED).apply { setPadding(0, dp(10), 0, 0) }) }
            }
        }
        return container
    }

    private fun checkForUpdates() {
        updateStage = UpdateStage.CHECKING
        updateMessage = null
        val generation = ++updateGeneration
        render()
        Thread({
            val outcome = runCatching { latestRelease() }
            runOnUiThread {
                if (generation != updateGeneration || isFinishing || isDestroyed) return@runOnUiThread
                outcome.fold(
                    { release ->
                        UpdateAvailability.recordAttempt(this, System.currentTimeMillis())
                        availableUpdate = release
                        if (release == null) {
                            UpdateAvailability.clear(this)
                            updateMessage = getString(R.string.update_up_to_date)
                            updateStage = UpdateStage.IDLE
                        } else {
                            UpdateAvailability.save(this, release)
                            updateRelease = release
                            updateStage = UpdateStage.AVAILABLE
                        }
                        render()
                    },
                    { failure ->
                        Log.w("DiPlay-Update", "update check failed", failure)
                        updateMessage = failure.message ?: getString(R.string.update_failed)
                        updateStage = UpdateStage.FAILED
                        render()
                    },
                )
            }
        }, "diplay-update-check").start()
    }

    private fun latestRelease(): UpdateRelease? {
        return UpdateReleaseLookup.latest(version(), userAgent())
    }

    private fun openAvailableUpdate(release: UpdateRelease) {
        updateRelease = release
        updateMessage = null
        updateStage = UpdateStage.AVAILABLE
        page = "settings"
        settingsCategory = SettingsCategory.ABOUT
        render()
    }

    private fun scheduleBackgroundUpdateChecks() {
        runCatching { BackgroundUpdateScheduler.schedule(applicationContext) }
            .onFailure { Log.i("DiPlay-Update", "background update scheduling unavailable", it) }
    }

    private fun downloadUpdate() {
        if (updateRelease == null) return
        lateinit var release: UpdateRelease
        updateStage = UpdateStage.DOWNLOADING
        updateSavedPath = null
        updateSavedUri = null
        updateProgress = null
        updateMessage = null
        val generation = ++updateGeneration
        render()
        Thread({
            // Each attempt owns its files, including across activity recreation.
            val directory = File(cacheDir, "update/${java.util.UUID.randomUUID()}")
            val outcome = runCatching {
                // The cached release can be a day old. Download the newest one.
                release = latestRelease() ?: throw IOException(getString(R.string.update_up_to_date))
                val checksumsFile = File(directory, UpdateCatalog.CHECKSUMS_FILE)
                UpdateClient.download(release.checksumsUrl, checksumsFile) { _, _ -> }
                val apkFile = File(directory, release.apkName)
                UpdateClient.download(release.apkUrl, apkFile) { written, total ->
                    val percent = total?.takeIf { it > 0 }?.let { (written * 100 / it).toInt() } ?: return@download
                    if (percent != updateProgress) {
                        updateProgress = percent
                        refreshUpdateUi(generation)
                    }
                }
                updateStage = UpdateStage.VERIFYING
                refreshUpdateUi(generation)
                val expected = UpdateChecksums.parse(checksumsFile.readText())
                val actual = UpdateChecksums.sha256Hex(apkFile)
                if (!UpdateChecksums.matches(expected, release.apkName, actual)) {
                    throw IOException("Checksum mismatch for ${release.apkName}")
                }
                // Same app, same signing key: anything else is refused before the installer opens.
                if (!com.shilapi.xcertplay.update.UpdateSignature.matchesInstalled(applicationContext, apkFile)) {
                    throw IOException(getString(R.string.di_connect_update_wrong_signer))
                }
                apkFile
            }.onFailure { directory.deleteRecursively() }
            val saved = outcome.getOrNull()?.let { UpdateApkExport.copy(applicationContext, it) }
            runOnUiThread {
                if (generation != updateGeneration || isFinishing || isDestroyed) {
                    directory.deleteRecursively()
                    return@runOnUiThread
                }
                outcome.fold(
                    { file ->
                        updateRelease = release
                        updateFile = file
                        updateSavedPath = saved?.path
                        updateSavedUri = saved?.uri
                        updateStage = UpdateStage.READY
                        render()
                    },
                    { failure ->
                        Log.w("DiPlay-Update", "update download failed", failure)
                        updateMessage = failure.message ?: getString(R.string.update_failed)
                        updateStage = UpdateStage.FAILED
                        render()
                    },
                )
            }
        }, "diplay-update-download").start()
    }

    private fun installUpdate() {
        // No unknown-sources pre-check: some head units answer its settings page with "Not supported yet".
        // The chosen installer asks for that permission itself.
        installApk(updateFile ?: return)
    }

    private fun installApk(file: File) {
        // The public copy lets file managers such as MT Manager open the APK. The private provider URI is the fallback,
        // including when the driver deleted the public copy.
        // The public copy is outside the app's control, so it must still match the verified file. Hashing two
        // APKs takes seconds on a slow head unit, so it runs off the main thread.
        val savedUri = updateSavedUri
        val generation = updateGeneration
        updateInstallWorker(Runnable {
            val publicUri = savedUri?.takeIf { sameContent(it, file) }
            runOnUiThread {
                if (generation == updateGeneration && !isFinishing && !isDestroyed) startInstaller(file, publicUri)
            }
        })
    }

    private fun startInstaller(file: File, publicUri: Uri?) {
        val uri = publicUri ?: FileProvider.getUriForFile(this, "$packageName.update-apks", file)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        // Ask only when several installers exist. A lone system installer opens directly, as before.
        val installers = packageManager.queryIntentActivities(view, PackageManager.MATCH_DEFAULT_ONLY).size
        val launch = if (installers > 1) Intent.createChooser(view, null) else view
        val outcome = "${if (installers > 1) "chooser" else "direct"} uri=${if (publicUri != null) "public" else "provider"} installers=$installers"
        try {
            startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Log.i("DiPlay-Update", "install started: $outcome")
            UpdateAvailability.recordInstall(applicationContext, System.currentTimeMillis(), outcome)
        } catch (failure: RuntimeException) {
            Log.w("DiPlay-Update", "install failed to start: $outcome", failure)
            UpdateAvailability.recordInstall(applicationContext, System.currentTimeMillis(), "$outcome failed=${failure.javaClass.simpleName}")
            updateMessage = getString(R.string.update_failed)
            render()
        }
    }

    private fun sameContent(uri: Uri, verified: File): Boolean = runCatching {
        val copy = contentResolver.openInputStream(uri)?.use { UpdateChecksums.sha256Hex(it) }
        copy != null && copy == UpdateChecksums.sha256Hex(verified)
    }.getOrDefault(false)

    private fun refreshUpdateUi(generation: Int) {
        runOnUiThread {
            if (generation != updateGeneration || isFinishing || isDestroyed || !(page == "settings" && settingsCategory == SettingsCategory.ABOUT)) return@runOnUiThread
            render()
        }
    }

    private fun userAgent() = "DiPlay/${version()}"

    // An opted-in connection prepares the hotspot in the controller instead of stopping at this reminder.
    private fun carHotspotOff(): Boolean =
        AirPlayPersistence.loadWirelessHotspotMode(this) == WirelessHotspotMode.MANUAL &&
            CarHotspotSettings.reportedOff(this, com.shilapi.xcertplay.network.CarHotspotStatus.isEnabled(this)) &&
            !(CarHotspotSettings.enabled(this) && CarHotspotTethering.permitted(this))

    /**
     * Other head units: starting the hotspot needs only Android's "Modify system settings" access
     * (WRITE_SETTINGS), which the driver allows on the system screen. No ADB is involved.
     */
    private fun systemHotspotSettings(parent: LinearLayout) {
        section(parent, getString(R.string.settings_car_hotspot_control), R.drawable.ic_dp_permissions) { card ->
            toggle(card, getString(R.string.auto_car_hotspot_title),
                getString(R.string.settings_auto_car_hotspot_system_description), CarHotspotSettings.enabled(this)) { enabled ->
                CarHotspotSettings.setEnabled(this, enabled)
                if (!enabled) startupHotspotCancelled = true
                else if (!CarHotspotTethering.permitted(this)) openWriteSettingsAccess()
            }
            val permitted = CarHotspotTethering.permitted(this)
            card.addView(label(getString(if (permitted) R.string.settings_write_settings_granted
                else R.string.settings_write_settings_missing), 14, if (permitted) READY else MUTED).apply {
                setPadding(0, dp(6), 0, dp(4))
            })
            if (!permitted) {
                card.addView(button(getString(R.string.settings_write_settings_allow), false) { openWriteSettingsAccess() },
                    matchButton(8, 54))
            }
        }
    }

    private fun openWriteSettingsAccess() =
        openSystem(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))

    private fun bydAdbSettings(parent: LinearLayout) {
        if (AirPlayPersistence.loadWirelessHotspotMode(this) != WirelessHotspotMode.MANUAL) return
        if (!CarHotspotSetup.isBydHeadUnit(this)) {
            if (CarHotspotTethering.appStartSupported()) {
                Log.i("DiPlay-Hotspot", "BYD head unit not detected: hotspot control through system settings access")
                systemHotspotSettings(parent)
            } else {
                Log.i("DiPlay-Hotspot", "settings hidden: BYD head unit not detected; Android ${Build.VERSION.SDK_INT} does not let an app start tethering")
            }
            return
        }
        if (searchIndexSink != null) {
            // Index discoverable names without starting the asynchronous permission probe.
            searchIndexSink?.addAll(listOf(
                getString(R.string.byd_adb_features),
                getString(R.string.auto_car_hotspot_title),
                getString(R.string.btn_auto_apply_permissions),
            ))
            return
        }
        val controls = column().apply { visibility = View.GONE }
        bydAdbControls = controls
        parent.addView(controls)
        Thread({
            val access = runCatching { CarHotspotSetup.check(applicationContext) }
                .onFailure { Log.w("DiPlay-Hotspot", "settings ADB check failed", it) }
                .getOrDefault(LocalAdb.Access.UNREACHABLE)
            Log.i("DiPlay-Hotspot", "settings eligibility: byd=true adb=$access visible=${CarHotspotSettings.visible(true, access)}")
            runOnUiThread {
                if (bydAdbControls !== controls || isFinishing || isDestroyed) return@runOnUiThread
                if (CarHotspotSettings.visible(true, access)) {
                    controls.visibility = View.VISIBLE
                    renderBydAdbControls(controls, access)
                }
            }
        }, "diplay-hotspot-adb-check").start()
    }

    private fun renderBydAdbControls(controls: LinearLayout, access: LocalAdb.Access) {
        controls.removeAllViews()
        adbSwitches.keys.retainAll(setOf(R.string.open_after_the_car_starts))
        adbStatus = null
        controls.visibility = if (CarHotspotSettings.visible(true, access)) View.VISIBLE else View.GONE
        if (controls.visibility == View.GONE) return
        if (AirPlayPersistence.loadWirelessHotspotMode(this) != WirelessHotspotMode.MANUAL) {
            controls.visibility = View.GONE
            return
        }
        section(controls, getString(R.string.byd_adb_features), R.drawable.ic_dp_permissions) { card ->
            if (AirPlayPersistence.loadWirelessHotspotMode(this) == WirelessHotspotMode.MANUAL) {
                adbToggle(card, R.string.auto_car_hotspot_title, R.string.auto_car_hotspot_description,
                    read = { CarHotspotSettings.enabled(this) },
                    permissions = {
                        buildList {
                            add(CarHotspotSetup.Permission.HOTSPOT)
                            if (AirPlayPersistence.loadAutoStartOnBoot(this@DiPlayActivity)) {
                                add(CarHotspotSetup.Permission.BOOT_LAUNCH)
                            }
                        }
                    }) {
                    CarHotspotSettings.setEnabled(this, it)
                    if (!it) startupHotspotCancelled = true
                }
            }
            adbStatus = label(getString(if (access == LocalAdb.Access.READY)
                R.string.adb_access_ready else R.string.adb_not_approved), 14, MUTED).also(card::addView)
            val allReady = UsbPermissionSetup.snapshot(this).values.all { it }
            if (!allReady) {
                card.addView(button(getString(R.string.btn_auto_apply_permissions), false) { autoApplyPermissions() }, matchButton(8, 54))
            } else {
                card.addView(label(getString(R.string.btn_permissions_ready), 14, READY).apply {
                    setPadding(0, dp(6), 0, dp(4))
                })
            }
        }
    }

    private fun adbToggle(parent: LinearLayout, title: Int, description: Int, read: () -> Boolean,
        needsAdb: () -> Boolean = { true },
        permissions: () -> List<CarHotspotSetup.Permission> = { emptyList() }, save: (Boolean) -> Unit) {
        val control = toggle(parent, getString(title), getString(description), read(),
            enabled = !adbSwitchChangePending && !vehicleAdbWorkInProgress()) { enabled ->
            if (updatingAdbSwitches || adbSwitchChangePending) return@toggle
            if (enabled && needsAdb()) requestAdbSwitchChange(permissions()) { save(true) }
            else save(enabled)
        }
        adbSwitches[title] = control to read
    }

    private fun requestAdbSwitchChange(permissions: List<CarHotspotSetup.Permission>, save: () -> Unit) {
        if (adbSwitchChangePending || vehicleAdbWorkInProgress()) {
            updateAdbSwitches()
            return
        }
        cancelAutomaticVehicleValidationForUserOperation(
            resumeAfter = automaticVehicleValidationInProgress || automaticVehicleValidationPending,
        )
        val app = applicationContext
        adbSwitchChangePending = true
        updateAdbSwitches()
        adbStatus?.setText(R.string.adb_checking_may_ask)
        if (page == "settings" && bydVehicleAdvancedExpanded) render()
        Thread({
            var access = LocalAdb.Access.UNREACHABLE
            val ready = runCatching {
                access = CarHotspotSetup.grant(app, permissions)
                access == LocalAdb.Access.READY && permissions.all { it.granted(app) }
            }.getOrDefault(false)
            runOnUiThread {
                adbSwitchChangePending = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                val message = if (ready) {
                    if (permissions.isEmpty()) R.string.adb_access_ready else R.string.hotspot_permission_granted
                } else when (access) {
                    LocalAdb.Access.NOT_APPROVED -> R.string.adb_not_approved
                    LocalAdb.Access.UNREACHABLE -> adbOffText()
                    LocalAdb.Access.UNSUPPORTED -> R.string.adb_pairing_only
                    else -> R.string.hotspot_permission_failed
                }
                adbStatus?.setText(if (ready) R.string.adb_access_ready else message)
                if (ready) save()
                updateAdbSwitches()
                toast(getString(message))
                runPendingAutomaticVehicleValidation()
                // Re-enable the vehicle controls disabled while this authorization was outstanding.
                if (page == "settings" && bydVehicleAdvancedExpanded) render()
            }
        }, "diplay-adb-switch").start()
    }

    private fun updateAdbSwitches() {
        updatingAdbSwitches = true
        for ((control, read) in adbSwitches.values) {
            control.isChecked = read()
            control.isEnabled = !adbSwitchChangePending && !vehicleAdbWorkInProgress()
        }
        updatingAdbSwitches = false
    }

    private fun vehicleAdbWorkInProgress(): Boolean =
        adbCheckInProgress || vehicleProbeAuthorizationInProgress || vehicleProbeInProgress

    private fun startCarHotspotOnLaunch() {
        if (!startupHotspotEligible()) return
        val app = applicationContext
        Thread({
            val result = CarHotspotTethering.enable(app,
                isCancelled = { startupHotspotCancelled || !startupHotspotEligible() },
                log = { Log.i("DiPlay-Hotspot", it) },
            )
            runOnUiThread {
                if (isFinishing || isDestroyed || result == CarHotspotTethering.Result.CANCELLED) return@runOnUiThread
                hotspotStartupResult = result
                if (page == "home") render()
            }
        }, "diplay-hotspot-startup").start()
    }

    private var carHotspotConfigStatus: Int? = null
    // What the import last read from the car. Saving exactly these writes nothing new to the car, so
    // it gets no overwrite warning.
    private var importedCarHotspot: CarHotspotSavedCredentials? = null

    // Copies the car's saved hotspot details into our settings without touching the car. When the
    // car's configuration cannot be read the write path runs instead, after a warning: it keeps the
    // car's name and password, or creates new details when nothing is saved on either side.
    private fun importCarHotspotConfig() {
        // The driver just turned the switch on, so the read may ask the car to approve DiPlay's ADB key,
        // as the other ADB switches do. Without asking it could only fail on a car that never saw the key.
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.N_MR1) {
            carHotspotConfigStatus = R.string.adb_checking_may_ask
            render()
        }
        Thread({
            val read = CarHotspotConfigRead.read(applicationContext, mayAsk = true, log = { Log.i("DiPlay-Hotspot", it) })
            Log.i("DiPlay-Hotspot", "car hotspot config read: credentials=${read.credentials != null} reason=${read.reason}")
            val saved = read.credentials
            if (saved != null) {
                AirPlayPersistence.saveManualHotspotSsid(applicationContext, saved.ssid)
                AirPlayPersistence.saveManualHotspotPassphrase(applicationContext, saved.passphrase)
                AirPlayPersistence.saveManualHotspotSecurity(applicationContext, saved.security)
                runOnUiThread {
                    carHotspotConfigStatus = null
                    importedCarHotspot = saved
                    toast(getString(R.string.settings_car_hotspot_config_imported))
                    render()
                }
                return@Thread
            }
            runOnUiThread {
                when {
                    read.reason == CarHotspotConfigRead.Reason.ADB_UNAVAILABLE -> {
                        carHotspotConfigStatus = when (read.access) {
                            LocalAdb.Access.NOT_APPROVED -> R.string.adb_not_approved
                            LocalAdb.Access.UNSUPPORTED -> R.string.adb_pairing_only
                            else -> adbOffText()
                        }
                        render()
                    }
                    else -> {
                        carHotspotConfigStatus = null
                        render()
                        AlertDialog.Builder(this)
                            .setTitle(getString(R.string.settings_car_hotspot_config_dialog_title))
                            .setMessage(getString(
                                // With nothing saved yet the write creates the details, so the warning
                                // must say that instead of only announcing an overwrite.
                                if (hasSavedHotspotDetails()) R.string.settings_car_hotspot_config_dialog_message
                                else R.string.settings_car_hotspot_config_dialog_generate_message,
                            ))
                            .setPositiveButton(getString(R.string.settings_car_hotspot_config_dialog_confirm)) { _, _ -> writeCarHotspotConfigNow() }
                            .setNegativeButton(getString(R.string.cancel)) { _, _ ->
                                CarHotspotSettings.setConfigWrite(this, false)
                                render()
                            }
                            .setOnCancelListener {
                                CarHotspotSettings.setConfigWrite(this, false)
                                render()
                            }
                            .show()
                    }
                }
            }
        }, "diplay-hotspot-config-read").start()
    }

    /** True when valid manual hotspot details are already saved, without generating any. */
    private fun hasSavedHotspotDetails(): Boolean {
        val ssid = AirPlayPersistence.loadManualHotspotSsid(this)
        val passphrase = AirPlayPersistence.loadManualHotspotPassphrase(this)
        return ssid.isNotBlank() && ManualHotspotValidation.error(ssid, passphrase) == null
    }

    // One-shot write of the saved manual hotspot details; the toggle only stores the opt-in.
    private fun writeCarHotspotConfigNow() {
        val credentials = launchHotspotCredentials()
        if (credentials == null) {
            carHotspotConfigStatus = R.string.finish_setup_save_your_hotspot_details_to_use_this_mode
            render()
            return
        }
        Thread({
            var access = LocalAdb.Access.READY
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                access = runCatching { CarHotspotSetup.grant(applicationContext, emptyList()) }
                    .getOrDefault(LocalAdb.Access.UNREACHABLE)
            }
            val outcome = if (access != LocalAdb.Access.READY) CarHotspotConfigWrite.WriteOutcome(CarHotspotConfigWrite.Result.ADB_UNAVAILABLE)
            else CarHotspotConfigWrite.write(applicationContext, credentials, log = { Log.i("DiPlay-Hotspot", it) })
            Log.i("DiPlay-Hotspot", "car hotspot config write: ${outcome.result}")
            runOnUiThread {
                carHotspotConfigStatus = when (outcome.result) {
                    CarHotspotConfigWrite.Result.WRITTEN -> {
                        // The car may have kept its own SSID; DiPlay must offer the iPhone the name
                        // that is actually broadcast.
                        outcome.ssid?.let { AirPlayPersistence.saveManualHotspotSsid(applicationContext, it) }
                        toast(getString(R.string.settings_car_hotspot_config_effect))
                        R.string.settings_car_hotspot_config_written
                    }
                    CarHotspotConfigWrite.Result.SKIPPED -> R.string.settings_car_hotspot_config_wpa3
                    CarHotspotConfigWrite.Result.OPEN_REJECTED -> R.string.settings_car_hotspot_config_open
                    CarHotspotConfigWrite.Result.ADB_UNAVAILABLE -> when (access) {
                        LocalAdb.Access.NOT_APPROVED -> R.string.adb_not_approved
                        LocalAdb.Access.UNSUPPORTED -> R.string.adb_pairing_only
                        else -> adbOffText()
                    }
                    else -> R.string.settings_car_hotspot_config_failed
                }
                render()
            }
        }, "diplay-hotspot-config-write").start()
    }

    private fun launchHotspotCredentials(): HotspotCredentials? {
        if (!CarHotspotSettings.configWrite(this)) return null
        val ssid = AirPlayPersistence.loadManualHotspotSsid(this)
        val passphrase = AirPlayPersistence.loadManualHotspotPassphrase(this)
        if (ssid.isBlank()) {
            val generated = ManualHotspotProvisioning.generate()
            AirPlayPersistence.saveManualHotspotSsid(this, generated.ssid)
            AirPlayPersistence.saveManualHotspotPassphrase(this, generated.passphrase)
            AirPlayPersistence.saveManualHotspotSecurity(this, ManualHotspotSecurity.WPA2)
            Log.i("DiPlay-Hotspot", "provisioned ${generated.ssid}")
            return HotspotCredentials(generated.ssid, generated.passphrase,
                ManualHotspotSecurity.WPA2, AirPlayPersistence.loadManualHotspotBand(this))
        }
        if (ManualHotspotValidation.error(ssid, passphrase) != null) return null
        return HotspotCredentials(ssid, passphrase,
            AirPlayPersistence.loadManualHotspotSecurity(this), AirPlayPersistence.loadManualHotspotBand(this))
    }

    private fun startupHotspotEligible(): Boolean =
        CarHotspotSetup.shouldStartOnLaunch(applicationContext, CarPlayBackgroundSession.hasSession())

    private fun hotspotResultText(result: CarHotspotTethering.Result): String = getString(when (result) {
        CarHotspotTethering.Result.READY -> R.string.hotspot_control_on
        CarHotspotTethering.Result.PERMISSION_REQUIRED -> R.string.hotspot_control_missing
        CarHotspotTethering.Result.UNSUPPORTED -> R.string.hotspot_control_unsupported
        CarHotspotTethering.Result.TIMED_OUT -> R.string.hotspot_control_timeout
        else -> R.string.hotspot_control_failed
    })

    private fun carHotspotOffDialog() {
        appDialogBuilder().setTitle(getString(R.string.car_hotspot_is_off))
            .setMessage(getString(R.string.msg_car_hotspot_connect, AirPlayPersistence.loadManualHotspotSsid(this)))
            .setPositiveButton(getString(R.string.open_car_settings)) { _, _ -> openCarWifiSettings() }
            .setNeutralButton(getString(R.string.connect)) { _, _ ->
                // The driver sees the hotspot on: trust that over Android's report, or this dialog would
                // come back on every tap (#604).
                CarHotspotSettings.setOffReportIgnored(this, true)
                connect(true)
            }
            .setNegativeButton(getString(R.string.cancel), null).show()
    }

    // BYD maps the AOSP tether action to its own hotspot screen; other firmware falls back to Wi-Fi settings.
    // BYD shows that screen as a dialog and closes it unless its own settings or the car home screen is on top,
    // so the home screen goes first.
    private fun repairBootStart() {
        val dialog = appDialogBuilder()
            .setTitle(getString(R.string.boot_start_repair))
            .setMessage(getString(R.string.boot_start_repair_running))
            .setNegativeButton(getString(R.string.common_cancel), null)
            .show()
        Thread({
            val result = runCatching {
                com.shilapi.xcertplay.hud.BydBootStartRepair.apply(applicationContext, packageName)
            }.getOrNull()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                dialog.dismiss()
                val text = result?.lines?.joinToString("\n")?.let { getString(R.string.boot_start_repair_result, it) }
                    ?: getString(R.string.adb_check_failed)
                appDialogBuilder()
                    .setTitle(getString(R.string.boot_start_repair))
                    .setMessage(text)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }
        }, "diplay-boot-repair").start()
    }

    /**
     * True on the head units this BYD settings work is for, and only those.
     *
     * DiLink 1.0 ships Android 7.1, the only version anyone has checked. Every BYD path below is behind
     * this so that no other head unit changes behaviour — a stock Android build of any version has no
     * such package to find, and an older or newer BYD build stays exactly as it is today until it can
     * be measured on a car.
     */
    private val targetedByBydSettingsWork get() = Build.VERSION.SDK_INT == Build.VERSION_CODES.N_MR1

    /**
     * True when [action] is answered by BYD's decoy rather than a real settings screen.
     *
     * The decoy accepts sixty standard android.settings actions and answers each with "the multimedia
     * system does not support this operation". Because startActivity succeeds when it reaches the
     * decoy, the intent has to be resolved first: a throw is not the only way for a screen to fail to
     * appear.
     */
    private fun answeredByBydDecoy(action: String): Boolean {
        if (!targetedByBydSettingsWork) return false
        val resolved = runCatching { packageManager.resolveActivity(Intent(action), 0) }.getOrNull()
        val info = resolved?.activityInfo ?: return false
        // The decoy is the only occupant of the package's "unsupport" package; BYD's real screens live
        // beside it, so the package name alone would not identify one.
        return info.packageName == BYD_SETTINGS_PACKAGE && info.name.contains("unsupport", ignoreCase = true)
    }

    /** Opens a BYD screen by explicit component, which intent-filter matching cannot redirect. */
    private fun openBydScreen(component: ComponentName): Boolean =
        runCatching { startActivity(Intent().setComponent(component)) }.isSuccess

    /**
     * Opens the head unit's Bluetooth screen.
     *
     * Where BYD's decoy answers android.settings.BLUETOOTH_SETTINGS, BYD's own Bluetooth manager is
     * opened instead. Every other head unit keeps the standard action, unchanged.
     */
    private fun openBluetoothSettings() {
        if (!answeredByBydDecoy(Settings.ACTION_BLUETOOTH_SETTINGS)) {
            openSystem(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            return
        }
        if (openBydScreen(BYD_BLUETOOTH_MANAGER)) return
        Log.w(BYD_SETTINGS_TAG, "no Bluetooth screen on this head unit")
        toast(getString(R.string.open_this_setting_from_your_car_s_settings_app))
    }

    private fun openCarWifiSettings() {
        val tether = "com.android.settings.WIFI_TETHER_SETTINGS"
        val target = packageManager.resolveActivity(Intent(tether), 0)?.activityInfo?.packageName
        // Nothing opens the AOSP hotspot screen here: either no app answers the action at all, or BYD's
        // decoy does. BYD's own screen answers android.intent.action.HOTSPOT_SETTINGS instead.
        if (target == null || answeredByBydDecoy(tether)) {
            if (targetedByBydSettingsWork && openBydScreen(BYD_HOTSPOT)) return
            // Where the decoy answers the Wi-Fi settings fallback as well, taking it would only repeat
            // the "not supported" dialog that brought the driver here. Say where the screen actually is.
            if (answeredByBydDecoy(Settings.ACTION_WIRELESS_SETTINGS)) {
                Log.w(BYD_SETTINGS_TAG, "no hotspot screen on this head unit")
                toast(getString(R.string.open_this_setting_from_your_car_s_settings_app))
                return
            }
            openSystem(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            return
        }
        if (target == "com.byd.carsettings") {
            runCatching { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) }
        }
        if (runCatching { startActivity(Intent(tether)) }.isSuccess) return
        openSystem(Intent(Settings.ACTION_WIRELESS_SETTINGS))
    }

    private fun openCarClientWifiSettings() {
        val wifi = Intent(Settings.ACTION_WIFI_SETTINGS)
        if (packageManager.resolveActivity(wifi, 0)?.activityInfo?.packageName == "com.byd.carsettings") {
            runCatching { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) }
        }
        openSystem(wifi)
    }

    private fun openSetupGuide(fromSettings: Boolean) {
        setupFromSettings = fromSettings
        setupStep = SetupGuide.STEP_CAR
        page = "setup"
        render()
    }

    private fun closeSetupGuide(connectNow: Boolean = false) {
        SetupGuide.markSeen(this)
        page = if (setupFromSettings) "settings" else "home"
        setupFromSettings = false
        setupStep = SetupGuide.STEP_CAR
        render()
        if (connectNow) connect(AirPlayPersistence.loadWirelessEnabled(this))
    }

    private fun dilinkLabel(generation: DiLinkGeneration) = getString(when (generation) {
        DiLinkGeneration.DILINK_3 -> R.string.dilink_3
        DiLinkGeneration.DILINK_4 -> R.string.dilink_4
        DiLinkGeneration.DILINK_5 -> R.string.dilink_5
        DiLinkGeneration.UNKNOWN -> R.string.dilink_not_sure
    })

    private fun setupGuide(content: LinearLayout) {
        val step = setupStep.coerceIn(SetupGuide.STEP_CAR, SetupGuide.STEP_DONE)
        content.addView(label(getString(R.string.setup_step_of, step + 1, SetupGuide.STEP_COUNT), 13, ACCENT, true)
            .apply { letterSpacing = .12f })
        val progress = row().apply { setPadding(0, dp(10), 0, dp(20)) }
        repeat(SetupGuide.STEP_COUNT) { index ->
            progress.addView(View(this).apply {
                background = GradientDrawable().apply {
                    setColor(if (index <= step) ACCENT else BUTTON); cornerRadius = dp(3).toFloat()
                }
            }, LinearLayout.LayoutParams(0, dp(6), 1f).apply { if (index > 0) marginStart = dp(8) })
        }
        content.addView(progress)
        when (step) {
            SetupGuide.STEP_CAR -> setupCarStep(content)
            SetupGuide.STEP_CONNECTION -> setupConnectionStep(content)
            SetupGuide.STEP_IPHONE -> setupIphoneStep(content)
            SetupGuide.STEP_FEATURES -> setupFeaturesStep(content)
            else -> setupDoneStep(content)
        }
        if (step == SetupGuide.STEP_DONE) return
        val footer = row().apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, 0) }
        footer.addView(button(getString(R.string.setup_skip), false) { closeSetupGuide() },
            LinearLayout.LayoutParams(0, dp(60), 1f))
        footer.addView(space(16), LinearLayout.LayoutParams(dp(16), 1))
        footer.addView(button(getString(R.string.setup_next), true) {
            if (step == SetupGuide.STEP_CAR && SetupGuide.applyFirstSetupDefaults(this,
                    DiLinkGeneration.confirmed(this) ?: DiLinkGeneration.detect().generation,
                    phoneChosen = DiPlayPreferences.phoneAddress(this) != null)) markReconnectNeeded()
            setupStep = step + 1; render()
        },
            LinearLayout.LayoutParams(0, dp(60), 1f))
        content.addView(footer)
    }

    private fun setupTitle(content: LinearLayout, title: Int, description: String) {
        content.addView(label(getString(title), 34, TEXT, true))
        content.addView(label(description, 17, MUTED).apply { setPadding(0, dp(8), 0, dp(24)) })
    }

    private fun setupCarStep(content: LinearLayout) {
        val detection = DiLinkGeneration.detect()
        val selected = DiLinkGeneration.confirmed(this) ?: detection.generation
        setupTitle(content, R.string.setup_car_title, when (detection.source) {
            DiLinkGeneration.Source.SYSTEM_VERSION -> getString(R.string.setup_car_detected, dilinkLabel(detection.generation))
            DiLinkGeneration.Source.LIKELY -> getString(R.string.setup_car_likely, dilinkLabel(detection.generation))
            DiLinkGeneration.Source.NONE -> getString(R.string.setup_car_unknown)
        })
        val card = card()
        card.addView(label(getString(R.string.setup_car_choose), 22, TEXT, true))
        val wide = resources.configuration.screenWidthDp >= 850
        val choices = if (wide) row() else column()
        DiLinkGeneration.entries.forEachIndexed { index, generation ->
            val chosen = generation == selected
            choices.addView(button("${if (chosen) "✓  " else ""}${dilinkLabel(generation)}", chosen) {
                DiLinkGeneration.save(this, generation)
                render()
            }, if (wide) LinearLayout.LayoutParams(0, dp(60), 1f).apply {
                topMargin = dp(12); if (index > 0) marginStart = dp(12)
            } else matchButton(12, 60))
        }
        card.addView(choices)
        detection.evidence?.let {
            card.addView(label(getString(R.string.setup_car_evidence, it), 13, MUTED).apply { setPadding(0, dp(16), 0, 0) })
        }
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
    }

    private fun setupConnectionStep(content: LinearLayout) {
        setupTitle(content, R.string.setup_connection_title, getString(R.string.setup_connection_description))
        val card = card()
        wirelessLinkControls(card)
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
    }

    /** "Choose iPhone · <name>" once an iPhone is chosen. Before that there is no name to show, only "Choose iPhone". */
    private fun chooseIphoneTitle(): String =
        if (DiPlayPreferences.phoneAddress(this) == null) getString(R.string.choose_iphone)
        else "${getString(R.string.choose_iphone_prefix)}${DiPlayPreferences.phoneName(this)}"

    private fun setupIphoneStep(content: LinearLayout) {
        setupTitle(content, R.string.setup_iphone_title, getString(R.string.keep_bluetooth_and_wi_fi_on_your_iphone_pair_with_the_car))
        val card = card()
        val chosen = DiPlayPreferences.phoneAddress(this) != null
        card.addView(label(if (chosen) DiPlayPreferences.phoneName(this) else getString(R.string.setup_iphone_none), 22,
            if (chosen) READY else TEXT, true))
        card.addView(button(chooseIphoneTitle(), !chosen) {
            choosePhone()
        }, matchButton(16, 60))
        card.addView(button(getString(R.string.review_app_permissions), false) {
            openSystem(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }, matchButton(12, 60))
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
    }

    /** The warning and the button that turn both DiLink 4 cluster routes off (saving the ADB route clears both). */
    private fun clusterRouteConflict(parent: LinearLayout) {
        parent.addView(label(getString(R.string.setup_cluster_route_conflict), 16, WARNING))
        parent.addView(button(getString(R.string.setup_cluster_route_turn_off), true) {
            AirPlayPersistence.saveAdbClusterEnabled(this, false)
            ClusterActivityOutput.stopForSettings()
            markReconnectNeeded()
            render()
        }, matchButton(12, 56))
    }

    private fun setupFeaturesStep(content: LinearLayout) {
        val generation = DiLinkGeneration.current(this)
        // "Suggested for Not sure" names no car; most head units that are not BYD's land here.
        setupTitle(content, R.string.setup_features_title,
            if (generation == DiLinkGeneration.UNKNOWN) getString(R.string.setup_features_description_unknown)
            else getString(R.string.setup_features_description, dilinkLabel(generation)))
        if (SetupGuide.hasConflictingClusterRoute(generation, AirPlayPersistence.loadDiLink4ClusterRouteEnabled(this))) {
            val warning = card()
            clusterRouteConflict(warning)
            content.addView(warning, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
        }
        val card = card()
        SetupGuide.features(generation).forEach { entry ->
            val before = card.childCount
            when (entry.feature) {
                SetupGuide.Feature.AUTO_CONNECT -> toggle(card, getString(R.string.connect_when_diplay_opens),
                    getString(R.string.default_connection_description), DiPlayPreferences.autoConnect(this)) {
                    DiPlayPreferences.saveAutoConnect(this, it)
                }
                SetupGuide.Feature.LOCATION -> toggle(card, getString(R.string.report_location_to_iphone),
                    getString(R.string.sends_precise_android_location_as_carplay_gps_data_when_th),
                    AirPlayPersistence.loadLocationReportingEnabled(this), save = ::onLocationReportingChanged)
                SetupGuide.Feature.CLUSTER_MAP -> reconnectingToggle(card,
                    getString(R.string.carplay_map_on_instrument_cluster_experimental),
                    getString(R.string.shows_the_iphone_s_cluster_map_on_the_instrument_cluster_c),
                    AirPlayPersistence.loadClusterMapEnabled(this)) {
                    AirPlayPersistence.saveClusterMapEnabled(this, it)
                    render()
                }
                SetupGuide.Feature.DILINK4_ADB_CLUSTER -> reconnectingToggle(card,
                    getString(R.string.adb_cluster_activity_mode), getString(R.string.adb_cluster_activity_description),
                    AirPlayPersistence.loadAdbClusterEnabled(this)) {
                    AirPlayPersistence.saveAdbClusterEnabled(this, it)
                    ClusterActivityOutput.stopForSettings()
                    render()
                }
                SetupGuide.Feature.BYD_NAVIGATION -> if (BydOutputSettings.available(this)) {
                    toggle(card, getString(R.string.navigation_on_hud_and_instrument_cluster),
                        getString(R.string.show_phone_navigation_arrows_distance_and_street_names_on),
                        BydOutputSettings.enabled(this)) { BydOutputSettings.setEnabled(this, it) }
                }
                SetupGuide.Feature.CALLS_ON_DASHBOARD -> toggle(card, getString(R.string.carplay_calls_on_dashboard),
                    getString(R.string.carplay_calls_on_dashboard_description),
                    BydOutputSettings.carPlayCalls(this), enabled = !adbSwitchChangePending) { applyCarPlayCalls(it) }
                SetupGuide.Feature.CALL_KEYS -> toggle(card, getString(R.string.carplay_call_controls_experimental),
                    getString(R.string.carplay_call_controls_experimental_description),
                    BydOutputSettings.carPlayCallControls(this)) { applyCallKeys(it) }
            }
            if (card.childCount > before) card.addView(setupBadges(entry))
        }
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
    }

    private fun setupBadges(entry: SetupGuide.Entry): LinearLayout = row().apply {
        setPadding(0, dp(2), 0, dp(14))
        fun badge(text: String, color: Int) = label(text, 12, color, true).apply {
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT); cornerRadius = dp(10).toFloat(); setStroke(dp(1), color)
            }
            setPadding(dp(10), dp(3), dp(10), dp(3))
        }
        val tested = entry.status == SetupGuide.Status.TESTED
        addView(badge(getString(if (tested) R.string.setup_badge_tested else R.string.setup_badge_experimental),
            if (tested) READY else WARNING), LinearLayout.LayoutParams(-2, -2))
        if (entry.needsAdb) addView(badge(getString(R.string.setup_badge_adb), ACCENT),
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
    }

    private fun setupDoneStep(content: LinearLayout) {
        setupTitle(content, R.string.setup_done_title, getString(R.string.setup_done_description))
        val card = card()
        card.addView(button(getString(R.string.connect_phone), true) { closeSetupGuide(connectNow = true) }, matchButton(0, 60))
        card.addView(button(getString(R.string.settings), false) {
            SetupGuide.markSeen(this)
            setupFromSettings = false
            setupStep = SetupGuide.STEP_CAR
            page = "settings"
            render()
        }, matchButton(12, 60))
        card.addView(button(getString(R.string.done), false) { closeSetupGuide() }, matchButton(12, 60))
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
    }

    private fun connectionSetup(content: LinearLayout) {
        content.addView(label(getString(R.string.connection_setup), 34, TEXT, true))
        content.addView(label(getString(R.string.set_up_once_your_details_stay_saved_for_the_next_drive_cha), 17, MUTED).apply { setPadding(0, dp(8), 0, dp(24)) })
        section(content, getString(R.string.s_1_choose_your_connection)) { card -> wirelessLinkControls(card) }
        section(content, getString(R.string.s_2_pair_your_iphone)) { card ->
            card.addView(label(getString(R.string.keep_bluetooth_and_wi_fi_on_your_iphone_pair_with_the_car), 16, MUTED))
            card.addView(button(chooseIphoneTitle(), false) { choosePhone() }, matchButton(12, 60))
            card.addView(button(getString(R.string.review_app_permissions), false) {
                openSystem(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }, matchButton(12, 60))
        }
        section(content, getString(R.string.s_3_connect)) { card ->
            card.addView(label(getString(R.string.return_from_car_settings_to_diplay_then_connect_accept_the), 16, MUTED))
            card.addView(button(getString(R.string.connect_phone), true) { connect(true) }, matchButton(12, 60))
        }
        section(content, getString(R.string.prefer_a_cable)) { card ->
            card.addView(label(getString(R.string.use_a_usb_data_cable_and_the_car_s_usb_data_port_unlock_yo), 16, MUTED))
            card.addView(button(getString(R.string.connect_with_usb), false) { connect(false) }, matchButton(12, 60))
        }
    }

    private fun wirelessLinkControls(parent: LinearLayout) {
        val mode = if (pendingCarHotspotSetup) WirelessHotspotMode.MANUAL else AirPlayPersistence.loadWirelessHotspotMode(this)
        val modes = listOf(WirelessHotspotMode.MANUAL, WirelessHotspotMode.WIFI_P2P, WirelessHotspotMode.EXISTING_WIFI)
        val titles = listOf(getString(R.string.settings_built_in_car_hotspot_recommended), getString(R.string.wifi_direct), getString(R.string.existing_wifi_title))
        val descriptions = listOf(
            getString(R.string.hotspot_mode_manual_desc),
            getString(R.string.hotspot_mode_p2p_desc),
            getString(R.string.existing_wifi_description)
        )
        val wide = resources.configuration.screenWidthDp >= 850
        val choices = if (wide) row().apply { gravity = Gravity.TOP } else column()
        parent.addView(choices)
        modes.forEachIndexed { index, candidate ->
            val option = column()
            choices.addView(option, if (wide) LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (index > 0) marginStart = dp(16)
            } else LinearLayout.LayoutParams(-1, -2))
            option.addView(button("${if (mode == candidate) "✓  " else ""}${titles[index]}", mode == candidate) {
                if (candidate == WirelessHotspotMode.MANUAL) {
                    pendingCarHotspotSetup = true
                    render()
                } else if (candidate == WirelessHotspotMode.EXISTING_WIFI) {
                    askHotspotCredentials(existingWifi = true) { ssid, password, _, _ ->
                        AirPlayPersistence.saveExistingWifiCredentials(this, ssid, password)
                        pendingCarHotspotSetup = false
                        applyWirelessLink(candidate)
                    }
                } else {
                    pendingCarHotspotSetup = false
                    applyWirelessLink(candidate)
                }
            }, matchButton(12, 60))
            option.addView(label(descriptions[index], 15, MUTED).apply { setPadding(0, dp(6), 0, dp(12)) })
        }
        if (mode == WirelessHotspotMode.MANUAL) {
            parent.addView(label(getString(R.string.hotspot_setup), 22, TEXT, true))
            parent.addView(label(getString(R.string.s_1_open_car_hotspot_settings_turn_the_hotspot_on_and_sele), 16, MUTED).apply { setPadding(0, dp(8), 0, dp(12)) })
            parent.addView(button(getString(R.string.open_car_hotspot_settings), false) { openCarWifiSettings() }, matchButton(0, 60))
            // Before anything is saved there is no hotspot to edit and no name to show after the dot.
            val detailsMissing = carHotspotDetailsMissing()
            parent.addView(button(if (detailsMissing) getString(R.string.save_hotspot_details_and_use_this_mode) else "${getString(R.string.edit_saved_hotspot_prefix)}${storedSsid()}", false) {
                askHotspotCredentials { ssid, password, security, interfaceName ->
                    saveHotspotCredentials(ssid, password, security, interfaceName)
                    pendingCarHotspotSetup = false
                    applyWirelessLink(WirelessHotspotMode.MANUAL)
                }
            }, matchButton(12, 60))
            parent.addView(label(if (detailsMissing) getString(R.string.finish_setup_save_your_hotspot_details_to_use_this_mode) else if (carHotspotOff()) getString(R.string.hotspot_details_off) else getString(R.string.hotspot_details_saved), 15, if (carHotspotOff()) WARNING else MUTED).apply { setPadding(0, dp(12), 0, 0) })
            if (CarHotspotConfigWrite.supported()) {
                searchIndexSink?.add(getString(R.string.settings_car_hotspot_config_title))
                parent.addView(SettingsWidgets.createSwitchRow(
                    context = this,
                    label = getString(R.string.settings_car_hotspot_config_title),
                    description = getString(R.string.settings_car_hotspot_config_description),
                    labelSizeSp = 22f,
                    checked = CarHotspotSettings.configWrite(this), theme = SettingsTheme.card(palette),
                    contentDescription = getString(R.string.settings_car_hotspot_config_title),
                    onChanged = { enabled ->
                        if (!enabled) {
                            CarHotspotSettings.setConfigWrite(this, false)
                            carHotspotConfigStatus = null
                            render()
                            return@createSwitchRow
                        }
                        CarHotspotSettings.setConfigWrite(this@DiPlayActivity, true)
                        importCarHotspotConfig()
                    }).rowView)
                carHotspotConfigStatus?.let { status ->
                    parent.addView(label(getString(status), 15, MUTED).apply { setPadding(0, dp(10), 0, 0) })
                }
            } else {
                parent.addView(label(getString(R.string.settings_car_hotspot_config_unsupported), 15, MUTED).apply {
                    setPadding(0, dp(12), 0, 0)
                })
            }
            val join = hotspotJoinControls ?: HotspotJoinControls(this,
                { CarPlayBackgroundSession.hasSession() }, beforeAction = { startupHotspotCancelled = true },
                labelFactory = { label(it, 15, MUTED) }, buttonFactory = { title, click -> button(title, false, click) })
                .also { hotspotJoinControls = it }
            parent.addView(join.build())
        } else if (mode == WirelessHotspotMode.EXISTING_WIFI) {
            parent.addView(label(getString(R.string.existing_wifi_instructions), 16, MUTED))
            parent.addView(button(getString(R.string.open_car_wi_fi_settings), false) { openCarClientWifiSettings() }, matchButton(12, 60))
            parent.addView(button(getString(R.string.existing_wifi_details), false) {
                askHotspotCredentials(existingWifi = true) { ssid, password, _, _ ->
                    AirPlayPersistence.saveExistingWifiCredentials(this, ssid, password)
                    toast(getString(R.string.saved_for_your_next_connection))
                }
            }, matchButton(12, 60))
        } else {
            parent.addView(label(getString(R.string.turn_the_car_s_wi_fi_switch_on_allow_location_nearby_devic), 16, MUTED))
            wifiDirectChannelControl(parent)
            // #755: the pause also stops the car joining a known network, such as the phone's hotspot, by itself.
            toggle(parent, getString(R.string.settings_wifi_direct_scan_pause),
                getString(R.string.settings_wifi_direct_scan_pause_description),
                AirPlayPersistence.loadWifiDirectScanPause(this)) {
                AirPlayPersistence.saveWifiDirectScanPause(this, it)
                markReconnectNeeded()
            }
            parent.addView(button(getString(R.string.open_car_wi_fi_settings), false) { openCarClientWifiSettings() }, matchButton(12, 60))
        }
    }

    private fun wifiDirectChannelLabel(channel: Int): String = if (channel == WifiP2pChannels.AUTO) {
        getString(R.string.auto)
    } else if (channel == WifiP2pChannels.AUTO_5_GHZ || channel == WifiP2pChannels.AUTO_2_4_GHZ) {
        getString(R.string.settings_wifi_direct_auto_band,
            getString(if (channel == WifiP2pChannels.AUTO_5_GHZ) R.string.s_5_ghz else R.string.s_2_4_ghz))
    } else {
        getString(R.string.wifi_direct_channel_choice, channel,
            getString(if (channel < 36) R.string.s_2_4_ghz else R.string.s_5_ghz))
    }

    private fun wifiDirectChannelControl(parent: LinearLayout) {
        val summary: (Int) -> String = {
            getString(R.string.wifi_direct_channel_summary, wifiDirectChannelLabel(it))
        }
        val control = button(summary(AirPlayPersistence.loadWifiP2pPreferredChannel(this)), false) {}
        control.setOnClickListener {
            val choices = listOf(WifiP2pChannels.AUTO) + WifiP2pChannels.bandChoices + WifiP2pChannels.channels
            val current = AirPlayPersistence.loadWifiP2pPreferredChannel(this)
            var selection = current
            appDialogBuilder().setTitle(R.string.wifi_direct_channel_title)
                .setSingleChoiceItems(choices.map(::wifiDirectChannelLabel).toTypedArray(),
                    choices.indexOf(current)) { _, which -> selection = choices[which] }
                .setPositiveButton(R.string.save) { _, _ ->
                    if (selection != current) {
                        AirPlayPersistence.saveWifiP2pPreferredChannel(this, selection)
                        control.text = summary(selection)
                        toast(getString(R.string.saved_for_your_next_connection))
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        parent.addView(control, matchButton(12, 60))
        parent.addView(label(getString(R.string.wifi_direct_channel_description), 15, MUTED).apply {
            setPadding(0, dp(6), 0, dp(6))
        })
        parent.addView(label(getString(R.string.settings_wifi_direct_band_note), 15, MUTED).apply {
            setPadding(0, 0, 0, dp(12))
        })
    }

    private fun mediaChannelControl(parent: LinearLayout) {
        val summary: (Int) -> String = {
            getString(R.string.contrib_audio_home_choice_summary, getString(R.string.contrib_audio_home_media_channel_label), channelLabel(it))
        }
        val control = button(summary(AirPlayPersistence.loadMediaAudioChannel(this)), false) {}
        control.setOnClickListener {
            val current = AirPlayPersistence.loadMediaAudioChannel(this)
            showChannelDialog(
                title = getString(R.string.contrib_audio_home_media_channel_label),
                current = current,
                navigation = false,
                onApply = { value -> applyMediaChannel(value, current, control, summary) },
            )
        }
        parent.addView(control, matchButton(12, 60))
    }

    private fun navigationChannelControl(parent: LinearLayout) {
        val summary: (Int) -> String = {
            getString(R.string.contrib_audio_home_choice_summary, getString(R.string.contrib_audio_home_nav_channel_label), channelLabel(it))
        }
        val control = button(summary(AirPlayPersistence.loadNavigationAudioChannel(this)), false) {}
        control.setOnClickListener {
            val current = AirPlayPersistence.loadNavigationAudioChannel(this)
            showChannelDialog(
                title = getString(R.string.contrib_audio_home_nav_channel_label),
                current = current,
                navigation = true,
                onApply = { value -> applyNavigationChannel(value, current, control, summary) },
            )
        }
        parent.addView(control, matchButton(10, 60))
        parent.addView(label(getString(R.string.contrib_audio_home_nav_channel_note), 14, MUTED).apply {
            setPadding(0, dp(8), 0, dp(18))
        })
    }

    private fun showChannelDialog(title: String, current: Int, navigation: Boolean, onApply: (Int) -> Unit) {
        val preview = AudioChannelPreview { channel ->
            toast(getString(R.string.contrib_audio_home_channel_preview_unavailable, channel))
        }
        val channels = AirPlayPersistence.AUDIO_CHANNELS
        val labels = channels.map(Int::toString).toTypedArray()
        var selection = current.coerceIn(channels.first, channels.last)
        appDialogBuilder().setTitle(title)
            .setSingleChoiceItems(labels, selection) { _, which ->
                selection = which
                preview.play(which, navigation)
            }
            .setPositiveButton(if (CarPlayBackgroundSession.hasSession()) getString(R.string.apply_and_reconnect) else getString(R.string.save)) { _, _ ->
                onApply(selection)
            }
            .setNegativeButton(getString(R.string.cancel), null)
            .setOnDismissListener { preview.close() }
            .show()
    }

    private fun applyMediaChannel(value: Int, previous: Int, control: Button, summary: (Int) -> String) {
        if (value == previous) return
        AirPlayPersistence.saveMediaAudioChannel(this, value)
        control.text = summary(value)
        if (CarPlayBackgroundSession.hasSession()) connect(AirPlayPersistence.loadWirelessEnabled(this))
    }

    private fun applyNavigationChannel(value: Int, previous: Int, control: Button, summary: (Int) -> String) {
        if (value == previous) return
        AirPlayPersistence.saveNavigationAudioChannel(this, value)
        control.text = summary(value)
        if (CarPlayBackgroundSession.hasSession()) connect(AirPlayPersistence.loadWirelessEnabled(this))
    }

    private fun channelLabel(value: Int): String = value.toString()

    private fun storedSsid() = AirPlayPersistence.loadManualHotspotSsid(this)
    private fun storedInterface() = AirPlayPersistence.loadManualHotspotInterface(this)
    private fun storedPassword() = AirPlayPersistence.loadManualHotspotPassphrase(this)
    private fun hotspotError(ssid: String, password: String) =
        com.shilapi.xcertplay.orchestration.ManualHotspotValidation.error(ssid, password)?.let { getString(it.messageResource()) }

    /** True until a usable car hotspot name and password are saved, as on a first run. */
    private fun carHotspotDetailsMissing() = pendingCarHotspotSetup || hotspotError(storedSsid(), storedPassword()) != null

    private fun saveHotspotCredentials(
        ssid: String,
        password: String,
        security: ManualHotspotSecurity,
        interfaceName: String,
    ) {
        AirPlayPersistence.saveManualHotspotSsid(this, ssid)
        AirPlayPersistence.saveManualHotspotPassphrase(this, password)
        AirPlayPersistence.saveManualHotspotSecurity(this, security)
        AirPlayPersistence.saveManualHotspotBand(this, com.shilapi.xcertplay.orchestration.ManualHotspotBand.AUTO)
        AirPlayPersistence.saveManualHotspotChannel(this, 0)
        AirPlayPersistence.saveManualHotspotInterface(this, interfaceName)
        markReconnectNeeded()
        val fromCar = importedCarHotspot == CarHotspotSavedCredentials(ssid, password, security)
        if (CarHotspotConfigWrite.supported() && CarHotspotSettings.configWrite(this) && !fromCar) {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.settings_car_hotspot_config_dialog_title))
                .setMessage(getString(R.string.settings_car_hotspot_config_dialog_save_message))
                .setPositiveButton(getString(R.string.settings_car_hotspot_config_dialog_confirm)) { _, _ -> writeCarHotspotConfigNow() }
                .setNegativeButton(getString(R.string.cancel), null)
                .setOnCancelListener { render() }
                .show()
        }
    }

    private fun askHotspotCredentials(
        existingWifi: Boolean = false,
        done: (String, String, ManualHotspotSecurity, String) -> Unit,
    ) {
        val dialogContext = appDialogContext()
        val fields = column().apply { setPadding(dp(24), dp(12), dp(24), dp(12)) }
        fields.addView(label(getString(if (existingWifi) R.string.existing_wifi_instructions else R.string.copy_these_from_the_car_s_hotspot_settings_use_5_ghz_if_av), 16, MUTED))
        val ssid = EditText(dialogContext).apply {
            hint = getString(if (existingWifi) R.string.existing_wifi_ssid else R.string.hotspot_name)
            setText(if (existingWifi) AirPlayPersistence.loadExistingWifiSsid(this@DiPlayActivity) else storedSsid())
            setSingleLine()
        }
        val password = EditText(dialogContext).apply {
            hint = getString(if (existingWifi) R.string.existing_wifi_password else R.string.hotspot_password)
            setText(if (existingWifi) AirPlayPersistence.loadExistingWifiPassphrase(this@DiPlayActivity) else storedPassword())
            setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        ssid.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
        password.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
        fun hideKeyboard() {
            val token = password.windowToken ?: ssid.windowToken
            (this.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .hideSoftInputFromWindow(token, 0)
            ssid.clearFocus(); password.clearFocus()
        }
        ssid.setOnEditorActionListener { _, action, _ ->
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_NEXT) { password.requestFocus(); true } else false
        }
        password.setOnEditorActionListener { _, action, _ ->
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { hideKeyboard(); true } else false
        }
        val nameWarning = label(getString(R.string.settings_hotspot_name_non_english), 14, WARNING)
        fun updateNameWarning() {
            nameWarning.visibility = if (!existingWifi &&
                com.shilapi.xcertplay.orchestration.ManualHotspotValidation.nameMayNotReachIphone(ssid.text.toString())
            ) View.VISIBLE else View.GONE
        }
        updateNameWarning()
        ssid.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = updateNameWarning()
        })
        fields.addView(ssid); fields.addView(nameWarning); fields.addView(password)
        // Some head units run their hotspot on an interface Android never reports as a tether, for
        // example the eth0.3 VLAN on a QUALCOMM CS11 unit (#573). The override is optional: it is
        // shown only for the car hotspot, and an empty value keeps the automatic choice.
        val hotspotInterface = if (existingWifi) null else EditText(dialogContext).apply {
            hint = getString(R.string.settings_hotspot_interface)
            setText(storedInterface())
            setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT
        }
        if (hotspotInterface != null) {
            fields.addView(hotspotInterface)
            fields.addView(label(getString(R.string.settings_hotspot_interface_description), 14, MUTED))
        }
        fields.addView(CheckBox(dialogContext).apply {
            text = getString(R.string.show_password)
            setOnCheckedChangeListener { _, checked ->
                password.transformationMethod = if (checked) null else android.text.method.PasswordTransformationMethod.getInstance()
                password.setSelection(password.text.length)
            }
        })
        val securityModes = listOf(ManualHotspotSecurity.WPA2, ManualHotspotSecurity.WPA3_TRANSITION, ManualHotspotSecurity.WPA3)
        val securityTitles = listOf(getString(R.string.wpa2), getString(R.string.wpa3_transition), getString(R.string.wpa3))
        var protectedSecurity = AirPlayPersistence.loadManualHotspotSecurity(this)
            .takeIf { it in securityModes } ?: ManualHotspotSecurity.WPA2
        if (!existingWifi) {
            lateinit var securityControl: Button
            fun updateSecurityControl() {
                val hasPassword = password.text.isNotEmpty()
                val title = if (hasPassword) securityTitles[securityModes.indexOf(protectedSecurity)] else getString(R.string.open)
                securityControl.text = "${getString(R.string.security)} · $title"
                securityControl.isEnabled = hasPassword
            }
            securityControl = button("", false) {
                var pendingSecurity = protectedSecurity
                appDialogBuilder().setTitle(getString(R.string.security))
                    .setSingleChoiceItems(securityTitles.toTypedArray(), securityModes.indexOf(protectedSecurity)) { _, index ->
                        pendingSecurity = securityModes[index]
                    }
                    .setPositiveButton(getString(R.string.save)) { _, _ ->
                        protectedSecurity = pendingSecurity
                        updateSecurityControl()
                    }.setNegativeButton(getString(R.string.cancel), null).show()
            }
            updateSecurityControl()
            password.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) = updateSecurityControl()
            })
            fields.addView(securityControl, matchButton(12, 60))
            fields.addView(label(getString(R.string.saved_for_your_next_connection), 15, MUTED))
        }
        val error = label("", 14, WARNING)
        error.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        fields.addView(error)
        val dialog = appDialogBuilder().setTitle(getString(if (existingWifi) R.string.existing_wifi_details else R.string.car_hotspot_details))
            .setView(ScrollView(dialogContext).apply { addView(fields) })
            .setPositiveButton(getString(R.string.save_details), null).setNegativeButton(getString(R.string.cancel)) { _, _ -> hideKeyboard() }
            .setNeutralButton(getString(R.string.hide_keyboard), null).create()
        dialog.setOnShowListener {
            dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener { hideKeyboard() }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = if (existingWifi) ssid.text.toString() else ssid.text.toString().trim()
                val secret = password.text.toString()
                val problem = hotspotError(name, secret)
                if (problem != null) error.text = problem
                else {
                    val security = if (secret.isEmpty()) ManualHotspotSecurity.OPEN else protectedSecurity
                    val interfaceName = hotspotInterface?.text?.toString()?.trim().orEmpty()
                    hideKeyboard(); dialog.dismiss(); done(name, secret, security, interfaceName)
                }
            }
        }
        dialog.show()
    }

    // "Left 20 %", "Centre · default", "Down 10 %": a signed step reads as a direction and a distance.
    private fun markerStepLabel(step: Int, negative: String, positive: String): String = when {
        step == 0 -> getString(R.string.marker_centre_default)
        step < 0 -> "$negative ${-step * CarPlayClusterDisplay.MARKER_STEP_PERCENT} %"
        else -> "$positive ${step * CarPlayClusterDisplay.MARKER_STEP_PERCENT} %"
    }

    private fun clusterMusicControls(card: LinearLayout) {
        toggle(card, getString(R.string.settings_cluster_music), getString(R.string.settings_cluster_music_description),
            ClusterMusicSettings.enabled(this)) {
            ClusterMusicSettings.saveEnabled(this, it)
            render()
        }
        if (!ClusterMusicSettings.enabled(this)) return
        choice(card, getString(R.string.settings_cluster_music_mode), listOf(
            getString(R.string.settings_cluster_music_temporary), getString(R.string.settings_cluster_music_permanent)),
            if (ClusterMusicSettings.permanent(this)) 1 else 0, reconnects = false) {
            ClusterMusicSettings.savePermanent(this, it == 1)
        }
        listOf(
            Triple("x", R.string.settings_cluster_music_horizontal, ClusterMusicSettings.x(this)),
            Triple("y", R.string.settings_cluster_music_vertical, ClusterMusicSettings.y(this)),
            Triple("size", R.string.settings_cluster_music_size, ClusterMusicSettings.size(this)),
        ).forEach { (key, title, value) ->
            card.addView(overlaySliderRow(getString(title),
                (if (key == "size") 50..300 else 5..95).toList(), value) { "$it%" }.also {
                it.onSave = { percent -> ClusterMusicSettings.save(this, key, percent) }
                val head = it.getChildAt(0) as LinearLayout
                val value = head.getChildAt(head.childCount - 1)
                value.layoutParams = (value.layoutParams as LinearLayout.LayoutParams).apply {
                    marginStart = dp(SETTINGS_BLOCK_GAP_DP)
                }
            })
        }
    }

    private fun clusterSpeedometerControls(card: LinearLayout) {
        toggle(card, getString(R.string.settings_cluster_speedometer),
            getString(R.string.settings_cluster_speedometer_description), AirPlayPersistence.loadClusterSpeedometerEnabled(this)) {
            AirPlayPersistence.saveClusterSpeedometerEnabled(this, it)
            render()
        }
        if (AirPlayPersistence.loadClusterSpeedometerEnabled(this)) {
            toggle(card, getString(R.string.settings_cluster_speedometer_album_color),
                getString(R.string.settings_cluster_speedometer_album_color_description),
                AirPlayPersistence.loadClusterSpeedometerAlbumColor(this)) {
                AirPlayPersistence.saveClusterSpeedometerAlbumColor(this, it)
            }
            card.addView(overlaySliderRow(
                getString(R.string.settings_cluster_speedometer_horizontal), ClusterSpeedometerOverlay.xPercents,
                AirPlayPersistence.loadClusterSpeedometerX(this),
            ) { value -> "$value %" }.also { row ->
                row.getChildAt(0).layoutDirection = android.text.TextUtils.getLayoutDirectionFromLocale(resources.configuration.locales[0])
                row.onSave = { value -> AirPlayPersistence.saveClusterSpeedometerX(this, value) }
            })
            card.addView(overlaySliderRow(
                getString(R.string.settings_cluster_speedometer_vertical), ClusterSpeedometerOverlay.yPercents,
                AirPlayPersistence.loadClusterSpeedometerY(this),
            ) { value -> "$value %" }.also { row ->
                row.getChildAt(0).layoutDirection = android.text.TextUtils.getLayoutDirectionFromLocale(resources.configuration.locales[0])
                row.onSave = { value -> AirPlayPersistence.saveClusterSpeedometerY(this, value) }
            })
            card.addView(overlaySliderRow(
                getString(R.string.settings_cluster_speedometer_size), ClusterSpeedometerOverlay.sizePercents,
                AirPlayPersistence.loadClusterSpeedometerSize(this),
            ) { value -> "$value %" }.also { row ->
                row.getChildAt(0).layoutDirection = android.text.TextUtils.getLayoutDirectionFromLocale(resources.configuration.locales[0])
                row.onSave = { value -> AirPlayPersistence.saveClusterSpeedometerSize(this, value) }
            })
            card.addView(overlaySliderRow(
                getString(R.string.settings_cluster_speedometer_opacity), ClusterSpeedometerOverlay.opacityPercents,
                AirPlayPersistence.loadClusterSpeedometerOpacity(this),
            ) { value -> "$value %" }.also { row ->
                row.getChildAt(0).layoutDirection = android.text.TextUtils.getLayoutDirectionFromLocale(resources.configuration.locales[0])
                row.onSave = { value -> AirPlayPersistence.saveClusterSpeedometerOpacity(this, value) }
            })
        }
    }

    /** A 1%-step slider row for overlay placement; every step saves, so the card moves live. */
    private fun overlaySliderRow(title: String, values: List<Int>, current: Int, describe: (Int) -> String): OverlaySliderRow =
        OverlaySliderRow(this, title, values, current, describe)

    private inner class OverlaySliderRow(
        context: android.content.Context,
        title: String,
        private val steps: List<Int>,
        current: Int,
        private val describe: (Int) -> String,
    ) : LinearLayout(context) {
        var onSave: (Int) -> Unit = {}
        /** Fired once when the finger leaves the slider, for saves that need a reconnect. */
        var onCommit: () -> Unit = {}
        val slider: SeekBar

        init {
            searchIndexSink?.add(title)
            orientation = VERTICAL
            val valueView = label(describe(current), 16, ACCENT, true)
            val head = row().apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12), 0, 0) }
            head.addView(label(title, 16, TEXT, true), LinearLayout.LayoutParams(0, -2, 1f))
            head.addView(valueView)
            addView(head)
            slider = SeekBar(context).apply {
                max = steps.lastIndex
                progress = steps.indexOf(current).coerceIn(steps.indices)
                // ProgressBar.setMinHeight needs API 29; the view minimum keeps the touch target before that.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) minHeight = dp(44) else minimumHeight = dp(44)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        val value = steps[progress.coerceIn(steps.indices)]
                        valueView.text = describe(value)
                        if (fromUser) onSave(value)
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) { onCommit() }
                })
            }
            addView(slider, LinearLayout.LayoutParams(-1, dp(44)))
        }
    }

    private fun overlayOffsetLabel(percent: Int, negative: String, positive: String, centre: Int): String {
        val delta = percent - centre
        return when {
            delta == 0 -> getString(R.string.marker_centre_default)
            delta < 0 -> "$negative ${-delta} %"
            else -> "$positive $delta %"
        }
    }

    private fun showClusterAccessSetup() {
        val command = "adb shell appops set $packageName GET_USAGE_STATS allow"
        val body = column().apply { setPadding(dp(24), dp(12), dp(24), dp(12)) }
        body.addView(label(getString(R.string.one_time_setup_on_this_car), 20, TEXT, true))
        body.addView(label(getString(R.string.usage_access_lets_diplay_follow_the_instrument_theme_and_m), 15, MUTED))
        body.addView(label(getString(R.string.s_1_connect_a_computer_with_adb_installed_to_the_car_using), 16, TEXT))
        body.addView(label(command, 16, TEXT).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(0, dp(16), 0, dp(16))
        })
        body.addView(button(getString(R.string.copy_command), false) {
            getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(
                android.content.ClipData.newPlainText(getString(R.string.clipboard_usage_access), command))
            toast(getString(R.string.copied_to_the_car_clipboard_run_the_command_on_your_comput))
        }, matchButton(0, 56))
        body.addView(label(getString(R.string.cluster_adb_multi_device, packageName), 14, MUTED))
        body.addView(label(getString(R.string.s_3_tap_check_and_enable_below_this_enables_the_cluster_ma), 16, TEXT))
        val status = label(if (DiLink51ClusterMonitor.hasAccess(this)) getString(R.string.permission_enabled_ready) else getString(R.string.permission_not_enabled), 16, TEXT)
        body.addView(status)
        val dialog = appDialogBuilder().setTitle(getString(R.string.automatic_cluster_map_setup))
            .setView(ScrollView(appDialogContext()).apply { addView(body) })
            .setNegativeButton(getString(R.string.close), null)
            .setPositiveButton(getString(R.string.check_and_enable), null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (DiLink51ClusterMonitor.hasAccess(this)) {
                    AirPlayPersistence.saveClusterMapEnabled(this, true)
                    DiLink51ClusterLayout.saveAutomatic(this, true)
                    dialog.dismiss()
                    render()
                    toast(getString(R.string.automatic_map_enabled_open_the_cluster_map_card_or_select))
                    reconnectIfRunning()
                } else {
                    status.text = getString(R.string.still_waiting_for_usage_access_check_that_the_command_ran)
                }
            }
        }
        dialog.show()
    }

    private fun promptEnableUsbAutoConfirm() {
        if (UsbPermissionSetup.Permission.ACCESSIBILITY.granted(this)) {
            toast(getString(R.string.usb_auto_confirm_status_on))
            return
        }
        appDialogBuilder()
            .setTitle(getString(R.string.usb_auto_confirm_title))
            .setMessage(getString(R.string.usb_auto_confirm_dialog_msg))
            .setPositiveButton(getString(R.string.btn_auto_apply_permissions)) { _, _ ->
                autoApplyPermissions()
            }
            .setNeutralButton(getString(R.string.btn_open_accessibility_setting)) { _, _ ->
                if (!UsbAutoConfirmService.openSettings(this)) {
                    toast(getString(R.string.wheel_keys_no_settings))
                }
            }
            .setNegativeButton(getString(R.string.cancel)) { _, _ ->
                render()
            }
            .setOnCancelListener {
                render()
            }
            .show()
    }

    private fun cancelUsbPermissionSetup() {
        val operation = usbPermissionOperation
        usbPermissionOperation = null
        operation?.cancel()
        val dialog = usbPermissionDialog
        usbPermissionDialog = null
        dialog?.dismiss()
    }

    private fun autoApplyPermissions() {
        if (usbPermissionOperation != null || isFinishing || isDestroyed) return
        val operation = usbPermissionOperationFactory(applicationContext)
        usbPermissionOperation = operation
        val progress = appDialogBuilder()
            .setTitle(R.string.auto_grant_title)
            .setMessage(R.string.auto_grant_msg)
            .setNegativeButton(R.string.cancel) { _, _ -> cancelUsbPermissionSetup() }
            .create()
        usbPermissionDialog = progress
        progress.setOnCancelListener { cancelUsbPermissionSetup() }
        progress.setOnDismissListener {
            if (usbPermissionDialog === progress) cancelUsbPermissionSetup()
        }
        progress.show()
        Thread({
            val result = operation.run()
            handler.post {
                if (usbPermissionOperation !== operation || operation.isCancelled || isFinishing || isDestroyed) {
                    return@post
                }
                usbPermissionOperation = null
                usbPermissionDialog = null
                progress.dismiss()
                render()
                if (result.complete) {
                    appDialogBuilder()
                        .setTitle(R.string.auto_grant_success_title)
                        .setMessage(R.string.auto_grant_success_msg)
                        .setPositiveButton(R.string.close, null)
                        .show()
                } else {
                    val reason = when (result.access) {
                        LocalAdb.Access.NOT_APPROVED -> getString(R.string.auto_grant_confirm_msg)
                        LocalAdb.Access.UNSUPPORTED -> getString(R.string.adb_pairing_only)
                        else -> getString(R.string.auto_grant_incomplete)
                    }
                    showManualPermissionDialog(reason)
                }
            }
        }, "diplay-auto-permission").start()
    }

    private fun showManualPermissionDialog(reason: String) {
        val body = column().apply { setPadding(dp(20), dp(10), dp(20), dp(10)) }
        body.addView(label(reason, 15, MUTED).apply { setPadding(0, 0, 0, dp(12)) })

        val autoConfirmOn = UsbPermissionSetup.Permission.ACCESSIBILITY.granted(this)
        body.addView(button(if (autoConfirmOn) getString(R.string.usb_auto_confirm_status_on) else getString(R.string.btn_open_accessibility_setting), false) {
            if (!UsbAutoConfirmService.openSettings(this)) toast(getString(R.string.wheel_keys_no_settings))
        }, matchButton(0, 56))

        val overlayOn = CenterMapOverlay.permitted(this)
        body.addView(button(if (overlayOn) getString(R.string.center_map_overlay_allowed) else getString(R.string.btn_open_overlay_setting), false) {
            openOverlayPermission()
        }, matchButton(10, 56))

        UsbPermissionSetup.snapshot(this).forEach { (permission, granted) ->
            val title = getString(when (permission) {
                UsbPermissionSetup.Permission.ACCESSIBILITY -> R.string.usb_auto_confirm_title
                UsbPermissionSetup.Permission.USAGE -> R.string.center_map_auto_hide
                UsbPermissionSetup.Permission.OVERLAY -> R.string.btn_open_overlay_setting
            })
            body.addView(label("$title: ${getString(if (granted) R.string.permission_enabled_ready else R.string.permission_not_enabled)}", 14, if (granted) MUTED else WARNING))
        }
        val adbCmd = UsbPermissionSetup.manualCommand(packageName)
        body.addView(label(getString(R.string.manual_grant_cmd_hint), 14, MUTED).apply { setPadding(0, dp(12), 0, dp(6)) })
        body.addView(label(adbCmd, 13, TEXT).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setBackgroundColor(BUTTON)
        })
        body.addView(button(getString(R.string.copy_command), false) {
            getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(
                android.content.ClipData.newPlainText("DiPlay ADB Command", adbCmd)
            )
            toast(getString(R.string.copied_to_the_car_clipboard_run_the_command_on_your_comput))
        }, matchButton(8, 50))

        appDialogBuilder()
            .setTitle(getString(R.string.permissions_and_connection_help))
            .setView(ScrollView(appDialogContext()).apply { addView(body) })
            .setPositiveButton(getString(R.string.close)) { _, _ -> render() }
            .show()
    }

    /** Optional guidance-volume routing through the existing wheel service. */
    private fun navigationWheelControls(card: LinearLayout) {
        toggle(card, getString(R.string.settings_navigation_wheel_volume), getString(R.string.settings_navigation_wheel_volume_description),
            NavigationWheelSettings.enabled(this)) {
            NavigationWheelSettings.setEnabled(this, it)
            render()
        }
        if (!NavigationWheelSettings.enabled(this) || WheelKeyService.connected()) return
        card.addView(label(getString(R.string.settings_navigation_wheel_service_required), 14, WARNING))
        card.addView(button(getString(R.string.wheel_keys_open_settings), false) {
            if (!UsbAutoConfirmService.openSettings(this)) toast(getString(R.string.wheel_keys_no_settings))
        }, matchButton(10, 56))
        card.addView(button(getString(R.string.wheel_keys_enable_adb), false) {
            Thread({
                val access = WheelKeyService.enableOverAdb(this)
                runOnUiThread {
                    if (access != com.shilapi.xcertplay.adb.LocalAdb.Access.READY) {
                        toast(getString(R.string.wheel_keys_adb_failed, access.name))
                    }
                    render()
                }
            }, "diplay-navigation-wheel-enable").start()
        }, matchButton(10, 56))
    }

    /** Steering-wheel keys for the dashboard map zoom and the CarPlay joystick: the switches, the key service and the keys. */
    // One place for the key service setup, above every feature that needs it.
    private fun wheelKeysSettings(card: LinearLayout) {
        // The joystick and map zoom use BYD's media and custom keys.
        val byd = CarHotspotSetup.isBydHeadUnit(this)
        val zoomAvailable = wheelMapZoomAvailable()
        val vehicleKeysOn = WheelZoomSettings.joystick(this) ||
            (zoomAvailable && WheelZoomSettings.enabled(this))
        if (WheelZoomSettings.siriKey(this) || WheelZoomSettings.mediaPlayPause(this) || vehicleKeysOn) {
            wheelKeyServiceControls(card)
        }
        siriKeyControls(card)
        toggle(card, getString(R.string.wheel_media_play_pause),
            getString(R.string.wheel_media_play_pause_description),
            WheelZoomSettings.mediaPlayPause(this)) {
            WheelZoomSettings.setMediaPlayPause(this, it)
            render()
        }
        if (WheelZoomSettings.mediaPlayPause(this)) {
            wheelKeyAssignButton(card, WheelZoomSettings.Role.MEDIA_PLAY_PAUSE,
                getString(R.string.wheel_key_role_media_play_pause))
        }
        // It acts on BYD's short voice keys (327, 304) only, which other head units never send. Once on it
        // stays reachable, like the controls below, in case the package check misses the car.
        if (byd || WheelZoomSettings.siriLongPressOnly(this)) {
            toggle(card, getString(R.string.wheel_siri_long_press_only), getString(R.string.wheel_siri_long_press_only_description),
                WheelZoomSettings.siriLongPressOnly(this)) { WheelZoomSettings.setSiriLongPressOnly(this, it) }
        }
        // Any head unit: a paired keyboard, remote or rotary controller works alongside touch.
        toggle(card, getString(R.string.settings_external_controller), getString(R.string.settings_external_controller_description),
            AirPlayPersistence.loadExternalController(this)) { AirPlayPersistence.saveExternalController(this, it) }
        // Keep previously configured controls reachable even if package detection misses the car.
        if (byd || zoomAvailable || WheelZoomSettings.joystick(this)) wheelKeyControls(card)
    }

    // Map zoom only works where the dashboard map card used to show these controls.
    private fun wheelMapZoomAvailable(): Boolean {
        if (!AirPlayPersistence.loadClusterMapEnabled(this)) return false
        val adbCluster = AdbClusterRouter.enabled(this)
        if (DiLink51ClusterLayout.supported() && !adbCluster) return false
        // The wheel map zoom is driven by BYD media/custom keys; the Geely cluster has no such source yet.
        if (GeelyClusterDisplay.supported()) return false
        return adbCluster || ClusterMapPresentation.findDisplay(this) != null
    }

    private fun wheelKeyControls(card: LinearLayout) {
        val zoomAvailable = wheelMapZoomAvailable()
        if (zoomAvailable) {
            toggle(card, getString(R.string.wheel_map_zoom), getString(R.string.wheel_map_zoom_description),
                WheelZoomSettings.enabled(this)) {
                WheelZoomSettings.setEnabled(this, it)
                render()
            }
        }
        toggle(card, getString(R.string.wheel_joystick), getString(R.string.wheel_joystick_description),
            WheelZoomSettings.joystick(this)) {
            WheelZoomSettings.setJoystick(this, it)
            render()
        }
        val zoom = zoomAvailable && WheelZoomSettings.enabled(this)
        val joystick = WheelZoomSettings.joystick(this)
        if (!zoom && !joystick) return
        if (zoom) {
            val behaviours = WheelZoomSettings.Behaviour.entries
            choice(card, getString(R.string.wheel_zoom_behaviour),
                listOf(getString(R.string.wheel_zoom_behaviour_toggle), getString(R.string.wheel_zoom_behaviour_timed)),
                behaviours.indexOf(WheelZoomSettings.behaviour(this)), reconnects = false) {
                WheelZoomSettings.setBehaviour(this, behaviours[it])
            }
        }
        if (joystick) {
            toggle(card, getString(R.string.wheel_joystick_auto_off), getString(R.string.wheel_joystick_auto_off_description),
                WheelZoomSettings.joystickAutoOff(this)) { WheelZoomSettings.setJoystickAutoOff(this, it) }
        }
        for (role in WheelZoomSettings.Role.entries) {
            // A key can serve both: the mode key goes back in the joystick, the zoom keys move it.
            val zoomName = when (role) {
                WheelZoomSettings.Role.MODE -> R.string.wheel_key_role_mode
                WheelZoomSettings.Role.ZOOM_IN -> R.string.wheel_key_role_zoom_in
                WheelZoomSettings.Role.ZOOM_OUT -> R.string.wheel_key_role_zoom_out
                else -> null
            }.takeIf { zoom }
            val joystickName = when (role) {
                WheelZoomSettings.Role.MODE -> R.string.wheel_key_role_back
                WheelZoomSettings.Role.ZOOM_IN, WheelZoomSettings.Role.PREVIOUS -> R.string.wheel_key_role_previous
                WheelZoomSettings.Role.ZOOM_OUT, WheelZoomSettings.Role.NEXT -> R.string.wheel_key_role_next
                WheelZoomSettings.Role.JOYSTICK -> R.string.wheel_key_role_joystick
                WheelZoomSettings.Role.SELECT -> R.string.wheel_key_role_select
                WheelZoomSettings.Role.SIRI -> null
                WheelZoomSettings.Role.MEDIA_PLAY_PAUSE -> null
            }.takeIf { joystick }
            val names = listOfNotNull(zoomName, joystickName)
            if (names.isEmpty()) continue
            wheelKeyAssignButton(card, role, names.joinToString(" · ") { getString(it) })
        }
    }

    /** A wheel key that opens Siri on any car whose key reaches the key service. */
    private fun siriKeyControls(card: LinearLayout) {
        toggle(card, getString(R.string.wheel_siri_key), getString(R.string.wheel_siri_key_description),
            WheelZoomSettings.siriKey(this)) {
            WheelZoomSettings.setSiriKey(this, it)
            render()
        }
        if (!WheelZoomSettings.siriKey(this)) return
        toggle(card, getString(R.string.wheel_siri_double_press),
            getString(R.string.wheel_siri_double_press_description),
            WheelZoomSettings.siriDoublePress(this)) {
            WheelZoomSettings.setSiriDoublePress(this, it)
            render()
        }
        if (WheelZoomSettings.siriDoublePress(this)) {
            val intervals = WheelZoomSettings.SIRI_DOUBLE_PRESS_INTERVALS
            choice(card, getString(R.string.wheel_siri_double_press_interval),
                intervals.map { getString(R.string.fps_counter_millis, it) },
                intervals.indexOf(WheelZoomSettings.siriDoublePressIntervalMillis(this)), reconnects = false) {
                WheelZoomSettings.setSiriDoublePressIntervalMillis(this, intervals[it])
            }
            val delays = WheelZoomSettings.SIRI_TRIGGER_DELAYS
            choice(card, getString(R.string.wheel_siri_trigger_delay),
                delays.map { getString(R.string.fps_counter_millis, it) },
                delays.indexOf(WheelZoomSettings.siriTriggerDelayMillis(this)), reconnects = false) {
                WheelZoomSettings.setSiriTriggerDelayMillis(this, delays[it])
            }
        }
        wheelKeyAssignButton(card, WheelZoomSettings.Role.SIRI, getString(R.string.wheel_key_role_siri))
    }

    private fun wheelKeyServiceControls(card: LinearLayout) {
        val connected = WheelKeyService.connected()
        card.addView(label(getString(when {
            connected -> R.string.wheel_keys_service_on
            WheelKeyService.enabledInSettings(this) -> R.string.wheel_keys_service_starting
            else -> R.string.wheel_keys_service_off
        }), 14, if (connected) MUTED else WARNING))
        if (!connected) {
            card.addView(actionButton(getString(R.string.wheel_keys_enable_adb), false) {
                Thread({
                    val access = WheelKeyService.enableOverAdb(this)
                    runOnUiThread {
                        if (access != com.shilapi.xcertplay.adb.LocalAdb.Access.READY) {
                            toast(getString(R.string.wheel_keys_adb_failed, access.name))
                        }
                        render()
                    }
                }, "diplay-wheel-keys-enable").start()
            }, matchButton(10, 56))
            card.addView(button(getString(R.string.wheel_keys_open_settings), false) {
                if (!UsbAutoConfirmService.openSettings(this)) toast(getString(R.string.wheel_keys_no_settings))
            }, matchButton(10, 56))
        }
    }

    private fun wheelKeyAssignButton(card: LinearLayout, role: WheelZoomSettings.Role, name: String) {
        fun current(key: WheelKey? = WheelZoomSettings.key(this, role)) =
            getString(R.string.wheel_key_assign, name, key?.toString() ?: getString(R.string.wheel_key_none))
        lateinit var assign: android.widget.Button
        assign = button(current(), false) {
            // The first answer ends both listeners, so a later key cannot assign again or toast twice.
            var listening = true
            fun answer(show: () -> Unit) = runOnUiThread {
                if (!listening) return@runOnUiThread
                listening = false
                cancelKeyLearning()
                show()
                applyPendingAppearanceRender()
            }
            val cancelled = { answer { assign.text = current() } }
            val refused = { taken: WheelZoomSettings.Role ->
                answer {
                    assign.text = current()
                    toast(getString(R.string.wheel_key_in_use, getString(wheelKeyRoleName(taken))))
                }
            }
            val done = { key: WheelKey -> answer { assign.text = current(key) } }
            // Some cars send a key to this window but never to the service, so both listen. The window
            // goes first because arming it ends any earlier learning, the service's included.
            val inWindow = (role == WheelZoomSettings.Role.SIRI ||
                role == WheelZoomSettings.Role.MEDIA_PLAY_PAUSE) && learnInWindow(role, cancelled, refused, done)
            val started = WheelKeyService.learn(role, cancelled, refused) { _, key -> done(key) } || inWindow
            if (started) assign.text = getString(R.string.wheel_key_press, name)
            else toast(getString(R.string.wheel_keys_service_off))
        }
        card.addView(assign, matchButton(10, 56))
    }

    private fun wheelKeyRoleName(role: WheelZoomSettings.Role): Int = when (role) {
        WheelZoomSettings.Role.MODE -> R.string.wheel_key_role_mode
        WheelZoomSettings.Role.ZOOM_IN -> R.string.wheel_key_role_zoom_in
        WheelZoomSettings.Role.ZOOM_OUT -> R.string.wheel_key_role_zoom_out
        WheelZoomSettings.Role.JOYSTICK -> R.string.wheel_key_role_joystick
        WheelZoomSettings.Role.PREVIOUS -> R.string.wheel_key_role_previous
        WheelZoomSettings.Role.NEXT -> R.string.wheel_key_role_next
        WheelZoomSettings.Role.SELECT -> R.string.wheel_key_role_select
        WheelZoomSettings.Role.SIRI -> R.string.wheel_key_role_siri
        WheelZoomSettings.Role.MEDIA_PLAY_PAUSE -> R.string.wheel_key_role_media_play_pause
    }

    private class WindowKeyLearning(
        val role: WheelZoomSettings.Role,
        val cancelled: () -> Unit,
        val refused: (WheelZoomSettings.Role) -> Unit,
        val done: (WheelKey) -> Unit,
    )

    private fun learnInWindow(role: WheelZoomSettings.Role, cancelled: () -> Unit,
        refused: (WheelZoomSettings.Role) -> Unit, done: (WheelKey) -> Unit): Boolean {
        cancelKeyLearning()
        windowLearning = WindowKeyLearning(role, cancelled, refused, done)
        handler.postDelayed(endWindowLearning, WheelKeyService.LEARNING_TIMEOUT_MILLIS)
        return true
    }

    private fun cancelKeyLearning() {
        WheelKeyService.cancelLearning()
        handler.removeCallbacks(endWindowLearning)
        val cancelled = windowLearning?.cancelled
        windowLearning = null
        cancelled?.invoke()
        applyPendingAppearanceRender()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return super.dispatchKeyEvent(event)
        val action = windowLearningPresses.filter(
            Triple(event.deviceId, event.keyCode, event.scanCode),
            event.action == KeyEvent.ACTION_DOWN, event.repeatCount == 0,
        ) {
            val learning = windowLearning
            if (learning == null || event.keyCode == KeyEvent.KEYCODE_BACK) return@filter WheelZoomKeys.Action.PASS
            if (learning.role == WheelZoomSettings.Role.MEDIA_PLAY_PAUSE &&
                CarPlayRemoteKeys.isProtectedNavigationKey(event.keyCode)) {
                toast(getString(R.string.wheel_media_navigation_reserved))
                return@filter WheelZoomKeys.Action.CONSUME
            }
            val enabled = when (learning.role) {
                WheelZoomSettings.Role.SIRI -> WheelZoomSettings.siriKey(this)
                WheelZoomSettings.Role.MEDIA_PLAY_PAUSE -> WheelZoomSettings.mediaPlayPause(this)
                else -> false
            }
            if (inCall(this) || !enabled) {
                cancelKeyLearning()
                return@filter WheelZoomKeys.Action.PASS
            }
            handler.removeCallbacks(endWindowLearning)
            windowLearning = null
            val key = WheelKey.of(event)
            val taken = WheelZoomSettings.conflict(this, learning.role, key)
            if (taken != null) {
                Log.i(WheelKeyService.TAG, "${learning.role} key $key refused: it is the $taken key (learnt in the settings window)")
                learning.refused(taken)
            } else {
                WheelZoomSettings.assign(this, learning.role, key)
                Log.i(WheelKeyService.TAG, "${learning.role} key is now $key (learnt in the settings window)")
                learning.done(key)
            }
            WheelZoomKeys.Action.CONSUME
        }
        return action != WheelZoomKeys.Action.PASS || super.dispatchKeyEvent(event)
    }

    /** The 0.2.9 Dashboard song setting, shown once: in the BYD navigation card, or under Advanced vehicle data. */
    private fun clusterSongSwitch(card: LinearLayout) {
        toggle(card, getString(R.string.cluster_song),
            getString(R.string.cluster_song_description),
            BydOutputSettings.clusterSong(this), enabled = !adbSwitchChangePending) {
            BydOutputSettings.setClusterSong(this, it)
            if (it) checkAdbState(mayAsk = true)
            BydNavigationOutputs.clusterSongChanged(it)
            // The gate switch below depends on this one, so rebuild the card to show or hide it.
            render()
        }
        // Shown only while Dashboard song is on: the gate that makes BYD's music card appear.
        if (BydOutputSettings.clusterSong(this)) {
            toggle(card, getString(R.string.cluster_song_gate), getString(R.string.cluster_song_gate_description),
                BydOutputSettings.clusterSongGate(this), enabled = !adbSwitchChangePending) {
                BydOutputSettings.setClusterSongGate(this, it)
            }
        }
        toggle(card, getString(R.string.cluster_song_on_change), getString(R.string.cluster_song_on_change_description),
            BydOutputSettings.clusterSongOnChange(this), enabled = !adbSwitchChangePending) {
            BydOutputSettings.setClusterSongOnChange(this, it)
            BydNavigationOutputs.clusterSongOnChangeChanged()
        }
        toggle(card, getString(R.string.carplay_call_controls_experimental),
            getString(R.string.carplay_call_controls_experimental_description),
            BydOutputSettings.carPlayCallControls(this)) { applyCallKeys(it) }
        toggle(card, getString(R.string.carplay_calls_on_dashboard),
            getString(R.string.carplay_calls_on_dashboard_description),
            BydOutputSettings.carPlayCalls(this), enabled = !adbSwitchChangePending) { applyCarPlayCalls(it) }
    }

    private fun applyCallKeys(enabled: Boolean) {
        BydOutputSettings.setCarPlayCallControls(this, enabled)
        if (enabled && !WheelKeyService.connected()) {
            Thread({
                val access = WheelKeyService.enableOverAdb(this)
                if (access != com.shilapi.xcertplay.adb.LocalAdb.Access.READY) {
                    runOnUiThread { toast(getString(R.string.wheel_keys_adb_failed, access.name)) }
                }
            }, "diplay-call-keys-enable").start()
        }
    }

    private fun applyCarPlayCalls(enabled: Boolean) {
        BydOutputSettings.setCarPlayCalls(this, enabled)
        if (enabled) checkAdbState(mayAsk = true)
        BydNavigationOutputs.carPlayCallsChanged(enabled)
    }

    private fun advancedVehicleData(card: LinearLayout) {
        val legacyMode = BydOutputSettings.legacyVehicleProbe(this)
        card.addView(label(getString(R.string.advanced_vehicle_data_description), 14, MUTED)
            .apply { setPadding(0, dp(12), 0, 0) })
        choice(
            card,
            getString(R.string.vehicle_data_mode),
            listOf(
                getString(R.string.vehicle_data_mode_default),
                getString(R.string.vehicle_data_mode_legacy),
            ),
            if (legacyMode) 1 else 0,
            reconnects = false,
            announcesReconnect = vehicleDataSwitchesOn(),
            // A switch during ADB work would be dropped by the running step.
            enabled = !adbSwitchChangePending && !vehicleAdbWorkInProgress(),
        ) { selectVehicleDataMode(it == 1) }
        if (!legacyMode) {
            defaultVehicleData(card)
            return
        }
        val capabilities = displayedVehicleCapabilities()
        val adbText = when {
            vehicleProbeAuthorizationInProgress -> getString(R.string.adb_checking_may_ask)
            adbCheckInProgress -> getString(if (adbCheckMayAsk)
                R.string.adb_checking_may_ask else R.string.adb_checking)
            vehicleProbeInProgress || automaticVehicleValidationInProgress ->
                getString(R.string.probing_vehicle_data)
            adbCheckFailed -> getString(R.string.adb_check_failed)
            adbAccessState == null && capabilities != null -> getString(R.string.vehicle_probe_saved_automatic)
            adbAccessState == null -> getString(R.string.adb_not_checked)
            else -> adbLinkStatusText(requireNotNull(adbAccessState))
        }
        val healthy = capabilities != null && !adbCheckFailed && vehicleProbeOutcome?.error == null &&
            pendingVehicleLostFields.isEmpty() &&
            (adbAccessState == null || adbAccessState == BydAdbAccess.State.READY)
        card.addView(label(adbText, 14, if (healthy) MUTED else WARNING)
            .apply { setPadding(0, dp(12), 0, 0) })
        if (capabilities != null) {
            showVehicleProbeResults(card, capabilities)
            showVehicleDataSettings(card, capabilities)
        }
        if (vehicleProbeAuthorizationInProgress || adbCheckInProgress ||
            vehicleProbeInProgress || automaticVehicleValidationInProgress) return
        vehicleProbeOutcome?.error?.let {
            card.addView(label(getString(R.string.vehicle_probe_failed, it), 14, WARNING)
                .apply { setPadding(0, dp(10), 0, 0) })
        }
        if (pendingVehicleLostFields.isNotEmpty()) {
            card.addView(label(
                getString(
                    R.string.vehicle_probe_lost_saved_fields,
                    localizedVehicleFields(pendingVehicleLostFields),
                ),
                14,
                WARNING,
            ).apply { setPadding(0, dp(10), 0, 0) })
            card.addView(button(getString(R.string.replace_saved_vehicle_data_anyway), false) {
                replaceSavedVehicleDataAnyway()
            }, matchButton(10, 56))
        }
        val needsUserAction = capabilities == null || adbCheckFailed || vehicleProbeOutcome?.error != null ||
            pendingVehicleLostFields.isNotEmpty() ||
            adbAccessState in setOf(BydAdbAccess.State.NOT_APPROVED, BydAdbAccess.State.ADB_OFF, BydAdbAccess.State.PAIRING_ONLY)
        if (needsUserAction) {
            val title = if (adbAccessState == BydAdbAccess.State.NOT_APPROVED) {
                R.string.request_adb_authorization
            } else if (capabilities == null) {
                R.string.probe_adb_and_vehicle_data
            } else {
                R.string.probe_vehicle_data_again
            }
            card.addView(button(getString(title), false) {
                probeVehicleData(mayAsk = true)
            }.apply { isEnabled = !adbSwitchChangePending && !adbCheckInProgress }, matchButton(10, 56))
        }
    }

    private fun defaultVehicleData(card: LinearLayout) {
        val adbText = when {
            vehicleProbeAuthorizationInProgress -> getString(R.string.adb_checking_may_ask)
            adbCheckInProgress -> getString(if (adbCheckMayAsk)
                R.string.adb_checking_may_ask else R.string.adb_checking)
            vehicleProbeInProgress -> getString(R.string.probing_vehicle_data)
            adbCheckFailed -> getString(R.string.adb_check_failed)
            adbAccessState == null -> getString(R.string.adb_not_checked)
            else -> adbLinkStatusText(requireNotNull(adbAccessState))
        }
        val healthy = !adbCheckFailed && vehicleProbeOutcome?.error == null &&
            (adbAccessState == null || adbAccessState == BydAdbAccess.State.READY)
        card.addView(label(adbText, 14, if (healthy) MUTED else WARNING)
            .apply { setPadding(0, dp(12), 0, 0) })
        val busy = vehicleProbeAuthorizationInProgress || adbCheckInProgress || vehicleProbeInProgress
        if (!busy && adbAccessState == BydAdbAccess.State.READY) {
            defaultVehicleStatus?.let { showDefaultVehicleReadings(card, it) }
        }
        vehicleProbeOutcome?.error?.let {
            card.addView(label(getString(R.string.vehicle_probe_failed, it), 14, WARNING)
                .apply { setPadding(0, dp(10), 0, 0) })
        }
        showVehicleDataSettings(card, capabilities = null)
        if (!busy) {
            card.addView(button(getString(R.string.check_adb_access), false) {
                checkAdbState(mayAsk = true)
            }.apply { isEnabled = !adbSwitchChangePending }, matchButton(10, 56))
        }
    }

    /** The last default-mode reads; a value an enabled switch needs is a warning when missing. */
    private fun showDefaultVehicleReadings(card: LinearLayout, status: BydAdbAccess.Status) {
        fun reading(value: String?, unreadable: Int, needed: Boolean) {
            val text = value ?: getString(unreadable).takeIf { needed } ?: return
            card.addView(label(text, 14, if (value != null) MUTED else WARNING))
        }
        val battery = status.batteryPercent?.let { percent ->
            status.rangeKm?.let { getString(R.string.adb_battery_reading, percent.roundToInt(), it) }
        }
        reading(battery, R.string.adb_battery_unreadable, BydOutputSettings.batteryToIphone(this))
        reading(status.speedKmh?.let { getString(R.string.adb_vehicle_speed_reading, it.roundToInt()) },
            R.string.adb_vehicle_speed_unreadable, BydOutputSettings.wheelSpeedToIphone(this))
        reading(status.gear?.let { getString(R.string.adb_vehicle_gear_reading, it.letter.toString()) },
            R.string.adb_vehicle_gear_unreadable,
            BydOutputSettings.wheelSpeedToIphone(this) || BydOutputSettings.videoWhileParked(this))
    }

    private fun selectVehicleDataMode(legacyMode: Boolean) {
        if (adbSwitchChangePending) return
        // A stale mode dialog must also invalidate a probe when the Boolean stays the same.
        synchronized(vehicleOperationLock) { vehicleProbeGeneration++ }
        vehicleProbeAuthorizationInProgress = false
        vehicleProbeInProgress = false
        if (!legacyMode) {
            cancelAutomaticVehicleValidationForUserOperation(resumeAfter = false)
            synchronized(vehicleOperationLock) {
                BydOutputSettings.setLegacyVehicleProbe(this, false)
            }
            vehicleProbeOutcome = null
            pendingVehicleReplacement = null
            pendingVehicleLostFields = emptySet()
            defaultVehicleStatus = null
            render()
            // The session was built from the legacy probe; apply once the default reads succeed.
            vehicleDataReconnectPending = vehicleDataSwitchesOn()
            if (vehicleDataReconnectPending) checkAdbState(mayAsk = true)
            return
        }
        if (BydVehicleFieldStore.load(this) == null) {
            probeVehicleData(mayAsk = true, activateLegacyModeOnSuccess = true)
            return
        }
        synchronized(vehicleOperationLock) {
            BydOutputSettings.setLegacyVehicleProbe(this, true)
        }
        vehicleProbeOutcome = null
        pendingVehicleReplacement = null
        pendingVehicleLostFields = emptySet()
        scheduleAutomaticVehicleValidation()
        render()
        // With every vehicle-data switch off, the mode changes nothing CarPlay was told.
        if (vehicleDataSwitchesOn()) reconnectForVehicleSetting()
    }

    // Probe results are saved before they are shown, so the saved snapshot is the newest without
    // trusting the clock.
    private fun displayedVehicleCapabilities(): BydVehicleCapabilities? =
        BydVehicleFieldStore.load(this) ?: vehicleProbeOutcome?.capabilities

    private fun localizedVehicleFields(fields: Set<BydVehicleField>): String = fields.map { field ->
        getString(when (field) {
            BydVehicleField.SPEED -> R.string.vehicle_field_speed
            BydVehicleField.GEAR -> R.string.vehicle_field_gear
            BydVehicleField.SOC, BydVehicleField.RANGE, BydVehicleField.REMAINING_KWH ->
                R.string.vehicle_field_battery
            BydVehicleField.BMS_STATE -> R.string.vehicle_field_charging
        })
    }.distinct().joinToString()

    private fun replaceSavedVehicleDataAnyway() {
        val candidate = pendingVehicleReplacement ?: return
        // Never over a snapshot saved since the comparison; a failed write is shown, not thrown.
        val error = runCatching {
            BydVehicleFieldStore.replaceAnyway(applicationContext, pendingVehicleReplacementExpected, candidate)
        }.fold(
            onSuccess = { replaced -> if (replaced) null else getString(R.string.vehicle_probe_snapshot_changed) },
            onFailure = { it.message ?: it.javaClass.simpleName },
        )
        Log.i(BYD_VEHICLE_TAG, "user replaced saved vehicle data error=${error ?: "none"}")
        pendingVehicleReplacement = null
        pendingVehicleLostFields = emptySet()
        vehicleProbeOutcome = error?.let { BydVehicleProbeOutcome(BydAdbAccess.State.READY, error = it) }
        render()
    }

    private fun showVehicleProbeResults(card: LinearLayout, capabilities: BydVehicleCapabilities) {
        val catalogFields = capabilities.fields.values.count { it.address?.source == BydFieldSource.FIRMWARE }
        card.addView(label(getString(if (capabilities.catalogAvailable)
            R.string.vehicle_probe_catalog_ready else R.string.vehicle_probe_catalog_fallback, catalogFields),
            14, if (capabilities.catalogAvailable) MUTED else WARNING).apply { setPadding(0, dp(14), 0, 0) })

        val speed = capabilities.result(BydVehicleField.SPEED)
        val speedValue = speed.value
        val speedText = when {
            speedValue != null -> getString(R.string.adb_vehicle_speed_reading, speedValue.roundToInt())
            speed.supported -> getString(R.string.vehicle_probe_cached_supported, getString(R.string.vehicle_field_speed))
            else -> getString(R.string.adb_vehicle_speed_unreadable)
        }
        card.addView(label(speedText, 14, if (speed.supported) MUTED else WARNING))
        val gear = capabilities.result(BydVehicleField.GEAR)
        val gearValue = gear.value
        val gearText = when {
            gearValue != null -> getString(R.string.adb_vehicle_gear_reading, gearLetter(gearValue.toInt()))
            gear.supported -> getString(R.string.vehicle_probe_cached_supported, getString(R.string.vehicle_field_gear))
            else -> getString(R.string.adb_vehicle_gear_unreadable)
        }
        card.addView(label(gearText, 14, if (gear.supported) MUTED else WARNING))

        if (capabilities.batterySupported) {
            val percentValue = capabilities.result(BydVehicleField.SOC).value
            val rangeValue = capabilities.result(BydVehicleField.RANGE).value
            val energy = capabilities.result(BydVehicleField.REMAINING_KWH).value
            card.addView(label(if (percentValue == null || rangeValue == null) {
                getString(R.string.vehicle_probe_cached_supported, getString(R.string.vehicle_field_battery))
            } else if (energy != null) {
                getString(R.string.vehicle_probe_battery_reading,
                    percentValue.roundToInt(), rangeValue.roundToInt(), energy)
            } else {
                getString(R.string.vehicle_probe_battery_without_energy,
                    percentValue.roundToInt(), rangeValue.roundToInt())
            }, 14, if (energy != null || percentValue == null) MUTED else WARNING))
        } else {
            card.addView(label(getString(R.string.adb_battery_unreadable), 14, WARNING))
        }
        val charging = capabilities.result(BydVehicleField.BMS_STATE)
        val chargingValue = charging.value
        val chargingText = when {
            chargingValue != null -> getString(R.string.vehicle_probe_charging_state, chargingValue.toInt())
            charging.supported -> getString(R.string.vehicle_probe_cached_supported, getString(R.string.vehicle_field_charging))
            else -> getString(R.string.vehicle_probe_charging_unreadable)
        }
        card.addView(label(chargingText, 14, if (charging.supported) MUTED else WARNING))
    }

    private fun showVehicleDataSettings(card: LinearLayout, capabilities: BydVehicleCapabilities?) {
        toggle(card, getString(R.string.bt_suspend_during_carplay), getString(R.string.bt_suspend_during_carplay_description),
            AirPlayPersistence.loadBtSuspendDuringCarplay(this), enabled = !adbSwitchChangePending) {
            AirPlayPersistence.saveBtSuspendDuringCarplay(this, it)
            markReconnectNeeded()
            if (it) checkAdbState(mayAsk = true)
        }
        if (AirPlayPersistence.loadBtSuspendDuringCarplay(this)) {
            val delays = listOf(5, 10, 15, 30)
            choice(card, getString(R.string.bt_suspend_delay), delays.map { getString(R.string.bt_suspend_delay_option, it) },
                delays.indexOf(AirPlayPersistence.loadBtSuspendDelaySeconds(this)).coerceAtLeast(0), reconnects = false) {
                AirPlayPersistence.saveBtSuspendDelaySeconds(this, delays[it])
                markReconnectNeeded()
            }
        }
        if (capabilities == null || capabilities.batterySupported) {
            toggle(card, getString(R.string.car_battery_for_the_iphone),
                getString(R.string.car_battery_for_the_iphone_description),
                BydOutputSettings.batteryToIphone(this), enabled = !adbSwitchChangePending) {
                BydOutputSettings.setBatteryToIphone(this, it)
                onVehicleDataSettingChanged(it)
            }
            val connectors = EvChargingConnectors.entries
            choice(card, getString(R.string.charging_connectors), connectors.map { it.localizedLabel(this) },
                connectors.indexOf(BydOutputSettings.chargingConnectors(this))) {
                BydOutputSettings.setChargingConnectors(this, connectors[it])
            }
            val lowCharge = BydOutputSettings.lowChargePresets
            choice(card, getString(R.string.low_charge_warning), lowCharge.map {
                    getString(if (it == BydOutputSettings.DEFAULT_LOW_CHARGE_PERCENT)
                        R.string.percent_default else R.string.percent_value, it)
                }, lowCharge.indexOf(BydOutputSettings.lowChargePercent(this)).coerceAtLeast(0), reconnects = false) {
                BydOutputSettings.setLowChargePercent(this, lowCharge[it])
            }
        }
        if (capabilities == null || capabilities.motionSupported) {
            toggle(card, getString(R.string.wheel_speed_for_tunnels),
                getString(R.string.wheel_speed_for_tunnels_description),
                BydOutputSettings.wheelSpeedToIphone(this), enabled = !adbSwitchChangePending) {
                BydOutputSettings.setWheelSpeedToIphone(this, it)
                onVehicleDataSettingChanged(it)
            }
        }
        if (capabilities == null || capabilities.gearSupported) {
            toggle(card, getString(R.string.video_while_parked),
                getString(R.string.video_while_parked_description),
                BydOutputSettings.videoWhileParked(this), enabled = !adbSwitchChangePending) {
                BydOutputSettings.setVideoWhileParked(this, it)
                onVehicleDataSettingChanged(it)
            }
        }
    }

    private fun onVehicleDataSettingChanged(enabled: Boolean) {
        if (!enabled) {
            reconnectForVehicleSetting()
        } else if (BydOutputSettings.legacyVehicleProbe(this)) {
            scheduleAutomaticVehicleValidation()
            reconnectForVehicleSetting()
        } else {
            // Default mode applies the switch once a check reads what the enabled switches need.
            vehicleDataReconnectPending = true
            checkAdbState(mayAsk = true)
        }
    }

    // The approval dialog can open only after an explicit user action.
    private fun checkAdbState(mayAsk: Boolean) {
        if (adbSwitchChangePending || vehicleAdbWorkInProgress()) return
        val legacy = BydOutputSettings.legacyVehicleProbe(this)
        // Only a validation this check interrupts runs again; a Dashboard switch needs no vehicle check.
        cancelAutomaticVehicleValidationForUserOperation(
            resumeAfter = automaticVehicleValidationInProgress || automaticVehicleValidationPending,
        )
        val generation = ++adbCheckGeneration
        adbCheckInProgress = true
        adbCheckMayAsk = mayAsk
        adbCheckFailed = false
        render()
        val backend = BydVehicleSettingsBackendProvider.current
        backend.execute("diplay-adb-state") {
            val result = runCatching {
                if (legacy) {
                    BydAdbAccess.Status(backend.checkState(applicationContext, mayAsk))
                } else {
                    // The default battery path must publish its first sample before CarPlay reconnects.
                    backend.check(applicationContext, mayAsk)
                }
            }
            runOnUiThread {
                val current = generation == adbCheckGeneration
                if (current) {
                    adbCheckInProgress = false
                    adbCheckMayAsk = false
                }
                if (!current || isFinishing || isDestroyed) return@runOnUiThread
                adbCheckFailed = result.isFailure
                val status = result.getOrNull()
                adbAccessState = status?.state
                if (!legacy) defaultVehicleStatus = status
                if (!legacy && adbAccessState == BydAdbAccess.State.READY) {
                    vehicleProbeOutcome = null
                }
                render()
                // A check the driver asked for also says its result where they look: the status line
                // above the button changed so quietly that the button seemed to do nothing (#724).
                if (mayAsk) toast(status?.state?.let(::adbLinkStatusText) ?: getString(R.string.adb_check_failed))
                // Unreadable data keeps the current connection; the page shows what is missing.
                if (!legacy && vehicleDataReconnectPending && status?.state == BydAdbAccess.State.READY &&
                    enabledVehicleDataReadable(null, status)) {
                    vehicleDataReconnectPending = false
                    reconnectForVehicleSetting()
                }
                runPendingAutomaticVehicleValidation()
            }
        }
    }

    /** First probe or user retry: one click handles ADB authorization, probing and persistence. */
    private fun probeVehicleData(mayAsk: Boolean) =
        probeVehicleData(mayAsk, activateLegacyModeOnSuccess = false)

    private fun probeVehicleData(mayAsk: Boolean, activateLegacyModeOnSuccess: Boolean) {
        if (adbSwitchChangePending || vehicleAdbWorkInProgress()) return
        val expectedLegacyMode = BydOutputSettings.legacyVehicleProbe(this)
        val expectedSnapshot = cancelAutomaticVehicleValidationForUserOperation(resumeAfter = false)
        val generation = ++vehicleProbeGeneration
        vehicleProbeAuthorizationInProgress = mayAsk
        vehicleProbeInProgress = !mayAsk
        adbCheckFailed = false
        pendingVehicleReplacement = null
        pendingVehicleLostFields = emptySet()
        Log.i(BYD_VEHICLE_TAG, "user vehicle probe starting mayAsk=$mayAsk")
        render()
        val backend = BydVehicleSettingsBackendProvider.current
        backend.execute("diplay-byd13-probe") {
            val app = applicationContext
            val attempt = runCatching {
                val access = backend.checkState(app, mayAsk)
                if (access != BydAdbAccess.State.READY) {
                    VehicleProbeAttempt(BydVehicleProbeOutcome(access))
                } else {
                    runOnUiThread {
                        if (generation == vehicleProbeGeneration && !isFinishing && !isDestroyed) {
                            vehicleProbeAuthorizationInProgress = false
                            vehicleProbeInProgress = true
                            render()
                        }
                    }
                    var candidate = backend.probe(app, persist = false)
                    if (candidate.access == BydAdbAccess.State.NOT_APPROVED) {
                        // adbd confirms "Always allow" before it saves the key, so this new connection can be early.
                        Log.i(BYD_VEHICLE_TAG, "probe connection not approved yet; retrying once")
                        Thread.sleep(ADB_KEY_SAVE_WAIT_MILLIS)
                        candidate = backend.probe(app, persist = false)
                    }
                    val candidateCapabilities = candidate.capabilities
                    when {
                        candidate.access == BydAdbAccess.State.NOT_APPROVED -> VehicleProbeAttempt(
                            outcome = candidate,
                            allowedOnlyOnce = true,
                        )
                        candidateCapabilities == null -> VehicleProbeAttempt(candidate)
                        else -> {
                            // Invalidation must guard persistence/publication, not only the UI callback.
                            val replacement = synchronized(vehicleOperationLock) {
                                if (generation != vehicleProbeGeneration ||
                                    BydOutputSettings.legacyVehicleProbe(app) != expectedLegacyMode) null
                                else BydVehicleFieldStore.replaceAutomatically(
                                    app,
                                    expectedSnapshot,
                                    candidateCapabilities,
                                )
                            } ?: return@runCatching VehicleProbeAttempt(
                                outcome = BydVehicleProbeOutcome(candidate.access),
                                snapshotChanged = true,
                            )
                            when {
                                replacement.saved -> VehicleProbeAttempt(candidate)
                                replacement.snapshotChanged -> VehicleProbeAttempt(
                                    outcome = candidate,
                                    snapshotChanged = true,
                                )
                                else -> VehicleProbeAttempt(
                                    outcome = BydVehicleProbeOutcome(candidate.access),
                                    heldCandidate = candidateCapabilities,
                                    lostFields = replacement.lostFields,
                                )
                            }
                        }
                    }
                }
            }.getOrElse { error ->
                VehicleProbeAttempt(
                    BydVehicleProbeOutcome(
                        BydAdbAccess.State.READY,
                        error = error.message ?: error.javaClass.simpleName,
                    ),
                )
            }
            runOnUiThread {
                val current = generation == vehicleProbeGeneration
                if (current) {
                    vehicleProbeAuthorizationInProgress = false
                    vehicleProbeInProgress = false
                }
                if (!current || isFinishing || isDestroyed) return@runOnUiThread
                pendingVehicleReplacement = attempt.heldCandidate
                pendingVehicleReplacementExpected = expectedSnapshot
                pendingVehicleLostFields = attempt.lostFields
                vehicleProbeOutcome = when {
                    attempt.allowedOnlyOnce -> attempt.outcome.copy(
                        error = getString(R.string.vehicle_probe_allowed_once),
                    )
                    attempt.snapshotChanged -> attempt.outcome.copy(
                        capabilities = null,
                        error = getString(R.string.vehicle_probe_snapshot_changed),
                    )
                    else -> attempt.outcome
                }
                adbAccessState = attempt.outcome.access
                val activatedLegacyMode = activateLegacyModeOnSuccess &&
                    vehicleProbeOutcome?.capabilities != null
                if (activatedLegacyMode) {
                    BydOutputSettings.setLegacyVehicleProbe(this, true)
                }
                if (vehicleProbeOutcome?.capabilities != null) automaticVehicleValidationStarted = true
                Log.i(
                    BYD_VEHICLE_TAG,
                    "user vehicle probe access=${attempt.outcome.access} " +
                        "saved=${vehicleProbeOutcome?.capabilities != null} " +
                        "lost=${attempt.lostFields.joinToString()} " +
                        "error=${vehicleProbeOutcome?.error ?: "none"}",
                )
                render()
                if (activatedLegacyMode && vehicleDataSwitchesOn()) reconnectForVehicleSetting()
                runPendingAutomaticVehicleValidation()
            }
        }
    }

    /**
     * After the first saved probe, validation is automatic and never asks for authorization. ADB
     * transport failure keeps the saved snapshot; only two complete READY-but-unreadable checks
     * trigger one automatic field re-probe.
     */
    private fun validateSavedVehicleConfigurationAutomatically() {
        if (!BydOutputSettings.legacyVehicleProbe(this)) return
        val saved = BydVehicleFieldStore.load(applicationContext) ?: return
        if (adbSwitchChangePending || vehicleAdbWorkInProgress()) {
            automaticVehicleValidationPending = true
            return
        }
        if (automaticVehicleValidationInProgress) {
            // A request during a run, such as a switch just turned on, runs once this one ends.
            automaticVehicleValidationPending = true
            return
        }
        if (automaticVehicleValidationStarted) return
        automaticVehicleValidationStarted = true
        automaticVehicleValidationInProgress = true
        val generation = ++vehicleValidationGeneration
        Log.i(BYD_VEHICLE_TAG, "automatic vehicle validation starting savedFirmware=${saved.firmwareKey}")
        if (page == "settings" && bydVehicleAdvancedExpanded) render()
        val backend = BydVehicleSettingsBackendProvider.current
        backend.execute("diplay-byd13-auto-validate") {
            val app = applicationContext
            val validation = runCatching {
                var status = backend.check(app, mayAsk = false)
                var outcome: BydVehicleProbeOutcome? = null
                var heldCandidate: BydVehicleCapabilities? = null
                var lostFields: Set<BydVehicleField> = emptySet()
                var snapshotChanged = false
                var readable = status.state == BydAdbAccess.State.READY && enabledVehicleDataReadable(saved, status)
                if (status.state == BydAdbAccess.State.READY && !enabledVehicleDataReadable(saved, status)) {
                    Log.w(BYD_VEHICLE_TAG, "saved vehicle fields unreadable; validating once more")
                    try {
                        Thread.sleep(VEHICLE_VALIDATION_RETRY_MILLIS)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                    }
                    // A cancelled validation reads nothing more alongside the operation that replaced it.
                    if (generation != vehicleValidationGeneration) {
                        return@runCatching VehicleValidationAttempt(
                            status = status,
                            snapshotChanged = true,
                        )
                    }
                    status = backend.check(app, mayAsk = false)
                    readable = status.state == BydAdbAccess.State.READY && enabledVehicleDataReadable(saved, status)
                    if (status.state == BydAdbAccess.State.READY && !readable) {
                        if (generation != vehicleValidationGeneration) {
                            return@runCatching VehicleValidationAttempt(
                                status = status,
                                snapshotChanged = true,
                            )
                        }
                        Log.w(BYD_VEHICLE_TAG, "saved vehicle fields still unreadable; automatic re-probe starting")
                        val candidate = backend.probe(app, persist = false)
                        if (generation != vehicleValidationGeneration) {
                            return@runCatching VehicleValidationAttempt(
                                status = status,
                                snapshotChanged = true,
                            )
                        }
                        outcome = candidate
                        candidate.capabilities?.let { next ->
                            val replacement = synchronized(vehicleOperationLock) {
                                if (generation != vehicleValidationGeneration) null
                                else BydVehicleFieldStore.replaceAutomatically(app, saved, next)
                            } ?: return@runCatching VehicleValidationAttempt(
                                status = status,
                                snapshotChanged = true,
                            )
                            when {
                                replacement.saved -> Unit
                                replacement.snapshotChanged -> {
                                    snapshotChanged = true
                                    outcome = null
                                }
                                else -> {
                                    heldCandidate = next
                                    lostFields = replacement.lostFields
                                    outcome = BydVehicleProbeOutcome(candidate.access)
                                }
                            }
                        }
                    }
                }
                VehicleValidationAttempt(
                    status = status,
                    outcome = outcome,
                    heldCandidate = heldCandidate,
                    lostFields = lostFields,
                    snapshotChanged = snapshotChanged,
                    savedFieldsReadable = readable,
                )
            }
            runOnUiThread {
                val current = generation == vehicleValidationGeneration
                if (current) automaticVehicleValidationInProgress = false
                if (!current || isFinishing || isDestroyed) return@runOnUiThread
                adbCheckFailed = validation.isFailure
                validation.exceptionOrNull()?.let { Log.w(BYD_VEHICLE_TAG, "automatic vehicle validation failed", it) }
                validation.getOrNull()?.let { result ->
                    adbAccessState = result.outcome?.access ?: result.status.state
                    when {
                        result.snapshotChanged -> Unit
                        result.savedFieldsReadable && result.outcome == null -> {
                            // An open offer to replace stays: this check may not have read its lost fields.
                            vehicleProbeOutcome = null
                        }
                        result.lostFields.isNotEmpty() -> {
                            vehicleProbeOutcome = result.outcome
                            pendingVehicleReplacement = result.heldCandidate
                            pendingVehicleReplacementExpected = saved
                            pendingVehicleLostFields = result.lostFields
                        }
                        result.outcome != null -> {
                            vehicleProbeOutcome = result.outcome
                            pendingVehicleReplacement = null
                            pendingVehicleLostFields = emptySet()
                        }
                    }
                    Log.i(
                        BYD_VEHICLE_TAG,
                        "automatic vehicle validation access=${adbAccessState} " +
                            "reprobed=${result.outcome != null} " +
                            "saved=${result.outcome?.capabilities != null && result.lostFields.isEmpty()} " +
                            "lost=${result.lostFields.joinToString()} " +
                            "snapshotChanged=${result.snapshotChanged} " +
                            "error=${result.outcome?.error ?: "none"}",
                    )
                }
                if (page == "settings" && bydVehicleAdvancedExpanded) {
                    render()
                }
                runPendingAutomaticVehicleValidation()
            }
        }
    }

    private fun scheduleAutomaticVehicleValidation() {
        if (!BydOutputSettings.legacyVehicleProbe(this)) {
            automaticVehicleValidationPending = false
            handler.removeCallbacks(automaticVehicleValidation)
            return
        }
        automaticVehicleValidationStarted = false
        automaticVehicleValidationPending = true
        handler.removeCallbacks(automaticVehicleValidation)
        handler.post(automaticVehicleValidation)
    }

    private fun cancelAutomaticVehicleValidationForUserOperation(
        resumeAfter: Boolean,
    ): BydVehicleCapabilities? = synchronized(vehicleOperationLock) {
        handler.removeCallbacks(automaticVehicleValidation)
        automaticVehicleValidationPending = resumeAfter
        if (resumeAfter) automaticVehicleValidationStarted = false
        vehicleValidationGeneration++
        automaticVehicleValidationInProgress = false
        BydVehicleFieldStore.load(applicationContext)
    }

    private fun runPendingAutomaticVehicleValidation() {
        if (!automaticVehicleValidationPending || adbSwitchChangePending ||
            vehicleAdbWorkInProgress() || automaticVehicleValidationInProgress) return
        handler.removeCallbacks(automaticVehicleValidation)
        handler.post(automaticVehicleValidation)
    }

    /** Whether [status] has every reading an enabled switch needs; null [capabilities] is default mode. */
    private fun enabledVehicleDataReadable(
        capabilities: BydVehicleCapabilities?,
        status: BydAdbAccess.Status,
    ): Boolean {
        if (BydOutputSettings.batteryToIphone(this) && capabilities?.batterySupported != false &&
            (status.batteryPercent == null || status.rangeKm == null)) return false
        if (BydOutputSettings.wheelSpeedToIphone(this) && capabilities?.motionSupported != false &&
            (status.speedKmh == null || status.gear == null)) return false
        if (BydOutputSettings.videoWhileParked(this) && capabilities?.gearSupported != false && status.gear == null) return false
        return true
    }

    private fun adbOffText(): Int {
        // #1002: on DiLink UI7.0 the developer-options switch can stay on while nothing listens on 5555.
        val adbEnabled = Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        return if (adbEnabled) R.string.adb_network_not_answering else R.string.adb_off
    }

    private fun adbLinkStatusText(state: BydAdbAccess.State): String = when (state) {
        BydAdbAccess.State.READY -> getString(R.string.adb_access_ready)
        BydAdbAccess.State.NOT_APPROVED -> getString(R.string.adb_enabled_not_approved)
        BydAdbAccess.State.ADB_OFF -> getString(adbOffText())
        BydAdbAccess.State.PAIRING_ONLY -> getString(R.string.adb_pairing_only)
    }

    private fun gearLetter(value: Int): String = when (value) {
        1 -> "P"
        2 -> "R"
        3 -> "N"
        else -> "D"
    }

    private fun reconnectForVehicleSetting() {
        if (CarPlayBackgroundSession.hasSession()) connect(AirPlayPersistence.loadWirelessEnabled(this))
    }

    private fun vehicleDataSwitchesOn() = BydOutputSettings.batteryToIphone(this) ||
        BydOutputSettings.wheelSpeedToIphone(this) || BydOutputSettings.videoWhileParked(this)

    private fun hasPreciseLocation() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // The cluster screen is described at connection time, so a running session reconnects over
    // its current link. The position choices need no call: getString(R.string.apply_and_reconnect) already does it.
    private fun clusterSafeAreaControls(card: LinearLayout) {
        val rect = AirPlayPersistence.loadClusterSafeAreaRect(this)
            ?: DiLink4ClusterDisplay.defaultSafeAreaRect(
                markerXPercent = AirPlayPersistence.loadClusterMarkerXPercent(this),
                markerYPercent = AirPlayPersistence.loadClusterMarkerYPercent(this))
        card.addView(label(getString(R.string.safe_area_mapping_summary,
            rect.width, rect.height, rect.left, rect.top, 1920, 720), 14, MUTED))
        card.addView(actionButton(getString(R.string.cluster_safe_area_edit), false) {
            openClusterSafeAreaEditor()
        }, matchButton(10, 56))
        card.addView(button(getString(R.string.cluster_safe_area_reset), false) {
            AirPlayPersistence.clearClusterSafeAreaRect(this)
            render()
            markReconnectNeeded()
        }, matchButton(10, 56))
        card.addView(label(getString(R.string.cluster_safe_area_hint), 14, MUTED))
    }

    private fun openClusterSafeAreaEditor() {
        clusterSafeAreaDialog?.dismiss()
        val previewOwner = Any()
        val initial = AirPlayPersistence.loadClusterSafeAreaRect(this)
            ?: DiLink4ClusterDisplay.defaultSafeAreaRect(
                markerXPercent = AirPlayPersistence.loadClusterMarkerXPercent(this),
                markerYPercent = AirPlayPersistence.loadClusterMarkerYPercent(this))
        val editor = SafeAreaEditorView(this).apply {
            setBackgroundColor(SURFACE)
            setRect(initial, 1920, 720)
        }
        // A standalone dialog gives the weighted preview an exact available height.
        // AlertDialog's wrap-content custom panel can collapse it to zero.
        val dialog = appDialog().apply { requestWindowFeature(Window.FEATURE_NO_TITLE) }
        val panel = column().apply {
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setBackgroundColor(SURFACE)
        }
        panel.addView(label(getString(R.string.cluster_safe_area_edit), 18, TEXT, true))
        panel.addView(label(getString(R.string.cluster_safe_area_live_hint), 14, MUTED))
        panel.addView(ClusterSafeAreaPreviewFrame(this, editor), LinearLayout.LayoutParams(-1, 0, 1f))
        val actions = row()
        actions.addView(button(getString(R.string.cancel), false) { dialog.dismiss() },
            LinearLayout.LayoutParams(0, dp(56), 1f))
        actions.addView(button(getString(if (CarPlayBackgroundSession.hasSession())
            R.string.apply_and_reconnect else R.string.save), true) {
            editor.currentRectForSource()?.let { AirPlayPersistence.saveClusterSafeAreaRect(this, it) }
            dialog.dismiss()
            render()
            reconnectIfRunning()
        }, LinearLayout.LayoutParams(0, dp(56), 1f))
        panel.addView(actions)
        dialog.setContentView(panel, ViewGroup.LayoutParams(-1, -1))
        editor.onRectChanged = { ClusterActivityOutput.updateSafeAreaPreview(previewOwner, it) }
        clusterSafeAreaDialog = dialog
        dialog.setOnDismissListener {
            editor.onRectChanged = null
            ClusterActivityOutput.endSafeAreaPreview(previewOwner)
            if (clusterSafeAreaDialog === dialog) clusterSafeAreaDialog = null
        }
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.9f).toInt(),
            (resources.displayMetrics.heightPixels * 0.85f).toInt())
        ClusterActivityOutput.beginSafeAreaPreview(previewOwner, initial, this)
    }

    private fun reconnectIfRunning() {
        if (CarPlayBackgroundSession.hasSession()) connect(AirPlayPersistence.loadWirelessEnabled(this))
    }

    // Saved without dropping CarPlay; the reconnect bar lets the driver choose when.
    private fun markReconnectNeeded() {
        CarPlayBackgroundSession.snapshot()?.controller?.let(PendingReconnect::mark)
        refreshReconnectBar()
    }

    private fun refreshReconnectBar() {
        reconnectBar?.visibility =
            if (PendingReconnect.isPending(CarPlayBackgroundSession.snapshot()?.controller)) View.VISIBLE else View.GONE
    }

    private fun reconnectBar(): View = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(RAIL_SELECTED, RAIL_SELECTED_BORDER)
        setPadding(dp(20), dp(10), dp(12), dp(10))
        addView(label(getString(R.string.settings_reconnect_pending), 16, TEXT), LinearLayout.LayoutParams(0, -2, 1f))
        addView(button(getString(R.string.settings_reconnect_now), true) {
            // No clear(): if connect() stops early (hotspot off, a permission prompt), the change is still pending.
            reconnectIfRunning()
        }, LinearLayout.LayoutParams(-2, dp(52)).apply { marginStart = dp(12) })
        reconnectBar = this
        refreshReconnectBar()
    }

    private fun onLocationReportingChanged(enabled: Boolean) {
        if (enabled && !hasPreciseLocation()) {
            // Keep the switch off until precise location is actually granted.
            render()
            locationPermission.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ))
            return
        }
        applyLocationReporting(enabled)
    }

    private fun applyLocationReporting(enabled: Boolean) {
        if (AirPlayPersistence.loadLocationReportingEnabled(this) == enabled) return
        AirPlayPersistence.saveLocationReportingEnabled(this, enabled)
        render()
        // Location support is advertised during iAP2 identification, so both enabling and
        // disabling it require a new session. The host also refreshes its location service type.
        if (CarPlayBackgroundSession.hasSession()) connect(AirPlayPersistence.loadWirelessEnabled(this))
        else toast(getString(R.string.saved_for_your_next_connection))
    }

    private fun applyWirelessLink(mode: WirelessHotspotMode) {
        startupHotspotCancelled = true
        AirPlayPersistence.saveWirelessHotspotMode(this, mode)
        render()
        toast(getString(R.string.saved_for_your_next_connection))
    }

    private fun textInput(title: String, current: String, secret: Boolean, save: (String) -> Unit) {
        val input = EditText(appDialogContext()).apply {
            setText(current)
            setSingleLine()
            inputType = if (secret) {
                android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                android.text.InputType.TYPE_CLASS_TEXT
            }
        }
        appDialogBuilder().setTitle(title).setView(input)
            .setPositiveButton(getString(R.string.save)) { _, _ -> save(input.text.toString().let { if (secret) it else it.trim() }) }
            .setNegativeButton(getString(R.string.cancel), null).show()
    }

    private fun resolutionSettingControl(
        parent: LinearLayout,
        titleId: Int,
        hintId: Int,
        range: IntRange,
        default: Int,
        summaryId: Int,
        load: () -> Int,
        reconnects: Boolean = false,
        save: (Int) -> Unit,
    ) {
        val title = getString(titleId)
        fun summary() = getString(R.string.contrib_audio_home_choice_summary, title, getString(summaryId, load()))
        val control = button(summary(), false) {}
        control.setOnClickListener {
            val fields = column().apply { setPadding(dp(24), dp(8), dp(24), dp(8)) }
            val input = EditText(appDialogContext()).apply {
                setSingleLine()
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                setText(load().toString())
            }
            fields.addView(input)
            fields.addView(label(getString(hintId), 14, MUTED))
            val dialog = appDialogBuilder().setTitle(title).setView(fields)
                .setPositiveButton(getString(if (reconnects && CarPlayBackgroundSession.hasSession()) R.string.apply_and_reconnect else R.string.save), null)
                .setNegativeButton(getString(R.string.cancel), null)
                .setNeutralButton(getString(R.string.resolution_reset_defaults), null).create()
            dialog.setOnShowListener {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val value = input.text.toString().trim().toIntOrNull()
                    if (value == null || value !in range) {
                        input.error = getString(R.string.resolution_number_error, range.first, range.last)
                    } else {
                        val changed = value != load()
                        save(value)
                        control.text = summary()
                        dialog.dismiss()
                        if (changed && reconnects && CarPlayBackgroundSession.hasSession()) {
                            connect(AirPlayPersistence.loadWirelessEnabled(this))
                        }
                    }
                }
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    input.setText(default.toString())
                    input.error = null
                }
            }
            showResolutionSettingsDialog(dialog, fields)
        }
        parent.addView(control, matchButton(0, 60))
        parent.addView(space(12))
    }

    private fun showResolutionSettingsDialog(dialog: AlertDialog, fields: LinearLayout) {
        dialog.show()
        // AlertDialog replaces the custom view's parameters with MATCH_PARENT. Keep numeric
        // content at its natural height, including on vendor dialog layouts with weighted panels.
        fields.layoutParams = fields.layoutParams.apply { height = ViewGroup.LayoutParams.WRAP_CONTENT }
        val decor = dialog.window?.decorView ?: return
        var panel = fields.parent as? ViewGroup
        while (panel != null && panel !== decor) {
            val params = panel.layoutParams
            if (params is LinearLayout.LayoutParams && params.weight > 0f) {
                panel.layoutParams = params.apply {
                    weight = 0f
                    height = ViewGroup.LayoutParams.WRAP_CONTENT
                }
                break
            }
            panel = panel.parent as? ViewGroup
        }
        dialog.window?.let { window ->
            window.setLayout(window.attributes.width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        // Run another traversal after the platform has finished its initial button measurement.
        decor.post { if (dialog.isShowing) decor.requestLayout() }
    }

    private fun nightDelaySettingControl(
        parent: LinearLayout,
        titleId: Int,
        hintId: Int,
        range: IntRange,
        default: Int,
        summaryId: Int,
        load: () -> Int,
        reconnects: Boolean = false,
        save: (Int) -> Unit,
    ) {
        val title = getString(titleId)
        fun summary() = getString(R.string.contrib_audio_home_choice_summary, title, getString(summaryId, load()))
        val control = button(summary(), false) {}
        control.setOnClickListener {
            val fields = column().apply { setPadding(dp(24), dp(8), dp(24), dp(8)) }
            val input = EditText(appDialogContext()).apply {
                setSingleLine()
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                setText(load().toString())
            }
            fields.addView(input)
            fields.addView(label(getString(hintId), 14, MUTED))
            val dialog = appDialogBuilder().setTitle(title).setView(fields)
                .setPositiveButton(getString(if (reconnects && CarPlayBackgroundSession.hasSession()) R.string.apply_and_reconnect else R.string.save), null)
                .setNegativeButton(getString(R.string.cancel), null)
                .setNeutralButton(getString(R.string.ambient_light_reset_defaults), null).create()
            dialog.setOnShowListener {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val value = input.text.toString().trim().toIntOrNull()
                    if (value == null || value !in range) {
                        input.error = getString(R.string.custom_number_error, range.first, range.last)
                    } else {
                        val changed = value != load()
                        save(value)
                        control.text = summary()
                        dialog.dismiss()
                        if (changed && reconnects && CarPlayBackgroundSession.hasSession()) {
                            connect(AirPlayPersistence.loadWirelessEnabled(this))
                        }
                    }
                }
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    input.setText(default.toString())
                    input.error = null
                }
            }
            showNightModeSettingsDialog(dialog, fields)
        }
        parent.addView(control, matchButton(0, 60))
        parent.addView(space(12))
    }

    private fun ambientLightThresholdControl(parent: LinearLayout) {
        val title = getString(R.string.ambient_light_threshold_title)
        fun summary(): String = getString(
            R.string.contrib_audio_home_choice_summary,
            title,
            getString(R.string.ambient_light_threshold_summary, AirPlayPersistence.loadAmbientLightThreshold(this).lux),
        )

        val control = button(summary(), false) {}
        control.setOnClickListener {
            val fields = column().apply { setPadding(dp(24), dp(8), dp(24), dp(8)) }
            val input = EditText(appDialogContext()).apply {
                setSingleLine()
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                setText(AirPlayPersistence.loadAmbientLightThreshold(this@DiPlayActivity).lux.toString())
            }
            fields.addView(input)
            fields.addView(label(getString(R.string.ambient_light_threshold_hint), 14, MUTED))
            val dialog = appDialogBuilder()
                .setTitle(title)
                .setView(fields)
                .setPositiveButton(getString(R.string.save), null)
                .setNegativeButton(getString(R.string.cancel), null)
                .setNeutralButton(getString(R.string.ambient_light_reset_defaults), null)
                .create()

            dialog.setOnShowListener {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener saveThreshold@{
                    val lux = input.text.toString().trim().toIntOrNull()
                    if (lux == null || !AmbientLightThreshold.isValid(lux)) {
                        input.error = getString(R.string.ambient_light_threshold_error)
                        return@saveThreshold
                    }
                    AirPlayPersistence.saveAmbientLightThreshold(this, AmbientLightThreshold(lux))
                    control.text = summary()
                    dialog.dismiss()
                }
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    input.setText(AmbientLightThreshold.DEFAULT_LUX.toString())
                    input.error = null
                }
            }
            showNightModeSettingsDialog(dialog, fields)
        }
        parent.addView(control, matchButton(0, 60))
        parent.addView(space(12))
    }

    private fun showNightModeSettingsDialog(dialog: AlertDialog, fields: LinearLayout) {
        dialog.show()
        // AlertDialog replaces the custom view's parameters with MATCH_PARENT. Keep numeric
        // content at its natural height, including on vendor dialog layouts with weighted panels.
        fields.layoutParams = fields.layoutParams.apply { height = ViewGroup.LayoutParams.WRAP_CONTENT }
        val decor = dialog.window?.decorView ?: return
        var panel = fields.parent as? ViewGroup
        while (panel != null && panel !== decor) {
            val params = panel.layoutParams
            if (params is LinearLayout.LayoutParams && params.weight > 0f) {
                panel.layoutParams = params.apply {
                    weight = 0f
                    height = ViewGroup.LayoutParams.WRAP_CONTENT
                }
                break
            }
            panel = panel.parent as? ViewGroup
        }
        dialog.window?.let { window ->
            window.setLayout(window.attributes.width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        // Run another traversal after the platform has finished its initial button measurement.
        decor.post { if (dialog.isShowing) decor.requestLayout() }
    }

    /** Where CarPlay puts its dock; between the two fixed edges it moves at once, otherwise on reconnect. */
    private fun carPlayDockControl(card: LinearLayout) {
        val docks = CarPlayDock.entries
        choice(card, getString(R.string.carplay_dock), listOf(
            getString(R.string.carplay_dock_automatic),
            getString(R.string.carplay_dock_driver_side),
            getString(R.string.carplay_dock_bottom),
        ), docks.indexOf(CarPlayDock.load(this)), reconnects = false) {
            val from = CarPlayDock.load(this)
            val to = docks[it]
            CarPlayDock.save(this, to)
            val session = CarPlayBackgroundSession.snapshot()
            val areas = session?.display?.viewAreas
            val target = to.edge?.let { areas?.withDock(it) }
            if (CarPlayDock.movesLive(from, to) && areas != null && target != null) {
                if (session.controller.showViewArea(target)) areas.use(target)
            } else {
                markReconnectNeeded()
            }
        }
        card.addView(label(getString(R.string.carplay_dock_hint), 14, MUTED).apply { setPadding(0, 0, 0, dp(18)) })
    }

    private fun carButtonControls(parent: LinearLayout) {
        val custom = AirPlayPersistence.loadCustomAirPlayIconFile(this)?.let { BitmapFactory.decodeFile(it.absolutePath) }
        val preview = row().apply { gravity = Gravity.CENTER_VERTICAL }
        preview.addView(ImageView(this).apply {
            setImageBitmap(custom ?: BitmapFactory.decodeResource(resources, R.raw.ic_car_home))
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(SURFACE, BORDER)
            clipToOutline = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(72), dp(72)).apply { marginEnd = dp(16) })
        val text = column()
        text.addView(label(getString(R.string.car_button_icon), 18, TEXT, true))
        text.addView(label(getString(if (custom != null) R.string.car_button_icon_custom else R.string.default_icon), 14, MUTED).apply { setPadding(0, dp(6), 0, 0) })
        preview.addView(text, LinearLayout.LayoutParams(0, -2, 1f))
        parent.addView(preview)
        parent.addView(button(getString(R.string.choose_image), false) {
            launchCarButtonImagePicker(
                openDocument = { iconDocumentPicker.launch(arrayOf("image/*")) },
                getContent = { iconPicker.launch("image/*") },
                documentPickerIsSystem = documentPickerIsSystem(),
            ).onFailure { toast(getString(R.string.this_head_unit_has_no_image_picker)) }
        }, matchButton(16, 60))
        if (custom != null) parent.addView(button(getString(R.string.default_icon), false) {
            AirPlayPersistence.clearCustomAirPlayIcon(this)
            refreshCarButton()
            carButtonSaved()
        }, matchButton(10, 60))
        val name = AirPlayPersistence.loadOemLabel(this)
        parent.addView(button("${getString(R.string.car_button_name)} · $name", false) {
            textInput(getString(R.string.car_button_name), name, secret = false) {
                AirPlayPersistence.saveOemLabel(this, it)
                refreshCarButton()
                carButtonSaved()
            }
        }, matchButton(10, 60))
        parent.addView(label(getString(R.string.car_button_description), 14, MUTED).apply { setPadding(0, dp(12), 0, 0) })
    }

    private fun carButtonSaved() {
        markReconnectNeeded()
        if (CarPlayBackgroundSession.hasSession()) toast(getString(R.string.car_button_saved_next_connection))
    }

    // Rebuilds only this card: render() would scroll the page back to the top.
    private fun refreshCarButton() {
        val card = carButtonCard ?: return
        card.removeViews(1, card.childCount - 1)
        carButtonControls(card)
        normalizeSpacing(card)
        if (pairedSettings || resources.configuration.fontScale > 1.1f) fitSettingsLabels(card)
    }

    private fun carPlaySizeControl(parent: LinearLayout) {
        val title = getString(R.string.carplay_size)
        fun summary(): String {
            val saved = AirPlayPersistence.loadWidthPhysicalMm(this)
            return "$title · ${carPlaySizeChoices(this, saved).first { it.widthMillimeters == saved }.label}"
        }
        // Built with its title so Settings search indexes the row.
        val button = button(summary(), false) {}
        fun refresh() { button.text = summary() }
        fun apply(millimeters: Int) {
            AirPlayPersistence.saveWidthPhysicalMm(this, millimeters)
            refresh()
            if (CarPlayBackgroundSession.hasSession()) connect(AirPlayPersistence.loadWirelessEnabled(this))
        }
        button.setOnClickListener {
            val saved = AirPlayPersistence.loadWidthPhysicalMm(this)
            val choices = carPlaySizeChoices(this, saved)
            var pending = choices.indexOfFirst { it.widthMillimeters == saved }
            appDialogBuilder().setTitle(title)
                .setSingleChoiceItems(choices.map { it.label }.toTypedArray(), pending) { _, index -> pending = index }
                .setPositiveButton(getString(if (CarPlayBackgroundSession.hasSession()) R.string.apply_and_reconnect else R.string.save)) { _, _ ->
                    val pick = choices[pending]
                    if (pick.custom) askCarPlayLength(pick.widthMillimeters, ::apply)
                    else if (pick.widthMillimeters != saved) apply(pick.widthMillimeters)
                }.setNegativeButton(getString(R.string.cancel), null).show()
        }
        parent.addView(button, matchButton(0, 60)); parent.addView(space(12))
        parent.addView(label(getString(R.string.changes_the_size_of_carplay_icons_and_text_applying_a_size), 14, MUTED).apply {
            setPadding(0, 0, 0, dp(18))
        })
    }

    // The CarPlay menu's slider also saves the steps between 30 and 60 fps. Such a rate is listed as it is, so the
    // row shows the rate in use and 30 or 60 can still be chosen from it.
    private fun frameRateControl(parent: LinearLayout) {
        val current = AirPlayPersistence.loadFps(this)
        val rates = listOf(30, current, 60).distinct()
        val labels = rates.map {
            when (it) {
                30 -> getString(R.string.s_30_fps_lighter_load)
                60 -> getString(R.string.s_60_fps_smoother_motion)
                else -> "$it fps"
            }
        }
        choice(parent, getString(R.string.frame_rate), labels, rates.indexOf(current)) { AirPlayPersistence.saveFps(this, rates[it]) }
    }

    private fun askCarPlayLength(start: Int, onApply: (Int) -> Unit) {
        val steps = (AirPlayDisplaySettings.MIN_WIDTH_PHYSICAL_MM..AirPlayDisplaySettings.MAX_WIDTH_PHYSICAL_MM
            step AirPlayDisplaySettings.WIDTH_PHYSICAL_MM_STEP).toList()
        var length = start
        val title = getString(R.string.physical_length)
        val row = overlaySliderRow(title, steps, start) { "$it mm" }
        row.slider.contentDescription = title
        row.onSave = { length = it }
        appDialogBuilder().setTitle(getString(R.string.carplay_size))
            .setView(row.apply { setPadding(dp(24), 0, dp(24), 0) })
            .setPositiveButton(getString(if (CarPlayBackgroundSession.hasSession()) R.string.apply_and_reconnect else R.string.save)) { _, _ ->
                if (length != start) onApply(length)
            }
            .setNegativeButton(getString(R.string.cancel), null).show()
    }

    private fun scheduleTimeControl(parent: LinearLayout, start: Boolean) {
        val title = getString(if (start) R.string.carplay_night_start else R.string.carplay_night_end)
        fun labelFor(minute: Int) = "$title · ${String.format(Locale.getDefault(), "%02d:%02d", minute / 60, minute % 60)}"
        val initial = AirPlayPersistence.loadCarPlayNightSchedule(this)
        val control = button(labelFor(if (start) initial.startMinute else initial.endMinute), false) {}
        control.setOnClickListener {
            val current = AirPlayPersistence.loadCarPlayNightSchedule(this)
            val selected = if (start) current.startMinute else current.endMinute
            TimePickerDialog(this, appDialogTheme(), { _, hour, minute ->
                val updatedMinute = hour * 60 + minute
                val other = if (start) current.endMinute else current.startMinute
                if (updatedMinute == other) {
                    toast(getString(R.string.carplay_night_schedule_same_time))
                } else {
                    val updated = if (start) current.copy(startMinute = updatedMinute)
                        else current.copy(endMinute = updatedMinute)
                    AirPlayPersistence.saveCarPlayNightSchedule(this, updated)
                    control.text = labelFor(updatedMinute)
                    handler.post(::checkForAppearanceChange)
                }
            }, selected / 60, selected % 60, true).show()
        }
        parent.addView(control, matchButton(0, 60))
        parent.addView(space(12))
    }

    private fun confirmRestart() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.di_connect_restart_title))
            .setMessage(getString(R.string.di_connect_restart_message))
            .setPositiveButton(getString(R.string.di_connect_restart)) { _, _ -> DiConnectRestart.restart(this) }
            .setNegativeButton(getString(R.string.cancel), null)
            .show()
    }

    private var themesTab = 0
    /** The category the gallery shows; null until the driver picks one (then the theme in use decides). */
    private var themesCategory: ThemeCategory? = null
    private var themesFavouritesOnly = false
    private var themesQuery = ""

    /** A theme file the driver picked: read it (small files only) and add its themes. */
    private val themeFilePicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        Thread {
            val result = runCatching {
                val text = contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    require(bytes.size <= 1_000_000) { "Too large" }
                    String(bytes, Charsets.UTF_8)
                } ?: throw IllegalArgumentException("Unreadable")
                ThemePacks.install(applicationContext, text)
            }
            runOnUiThread { themesInstalled(result, R.string.di_connect_themes_import_failed) }
        }.start()
    }

    /** Downloads the shared theme catalogue from the releases repo and adds what is new. */
    private fun downloadThemes() {
        android.widget.Toast.makeText(this, getString(R.string.di_connect_themes_getting), android.widget.Toast.LENGTH_SHORT).show()
        Thread {
            val result = runCatching {
                val text = com.shilapi.xcertplay.update.UpdateClient.fetchText(ThemePacks.CATALOGUE_URL, "application/json", "Di-Connect")
                ThemePacks.install(applicationContext, text)
            }
            runOnUiThread { themesInstalled(result, R.string.di_connect_themes_download_failed) }
        }.start()
    }

    private fun themesInstalled(result: Result<ThemePacks.Result>, failure: Int) {
        if (isFinishing || isDestroyed) return
        val message = result.fold(
            onSuccess = { counts ->
                if (counts.added + counts.updated == 0) getString(R.string.di_connect_themes_up_to_date)
                else getString(R.string.di_connect_themes_added, counts.added + counts.updated)
            },
            onFailure = { getString(failure) })
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
        if (page == "themes") render()
    }

    /** Co-Pilot photo: copied small into the app, so the original stays in the driver's gallery. */
    private val coPilotPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        if (ClusterThemeStore.saveCoPilot(this, uri)) {
            ClusterThemes.all.filter { it.speed == ClusterTheme.Speed.DOG_TAG }.forEach { ClusterThemePreview.forget(it.id) }
            render()
        }
        else android.widget.Toast.makeText(this, getString(R.string.di_connect_theme_photo_failed), android.widget.Toast.LENGTH_LONG).show()
    }

    /**
     * The theme engine's screen: Android Auto and CarPlay tabs over one gallery grouped by
     * category. Each preview is drawn by the real renderer. A choice applies to the cluster at once.
     */
    private fun projectedTextColorPicker(hud: Boolean) {
        var draft = ClusterThemeStore.textColor(this, hud)
        var outline = ClusterThemeStore.textOutline(this, hud)
        var gradient = ClusterThemeStore.textGradient(this, hud)
        val body = column().apply { setPadding(dp(24), dp(12), dp(24), dp(12)) }
        val preview = label(if (hud) "300 m  ·  9:45" else "88 km/h  ·  523 km", 32, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
        }
        body.addView(preview, LinearLayout.LayoutParams(-1, dp(76)))
        val summary = label("", 15, MUTED)
        body.addView(summary)
        val hex = EditText(this).apply {
            hint = "#RRGGBB"
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            setTextColor(TEXT)
        }
        body.addView(label("HEX colour code", 15, TEXT))
        body.addView(hex, LinearLayout.LayoutParams(-1, dp(52)))
        var syncing = false
        val channels = IntArray(3)
        val sliders = mutableListOf<SeekBar>()
        fun updateFinish() {
            val color = draft?.let { if (hud) HudThemeStyle.lift(it) else it } ?: Color.WHITE
            preview.setTextColor(color)
            preview.setShadowLayer(if (outline > 0) dp(outline).toFloat() else 0f, 0f, 0f, ProjectedTextFinish.edge(color, hud))
            preview.paint.shader = if (gradient) android.graphics.LinearGradient(0f, 0f, 0f, preview.textSize, ProjectedTextFinish.highlight(color), color, android.graphics.Shader.TileMode.CLAMP) else null
            preview.invalidate()
        }
        fun refresh() {
            val color = draft
            syncing = true
            hex.setText(String.format(Locale.US, "#%06X", (color ?: Color.WHITE) and 0xFFFFFF))
            hex.error = null
            syncing = false
            updateFinish()
            summary.text = if (color == null) getString(R.string.settings_gwm_text_color_original) else String.format(Locale.US, "#%06X", color and 0xFFFFFF)
        }
        fun pick(color: Int?) {
            draft = color
            val rgb = color ?: Color.WHITE
            channels[0] = Color.red(rgb); channels[1] = Color.green(rgb); channels[2] = Color.blue(rgb)
            sliders.forEachIndexed { i, slider -> slider.progress = channels[i] }
            refresh()
        }
        hex.doAfterTextChanged { value ->
            if (!syncing) {
                val code = value.toString().trim().removePrefix("#")
                if (code.length == 6 && code.all { it in "0123456789abcdefABCDEF" }) {
                    draft = Color.parseColor("#$code")
                    val rgb = draft ?: Color.WHITE
                    channels[0] = Color.red(rgb); channels[1] = Color.green(rgb); channels[2] = Color.blue(rgb)
                    sliders.forEachIndexed { i, slider -> slider.progress = channels[i] }
                    updateFinish()
                    summary.text = String.format(Locale.US, "#%06X", rgb and 0xFFFFFF)
                    hex.error = null
                } else hex.error = "Enter six hexadecimal digits"
            }
        }
        val presets = listOf(
            "White" to Color.WHITE, "Silver" to 0xFFC0C0C0.toInt(),
            "Graphite" to 0xFF777777.toInt(), "Black" to Color.BLACK,
            "Sport red" to 0xFFFF3030.toInt(), "Orange" to 0xFFFF8C00.toInt(),
            "Amber" to 0xFFFFC107.toInt(), "Yellow" to 0xFFFFEB3B.toInt(),
            "Lime" to 0xFFB4F000.toInt(), "Emerald" to 0xFF00D878.toInt(),
            "Turquoise" to 0xFF00DFC4.toInt(), "Ice blue" to 0xFF80DEFF.toInt(),
            "Electric blue" to 0xFF2979FF.toInt(), "Royal blue" to 0xFF4169E1.toInt(),
            "Indigo" to 0xFF5045D8.toInt(), "Purple" to 0xFF8035E8.toInt(),
            "Violet" to 0xFFA855F7.toInt(), "Lavender" to 0xFFC4B5FD.toInt(),
            "Magenta" to 0xFFF020C0.toInt(), "Rose" to 0xFFFF6699.toInt(),
        )
        presets.chunked(2).forEach { pair ->
            body.addView(row().apply {
                pair.forEachIndexed { i, (name, color) ->
                    if (i > 0) addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                    addView(button(name, false) { pick(color) }.apply {
                        val swatch = GradientDrawable().apply {
                            setColor(if (hud) HudThemeStyle.lift(color) else color)
                            setStroke(dp(1), Color.GRAY)
                            cornerRadius = dp(4).toFloat()
                            setBounds(0, 0, dp(24), dp(24))
                        }
                        setCompoundDrawables(swatch, null, null, null)
                        compoundDrawablePadding = dp(6)
                    }, LinearLayout.LayoutParams(0, dp(52), 1f))
                }
            })
        }
        listOf("Red", "Green", "Blue").forEachIndexed { i, name ->
            body.addView(label(name, 15, TEXT))
            val slider = SeekBar(this).apply {
                max = 255
                contentDescription = name
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        channels[i] = value
                        draft = Color.rgb(channels[0], channels[1], channels[2])
                        refresh()
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
            }
            sliders.add(slider)
            body.addView(slider, LinearLayout.LayoutParams(-1, dp(44)))
        }
        body.addView(label("Shade: darker / lighter", 15, TEXT))
        var shadeBase = draft ?: Color.WHITE
        body.addView(SeekBar(this).apply {
            max = 120
            progress = 60
            contentDescription = "Darker or lighter"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) { shadeBase = draft ?: Color.WHITE }
                override fun onStopTrackingTouch(bar: SeekBar) { bar.progress = 60 }
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val amount = (value - 60) / 100f
                    fun shade(channel: Int): Int = (if (amount >= 0) channel + (255 - channel) * amount else channel * (1 + amount)).roundToInt().coerceIn(0, 255)
                    pick(Color.rgb(shade(Color.red(shadeBase)), shade(Color.green(shadeBase)), shade(Color.blue(shadeBase))))
                }
            })
        }, LinearLayout.LayoutParams(-1, dp(44)))
        val outlineSwitch = android.widget.CheckBox(this).apply {
            text = "Contrasting text outline"
            setTextColor(TEXT)
            isChecked = outline > 0
        }
        body.addView(outlineSwitch)
        val thickness = SeekBar(this).apply {
            max = 2
            progress = (outline - 1).coerceAtLeast(0)
            contentDescription = "Outline thickness"
            isEnabled = outline > 0
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser && outlineSwitch.isChecked) { outline = value + 1; updateFinish() }
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        body.addView(label("Outline thickness", 15, TEXT))
        body.addView(thickness, LinearLayout.LayoutParams(-1, dp(44)))
        outlineSwitch.setOnCheckedChangeListener { _, checked ->
            outline = if (checked) thickness.progress + 1 else 0
            thickness.isEnabled = checked
            updateFinish()
        }
        val gradientSwitch = android.widget.CheckBox(this).apply {
            text = "Gradient text"
            setTextColor(TEXT)
            isChecked = gradient
            setOnCheckedChangeListener { _, checked -> gradient = checked; updateFinish() }
        }
        body.addView(gradientSwitch)
        body.addView(button(getString(R.string.reset), false) {
            outlineSwitch.isChecked = true
            thickness.progress = 0
            outline = 1
            gradientSwitch.isChecked = false
            pick(null)
        }, matchButton(10, 52))
        body.addView(label("HUD colors have a minimum brightness. Adjust while parked.", 14, MUTED))
        pick(draft)
        appDialogBuilder().setTitle(getString(if (hud) R.string.settings_gwm_hud_text_color else R.string.settings_gwm_cluster_text_color))
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton(getString(R.string.save)) { _, _ ->
                ClusterThemeStore.saveTextColor(this, hud, draft)
                ClusterThemeStore.saveTextFinish(this, hud, outline, gradient)
                render()
            }
            .setNegativeButton(getString(R.string.cancel), null).show()
    }

    private fun themes(content: LinearLayout, revealThemeId: String?) {
        val compact = isCompactLayout
        val same = ClusterThemeStore.sameForBoth(this)
        val connection = if (themesTab == 0) ClusterConnection.ANDROID_AUTO else ClusterConnection.CARPLAY
        val config = resources.configuration
        if (!compact) content.setPadding(dp(32), dp(10), dp(32), dp(32))
        val headerWidth = config.screenWidthDp / config.fontScale.coerceAtLeast(1f)
        val stackHeader = headerWidth < 680f
        val foldInset = dp(if (stackHeader) 0 else if (headerWidth >= 900f) 178 else 112)
        val rtl = config.layoutDirection == View.LAYOUT_DIRECTION_RTL
        content.addView(row().apply {
            gravity = Gravity.CENTER_VERTICAL
            // Match the physical fold even on hosts that don't inherit the locale direction.
            val clear = if (compact) dp(118) else dp(250)
            setPadding(if (rtl) clear else 0, 0, if (rtl) 0 else clear, 0)
            val brand = label(getString(R.string.diplay), 19, TEXT, true)
            val rule = View(context).apply {
                setBackgroundColor(MUTED)
                layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f).apply {
                    setMargins(dp(14), 0, dp(14), 0)
                }
            }
            if (rtl && context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL == 0) {
                addView(rule)
                addView(brand)
            } else {
                addView(brand)
                addView(rule)
            }
        })
        val galleryTitle = label(getString(R.string.di_connect_themes), if (stackHeader) 32 else 58, TEXT, true).apply {
            setAllCaps(true)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            includeFontPadding = false
            androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
        }
        val actions = row().apply {
            gravity = Gravity.CENTER_VERTICAL
            fun divider() = addView(View(context).apply { setBackgroundColor(MUTED) },
                LinearLayout.LayoutParams(dp(1), dp(32)))
            if (!stackHeader) divider()
            addView(editorialGalleryControl(getString(R.string.di_connect_restart), false, true, ::confirmRestart),
                LinearLayout.LayoutParams(0, -2, 1f))
            divider()
            addView(appearanceButton().apply {
                imageTintList = ColorStateList.valueOf(TEXT)
                background = android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(RIPPLE), null, ColorDrawable(Color.WHITE))
            },
                LinearLayout.LayoutParams(dp(56), dp(48)))
            divider()
            addView(editorialGalleryControl(getString(R.string.back), false, true, ::navigateBack).apply {
                setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_dp_back, 0, 0, 0)
                compoundDrawableTintList = ColorStateList.valueOf(TEXT)
                compoundDrawablePadding = dp(6)
            }, LinearLayout.LayoutParams(0, -2, .85f))
        }
        content.addView((if (stackHeader) column() else row()).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(galleryTitle, if (stackHeader) LinearLayout.LayoutParams(-1, -2)
                else LinearLayout.LayoutParams(0, -2, 1f))
            addView(actions, LinearLayout.LayoutParams(if (stackHeader) -1 else dp(330), -2).apply {
                marginEnd = foldInset
            })
        })
        content.addView(label(getString(R.string.di_connect_themes_subtitle), 16, MUTED).apply {
            setPadding(0, 0, 0, dp(10))
        })
        content.addView(row().apply {
            listOf(R.string.di_connect_android_auto, R.string.di_connect_carplay).forEachIndexed { index, title ->
                if (index > 0) addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                addView(editorialGalleryControl(getString(title), themesTab == index) { themesTab = index; render() }.apply { textSize = 20f },
                    LinearLayout.LayoutParams(0, -2, 1f))
            }
        })
        // Keep browsing actions above optional customisation on the first screen.
        val toolbarIndex = content.childCount
        val hudFollows = ClusterThemeStore.hudFollowsTheme(this)
        val rowHeight = dp(if (compact) 48 else 56)
        // These controls share the width, but a translated or scaled label may need extra lines.
        fun galleryAction(title: String, primary: Boolean, click: () -> Unit) =
            editorialGalleryControl(title, primary, false, click).apply {
                minHeight = rowHeight
                minimumHeight = rowHeight
                setPaddingRelative(paddingStart, dp(6), paddingEnd, dp(6))
            }
        val stackGalleryActions = headerWidth < 480f
        fun galleryActions(vararg actions: View): LinearLayout = (if (stackGalleryActions) column() else row()).apply {
            isBaselineAligned = false
            actions.forEachIndexed { index, action ->
                if (index > 0) addView(space(CONTROL_GAP_DP), if (stackGalleryActions) {
                    LinearLayout.LayoutParams(1, dp(CONTROL_GAP_DP))
                } else {
                    LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1)
                })
                addView(action, if (stackGalleryActions) LinearLayout.LayoutParams(-1, -2)
                    else LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        fun gap() = space(CONTROL_GAP_DP).also { it.layoutParams = LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1) }
        fun onOff(on: Boolean) = getString(if (on) R.string.di_connect_on else R.string.di_connect_off)
        fun colourControl(hud: Boolean): View {
            val title = getString(if (hud) R.string.settings_gwm_hud_text_color else R.string.settings_gwm_cluster_text_color)
            val colour = ClusterThemeStore.textColor(this, hud)
            val value = colour?.let { String.format(Locale.US, "#%06X", it and 0xFFFFFF) }
                ?: getString(R.string.settings_gwm_text_color_original)
            return galleryAction("$title · $value", false) { projectedTextColorPicker(hud) }.apply {
                val swatch = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colour?.let { it or (0xFF shl 24) } ?: Color.TRANSPARENT)
                    setStroke(dp(1), MUTED)
                    setBounds(0, 0, dp(16), dp(16))
                }
                setCompoundDrawablesRelative(swatch, null, compoundDrawablesRelative[2], null)
            }
        }
        val selected = ClusterThemeStore.selected(this, connection)
        // Reserve space for content margins and keep the narrower layout for large text.
        val galleryWidth = (config.screenWidthDp - 48) / config.fontScale.coerceAtLeast(1f)
        val columns = when {
            galleryWidth >= 900f -> 3
            galleryWidth >= 545f -> 2
            else -> 1
        }
        // Keep established design families, with separate category placement for Neon Ribbon.
        val available = ClusterThemes.availableFor(connection).filter { it.id != "split-test" }
        val families = available.groupBy(ClusterThemeFamilies::key).values
        val categoryFamilies = ClusterThemeFamilies.browseByCategory(available)
        val categories = ThemeCategory.entries.filter { it in categoryFamilies }
        val selectedFamilyCategory = categoryFamilies.entries.firstOrNull { (_, tiles) ->
            tiles.any { family -> family.any { it.id == selected.id } }
        }?.key
        val shown = themesCategory?.takeIf { it in categories }
            ?: selectedFamilyCategory ?: selected.category.takeIf { it in categories } ?: categories.firstOrNull()
        val favourites = ClusterThemeStore.favourites(this)
        val searching = themesQuery.isNotEmpty()
        val optionHeight = if (config.fontScale > 1.15f) -2 else dp(if (compact) 48 else 52)
        fun toolbarButton(title: String, active: Boolean, click: () -> Unit) =
            editorialGalleryControl(title, active, !stackGalleryActions, click)
        val toolbar = mutableListOf<View>()
        toolbar += toolbarButton(getString(R.string.settings_gwm_card_position), false) {
            showThemeNavigationCard(selected)
        }
        if (selectedFamilyCategory != null) {
            toolbar += toolbarButton(getString(R.string.di_connect_theme_open_in_use, selected.name), false) {
                themesQuery = ""
                themesFavouritesOnly = false
                themesCategory = selectedFamilyCategory
                render(appearanceOnly = false, revealThemeId = selected.id)
            }
        }
        toolbar += toolbarButton(getString(R.string.di_connect_theme_search), searching) { showThemeSearch() }
        if (searching) {
            toolbar += toolbarButton(getString(R.string.di_connect_theme_clear_search), false) {
                themesQuery = ""
                render()
            }
        }
        val tools = galleryActions(*toolbar.toTypedArray())
        if (!stackGalleryActions) {
            for (i in 1 until tools.childCount step 2) {
                tools.getChildAt(i).apply {
                    setBackgroundColor(MUTED)
                    layoutParams = LinearLayout.LayoutParams(dp(1), dp(24)).apply {
                        gravity = Gravity.CENTER_VERTICAL
                    }
                }
            }
        }
        content.addView(tools, toolbarIndex,
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        val categoryRow = row()
        val favouritesTab = editorialGalleryControl(getString(R.string.di_connect_theme_favourites), themesFavouritesOnly && !searching, true) {
            themesQuery = ""
            themesFavouritesOnly = true
            render()
        }.apply { isSelected = themesFavouritesOnly && !searching }
        categoryRow.addView(favouritesTab, LinearLayout.LayoutParams(-2, optionHeight))
        var selectedCategoryView: View? = favouritesTab.takeIf { themesFavouritesOnly && !searching }
        categories.forEach { category ->
            categoryRow.addView(space(1), LinearLayout.LayoutParams(dp(if (headerWidth < 900f) 4 else CONTROL_GAP_DP), 1))
            val active = !searching && !themesFavouritesOnly && category == shown
            val tab = editorialGalleryControl(getString(themeCategoryName(category)), active, true) {
                themesQuery = ""
                themesFavouritesOnly = false
                themesCategory = category
                render()
            }.apply { isSelected = active }
            if (active) selectedCategoryView = tab
            categoryRow.addView(tab, LinearLayout.LayoutParams(-2, optionHeight))
        }
        content.addView(themeOptionStrip(categoryRow, selectedCategoryView),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        val visibleFamilies = when {
            // Use the same compatibility filter for search and favourites as for category browsing.
            // A variant result gets its own preview, even if it normally appears as a swatch.
            searching -> families.flatten()
                .filter { ClusterDesignerGallery.matches(it, themesQuery) }.map { listOf(it) }
            themesFavouritesOnly -> families.flatten().filter { it.id in favourites }.map { listOf(it) }
            else -> shown?.let { categoryFamilies[it] }.orEmpty()
        }
        val heading = when {
            searching -> getString(R.string.di_connect_theme_search_results, themesQuery)
            themesFavouritesOnly && visibleFamilies.isNotEmpty() -> getString(R.string.di_connect_theme_favourites)
            visibleFamilies.isNotEmpty() && shown != null -> getString(themeCategoryName(shown))
            else -> null
        }
        if (heading != null) {
            content.addView(row().apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
                addView(label(heading, 18, TEXT, true))
                addView(View(context).apply { setBackgroundColor(MUTED) },
                    LinearLayout.LayoutParams(0, dp(1), 1f).apply { marginStart = dp(12) })
            })
            visibleFamilies.chunked(columns).forEach { group ->
                val line = row()
                for (index in 0 until columns) {
                    if (index > 0) line.addView(gap())
                    val family = group.getOrNull(index)
                    val theme = family?.firstOrNull { it.id == selected.id } ?: family?.first()
                    val tile = if (family == null || theme == null) View(this)
                        else themeCard(theme, connection, theme.id == selected.id, family, favourites)
                    line.addView(tile, LinearLayout.LayoutParams(0, -2, 1f))
                    if (theme != null && theme.id == revealThemeId) {
                        rootScroll?.let { scroll ->
                            scroll.doOnLayout {
                                if (rootScroll === scroll && tile.isAttachedToWindow) {
                                    val bounds = android.graphics.Rect()
                                    tile.getDrawingRect(bounds)
                                    scroll.offsetDescendantRectToMyCoords(tile, bounds)
                                    scroll.scrollTo(0, bounds.top - scroll.paddingTop)
                                }
                            }
                        }
                    }
                }
                content.addView(line, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(CONTROL_GAP_DP) })
            }
        }
        if (visibleFamilies.isEmpty() && (searching || themesFavouritesOnly)) {
            val message = if (searching) R.string.di_connect_theme_search_empty else R.string.di_connect_theme_favourites_empty
            content.addView(label(getString(message), 16, MUTED).apply {
                setPadding(0, dp(SETTINGS_BLOCK_GAP_DP), 0, 0)
            })
        }
        // Let people see the previews before optional theme customisation and imports.
        content.addView(galleryActions(colourControl(false), colourControl(true)),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(CONTROL_GAP_DP) })
        content.addView(galleryActions(
            galleryAction("${getString(R.string.di_connect_themes_same)} · ${onOff(same)}", false) {
                ClusterThemeStore.setSameForBoth(this, !same); render()
            },
            galleryAction("${getString(R.string.di_connect_theme_hud)} · ${onOff(hudFollows)}", false) {
                ClusterThemeStore.setHudFollowsTheme(this, !hudFollows); render()
            },
        ), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(CONTROL_GAP_DP) })
        content.addView(galleryActions(
            galleryAction(getString(R.string.di_connect_theme_directions_preview), false) {
                NavDemo.start()
                android.widget.Toast.makeText(this, getString(R.string.di_connect_theme_directions_preview_running),
                    android.widget.Toast.LENGTH_LONG).show()
            },
            galleryAction(getString(R.string.di_connect_themes_get_more), true) { downloadThemes() },
            galleryAction(getString(R.string.di_connect_themes_import), false) { themeFilePicker.launch("*/*") },
        ), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(CONTROL_GAP_DP) })
        content.addView(label(getString(R.string.di_connect_themes_more), 15, MUTED).apply {
            setPadding(0, dp(SETTINGS_BLOCK_GAP_DP), 0, 0)
        })
    }

    private fun showThemeNavigationCard(theme: ClusterTheme) {
        val originalDirections = ClusterThemeStore.directionsCard(this)
        val originalOffset = ClusterThemeStore.guidanceOffset(this, theme.id)
        var draftOffset = originalOffset
        val container = column().apply { setPadding(dp(20), dp(8), dp(20), dp(8)) }
        val directions = android.widget.CheckBox(this).apply {
            setText(R.string.di_connect_theme_directions)
            isChecked = originalDirections
            minHeight = dp(48)
        }
        container.addView(directions)
        if (theme.native == null) {
            container.addView(label(theme.name, 16, TEXT, bold = true))
            val position = label("", 15, MUTED).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
            fun refresh() { position.text = "${draftOffset.first}%, ${draftOffset.second}%" }
            container.addView(position)
            refresh()
            fun arrows(vararg controls: Triple<String, Int, Int>) = row().apply {
                controls.forEachIndexed { index, (arrow, dx, dy) ->
                    if (index > 0) addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                    addView(button(arrow, false) {
                        draftOffset = ClusterThemeStore.nudgeGuidanceOffset(draftOffset, dx, dy)
                        refresh()
                    }, LinearLayout.LayoutParams(0, dp(48), 1f))
                }
            }
            container.addView(arrows(Triple("←", -1, 0), Triple("→", 1, 0)))
            container.addView(arrows(Triple("↑", 0, -1), Triple("↓", 0, 1)))
            container.addView(button(getString(R.string.reset), false) { draftOffset = 0 to 0; refresh() },
                matchButton(8, 48))
        }
        val scroll = ScrollView(this).apply { addView(container) }
        appDialogBuilder().setTitle(R.string.settings_gwm_card_position)
            .setView(scroll)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                if (directions.isChecked != originalDirections) {
                    ClusterThemeStore.setDirectionsCard(this, directions.isChecked)
                }
                if (theme.native == null && draftOffset != originalOffset) {
                    ClusterThemeStore.saveGuidanceOffset(this, theme.id, draftOffset)
                    ClusterThemePreview.forget(theme.id)
                }
                render()
            }.show()
    }

    private fun showThemeSearch() {
        val field = android.widget.EditText(this).apply {
            setHint(R.string.di_connect_theme_search_hint)
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            setText(themesQuery)
            setSelection(length())
        }
        val container = column().apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(field, LinearLayout.LayoutParams(-1, -2))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.di_connect_theme_search)
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.settings_search) { _, _ ->
                themesQuery = field.text.toString().trim()
                render()
            }.create()
        field.setOnEditorActionListener { _, action, _ ->
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) false
            else dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        }
        field.requestFocus()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.show()
    }

    /** The cobalt default is the approved gallery identity; explicit accent preferences still win. */
    private fun editorialGalleryAccent(): Int = if (DiConnectAccent.index(this) == 0)
        Color.rgb(38, 69, 246) else if (appNight) ACCENT else DiConnectAccent.fill(this)

    private fun galleryBase() = if (appNight) Color.rgb(5, 6, 21) else Color.rgb(246, 247, 251)

    private fun editorialGalleryBackdrop(): android.graphics.drawable.Drawable {
        val night = appNight
        val base = galleryBase()
        val accent = editorialGalleryAccent()
        val compact = isCompactLayout
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        // A clipped cobalt fold only in the top end corner, never behind the gallery cards.
        // Night uses the brand accent in full; the daylight fold is deliberately quieter for contrast.
        val face = androidx.core.graphics.ColorUtils.blendARGB(base, accent, if (night) 1f else .85f)
        val dark = androidx.core.graphics.ColorUtils.blendARGB(base, accent, if (night) .4f else .53f)
        val pale = androidx.core.graphics.ColorUtils.blendARGB(base, accent, if (night) .69f else .62f)
        val maxWidth = dp(if (compact) 124 else 280).toFloat()
        val maxHeight = dp(if (compact) 66 else 132).toFloat()
        return object : android.graphics.drawable.Drawable() {
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val fold = android.graphics.Path().apply {
                moveTo(0f, 0f); lineTo(1f, 0f); lineTo(1f, 1f)
                lineTo(.46f, .69f); cubicTo(.28f, .60f, .42f, .45f, 0f, 0f); close()
            }
            private val inner = android.graphics.Path().apply {
                moveTo(.68f, 0f); lineTo(1f, 0f); lineTo(1f, .17f)
                cubicTo(.57f, .29f, .22f, .51f, .46f, .69f)
                cubicTo(.22f, .53f, .50f, .24f, .68f, 0f); close()
            }
            private val gradient = android.graphics.LinearGradient(0f, 0f, .27f, .84f,
                intArrayOf(face, dark, base, face), floatArrayOf(0f,.38f,.57f,1f),
                android.graphics.Shader.TileMode.CLAMP)
            override fun draw(canvas: android.graphics.Canvas) {
                val b = bounds
                if (b.isEmpty) return
                paint.color = base
                canvas.drawRect(b, paint)
                val w = minOf(maxWidth, b.width() * .30f)
                val h = minOf(maxHeight, b.height() * .34f)
                val checkpoint = canvas.save()
                canvas.translate(if (rtl) b.left.toFloat() + w else b.right.toFloat() - w, b.top.toFloat())
                canvas.scale(if (rtl) -w else w, h)
                paint.shader = gradient; canvas.drawPath(fold, paint); paint.shader = null
                paint.color = face; canvas.drawPath(inner, paint)
                paint.color = pale; paint.style = android.graphics.Paint.Style.STROKE; paint.strokeWidth = .008f
                canvas.drawPath(inner, paint); paint.style = android.graphics.Paint.Style.FILL
                canvas.restoreToCount(checkpoint)
            }
            override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
            @Suppress("DEPRECATION")
            override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
        }
    }

    private fun editorialGalleryControl(title: String, selected: Boolean, tab: Boolean = false,
                                        click: () -> Unit) = SettingButton(this, MUTED, ACCENT).apply {
        val accent = editorialGalleryAccent()
        val fill = if (DiConnectAccent.index(this@DiPlayActivity) != 0) DiConnectAccent.fill(this@DiPlayActivity) else accent
        isAllCaps = false
        text = title
        textSize = 16f
        setTextColor(if (selected && !tab) Color.WHITE else TEXT)
        setTypeface(typeface, Typeface.BOLD)
        minHeight = dp(48)
        minimumHeight = dp(48)
        val inset = dp(if (tab && resources.configuration.screenWidthDp < 900) 8 else 12)
        setPaddingRelative(inset, dp(6), inset, dp(6))
        stateListAnimator = null
        val face: android.graphics.drawable.Drawable = if (tab) {
            // Flat editorial category labels: a single cobalt underline for the chosen category.
            android.graphics.drawable.LayerDrawable(arrayOf(ColorDrawable(Color.TRANSPARENT),
                ColorDrawable(if (selected) accent else Color.TRANSPARENT))).apply {
                setLayerHeight(1, dp(3))
                setLayerGravity(1, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL)
            }
        } else GradientDrawable().apply {
            setColor(if (selected) fill else Color.TRANSPARENT)
            setStroke(dp(1), if (selected) fill else BORDER)
            cornerRadius = dp(6).toFloat()
        }
        background = android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(RIPPLE), face, null)
        foreground = focusRing(6)
        isSelected = selected
        searchIndexSink?.add(title.substringBefore(VALUE_SEPARATOR))
        setOnClickListener { click() }
    }

    /** Keep the chosen option on-screen when the gallery rebuilds, without clipping the rest. */
    private fun themeOptionStrip(options: LinearLayout, selectedOption: View?) =
        android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(options, android.widget.FrameLayout.LayoutParams(-2, -2))
            if (selectedOption != null) doOnLayout {
                scrollTo(selectedOption.left - (width - selectedOption.width) / 2, 0)
            }
        }

    private fun themeCategoryName(category: ThemeCategory) = when (category) {
        ThemeCategory.EVERYDAY -> R.string.di_connect_theme_category_everyday
        ThemeCategory.TECH -> R.string.di_connect_theme_category_tech
        ThemeCategory.LUXURY_INSPIRED -> R.string.di_connect_theme_category_luxury_inspired
        ThemeCategory.LUXURY -> R.string.di_connect_theme_category_luxury
        ThemeCategory.SPORT -> R.string.di_connect_theme_category_sport
        ThemeCategory.NIGHT -> R.string.di_connect_theme_category_night
        ThemeCategory.PETS -> R.string.di_connect_theme_category_pets
        ThemeCategory.SIGNATURE -> R.string.di_connect_theme_category_signature
        ThemeCategory.CONCEPT -> R.string.di_connect_theme_category_concept
    }

    private fun chooseTheme(theme: ClusterTheme, connection: ClusterConnection) {
        val before = ClusterThemeStore.selected(this, ClusterConnection.ANDROID_AUTO).projectionWindow
        ClusterThemeStore.select(this, connection, theme.id)
        // Android Auto's map is sized when it connects: a split theme needs a reconnect.
        if (ClusterThemeStore.selected(this, ClusterConnection.ANDROID_AUTO).projectionWindow != before)
            android.widget.Toast.makeText(this, getString(R.string.di_connect_theme_split_reconnect), android.widget.Toast.LENGTH_LONG).show()
        render()
    }

    private fun themeCard(theme: ClusterTheme, connection: ClusterConnection, selected: Boolean,
                          family: List<ClusterTheme>, favourites: Set<String>): View {
        val card = column().apply {
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = dp(8).toFloat()
                if (selected) setStroke(dp(2), editorialGalleryAccent())
            }
            setPadding(dp(5), dp(5), dp(5), dp(5))
            isClickable = true
            isFocusable = true
            isSelected = selected
            foreground = focusRing(8)
            contentDescription = ClusterDesignerGallery.accessibilityLabel(theme)
            setOnClickListener { chooseTheme(theme, connection) }
        }
        val conceptArt = ClusterThemeGalleryArtwork.drawableFor(theme.id, connection)
        card.addView(ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, dp(12).toFloat())
            }
            clipToOutline = true
            if (conceptArt != null) {
                setImageResource(conceptArt)
            } else {
                val ready = ClusterThemePreview.cached(theme, connection)
                if (ready != null) setImageBitmap(ready) else {
                    // An 8:3 frame holds the place while an unillustrated theme renders its preview.
                    setImageDrawable(GradientDrawable().apply { setColor(BUTTON); setSize(720, 270) })
                    this@DiPlayActivity.handler.post { setImageBitmap(ClusterThemePreview.bitmap(this@DiPlayActivity, theme, connection)) }
                }
            }
        }, LinearLayout.LayoutParams(-1, -2))
        val pinned = theme.id in favourites
        val favouriteAction = when {
            family.size > 1 -> R.string.di_connect_theme_manage_favourites
            pinned -> R.string.di_connect_theme_unpin
            else -> R.string.di_connect_theme_pin
        }
        val anyPinned = family.any { it.id in favourites }
        val favourite = button(if (pinned || anyPinned) "★" else "☆", false) {
            if (family.size > 1) {
                val choices = family.map { variant ->
                    getString(if (variant.id in favourites) R.string.di_connect_theme_unpin_named
                        else R.string.di_connect_theme_pin_named, variant.name)
                }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle(R.string.di_connect_theme_manage_favourites)
                    .setItems(choices) { _, index ->
                        val id = family[index].id
                        ClusterThemeStore.setFavourites(this, mapOf(id to (id !in favourites)))
                        render()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            } else {
                ClusterThemeStore.setFavourites(this, mapOf(theme.id to !pinned))
                render()
            }
        }.apply {
            contentDescription = getString(when (favouriteAction) {
                R.string.di_connect_theme_manage_favourites -> R.string.di_connect_theme_manage_favourites_named
                R.string.di_connect_theme_unpin -> R.string.di_connect_theme_unpin_named
                else -> R.string.di_connect_theme_pin_named
            }, theme.name)
            setPadding(0, 0, 0, 0)
            minWidth = dp(48)
            minimumWidth = dp(48)
            textSize = 21f
            if (pinned || anyPinned) setTextColor(ACCENT)
        }
        card.addView(row().apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(column().apply {
                val designer = ClusterDesignerGallery.designer(theme)
                addView(label(designer?.displayName ?: theme.name, 17, TEXT, true))
                if (designer != null) addView(label(theme.name, 14, MUTED, false))
                if (conceptArt != null) addView(label(getString(R.string.di_connect_theme_concept_art), 13, MUTED, false))
                if (selected) addView(label(getString(R.string.di_connect_theme_in_use), 14, ACCENT, true))
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(favourite, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        // Colour choices stay reachable when the card is narrower than the swatches.
        if (family.size > 1) {
            val swatches = row().apply { gravity = Gravity.CENTER_VERTICAL }
            var selectedSwatch: View? = null
            // The refreshed ARC designs have distinct artwork, not just a palette.
            // Name the choices so Vector and Solar can be identified before selecting them.
            val namedArcStyles = ClusterThemeFamilies.key(theme) == "arcs"
            family.forEachIndexed { i, variant ->
                if (i > 0) swatches.addView(space(CONTROL_GAP_DP), LinearLayout.LayoutParams(dp(CONTROL_GAP_DP), 1))
                val current = variant.id == theme.id
                val accent = variant.accent or 0xFF000000.toInt()
                val namedStyle = namedArcStyles || ClusterDesignerGallery.designer(variant) != null
                val swatch = android.widget.TextView(this).apply {
                    text = if (namedStyle) variant.name else "${i + 1}"
                    if (namedStyle) setPadding(dp(12),0,dp(12),0)
                    gravity = Gravity.CENTER
                    textSize = 15f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    val darkContrast = androidx.core.graphics.ColorUtils.calculateContrast(Color.BLACK, accent)
                    val lightContrast = androidx.core.graphics.ColorUtils.calculateContrast(Color.WHITE, accent)
                    setTextColor(if (darkContrast >= lightContrast) Color.BLACK else Color.WHITE)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        if (namedArcStyles) {
                            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                            cornerRadius = dp(24).toFloat()
                        } else shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(accent)
                        setStroke(dp(if (current) 3 else 1), if (current) TEXT else BORDER)
                    }
                    contentDescription = variant.name
                    isClickable = true
                    isFocusable = true
                    isSelected = current
                    setOnClickListener { chooseTheme(variant, connection) }
                }
                if (current) selectedSwatch = swatch
                swatches.addView(swatch, LinearLayout.LayoutParams(if (namedStyle) -2 else dp(48), dp(48)))
            }
            card.addView(themeOptionStrip(swatches, selectedSwatch),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        }
        // The photo button lives on the Co-Pilot card itself, so it is right where the driver taps.
        if (theme.speed == ClusterTheme.Speed.DOG_TAG) {
            card.addView(button(getString(R.string.di_connect_theme_choose_photo), true) {
                ClusterThemeStore.select(this@DiPlayActivity, connection, theme.id)
                coPilotPicker.launch("image/*")
            }, LinearLayout.LayoutParams(-1, dp(if (isCompactLayout) 48 else 56)).apply { topMargin = dp(8) })
        }
        return card
    }

    private fun connect(wireless: Boolean) {
        if (com.andrerinas.openheadunit.DiConnectEngine.needsStop()) {
            com.andrerinas.openheadunit.DiConnectEngine.stopThen {
                if (!isFinishing && !isDestroyed) connect(wireless)
            }
            return
        }
        startupHotspotCancelled = true
        if (wireless && pendingCarHotspotSetup) { toast(getString(R.string.save_your_hotspot_details_in_connection_setup_first)); page = "connection"; render(); return }
        if (setupError != null) { toast(setupError!!); return }
        if (wireless && AirPlayPersistence.loadWirelessHotspotMode(this) == WirelessHotspotMode.MANUAL &&
            hotspotError(storedSsid(), storedPassword()) != null) {
            pendingCarHotspotSetup = true
            page = "connection"
            render()
            toast(getString(R.string.save_the_name_and_password_from_the_car_s_hotspot_settings))
            return
        }
        if (wireless && carHotspotOff()) { carHotspotOffDialog(); return }
        if (wireless && DiPlayPreferences.phoneAddress(this) == null) {
            pendingWireless = true; choosePhone(); return
        }
        val preferences = getSharedPreferences("diplay", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !preferences.getBoolean("notification_asked", false)) {
            preferences.edit().putBoolean("notification_asked", true).apply()
            notificationTransport = wireless
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        val open = {
            AirPlayPersistence.saveWirelessEnabled(this, wireless)
            openProjection()
        }
        if (CarPlayBackgroundSession.hasSession()) CarPlayBackgroundSession.stop { runOnUiThread { open() } }
        else open()
    }
    private fun openProjection() {
        OwnScreenStart.start(this, Intent(this, CarPlayHostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }
    private fun choosePhone() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            bluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT); return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            // Android here has no Bluetooth for apps at all, so there is no switch to send the driver to.
            pendingWireless = false
            appDialogBuilder().setTitle(getString(R.string.wireless_carplay_2))
                .setMessage(getString(R.string.bluetooth_cannot_open_connections))
                .setPositiveButton(getString(R.string.got_it), null).show(); return
        }
        if (!adapter.isEnabled) {
            // Back from Bluetooth settings and still off: on some head units the switch will not stay on.
            val message = getString(R.string.enable_the_car_s_bluetooth_and_pair_your_iphone_first) +
                if (bluetoothSettingsVisited) "\n\n" + getString(R.string.bluetooth_will_not_stay_on_hint) else ""
            appDialogBuilder().setTitle(getString(R.string.turn_on_bluetooth))
                .setMessage(message)
                .setPositiveButton(getString(R.string.open_bluetooth)) { _, _ ->
                    bluetoothSettingsVisited = true
                    openBluetoothSettings()
                }
                .setNegativeButton(getString(R.string.later), null).show(); return
        }
        val devices = runCatching { adapter.bondedDevices.sortedBy { it.name ?: "" } }.getOrDefault(emptyList())
        if (devices.isEmpty()) {
            appDialogBuilder().setTitle(getString(R.string.pair_your_iphone))
                .setMessage(getString(R.string.on_your_iphone_open_settings_bluetooth_and_pair_with_the_c))
                .setPositiveButton(getString(R.string.open_bluetooth)) { _, _ -> openBluetoothSettings() }
                .setNegativeButton(getString(R.string.got_it), null).show(); return
        }
        appDialogBuilder().setTitle(getString(R.string.choose_your_iphone))
            .setItems(devices.map { device ->
                val name = device.name ?: getString(R.string.paired_device)
                if (devices.count { it.name == device.name } > 1) "$name · ${device.address.takeLast(5)}" else name
            }.toTypedArray()) { _, index ->
                val device = devices[index]
                DiPlayPreferences.savePhone(this, device.address, device.name ?: "iPhone")
                val start = pendingWireless; pendingWireless = false
                render()
                if (start) connect(true)
            }.setNeutralButton(getString(R.string.pair_another)) { _, _ -> openBluetoothSettings() }
            .setNegativeButton(getString(R.string.cancel)) { _, _ -> pendingWireless = false }.show()
    }

    private fun wirelessHelp() {
        appDialogBuilder().setTitle(getString(R.string.wireless_connection_help))
            .setMessage(getString(R.string.pair_your_iphone_with_the_car_s_bluetooth_keep_wi_fi_on_an))
            .setPositiveButton(getString(R.string.got_it), null)
            .setNeutralButton(getString(R.string.reset_carplay_wi_fi)) { _, _ ->
                confirmWirelessReset()
            }.show()
    }

    private fun handleWirelessRecovery() {
        if (page != "wireless-recovery") return
        page = "home"; render()
        confirmWirelessReset()
    }

    private fun confirmWirelessReset() {
        appDialogBuilder().setTitle(getString(R.string.reset_carplay_wi_fi_2))
            .setMessage(getString(R.string.this_ends_the_existing_wi_fi_direct_connection_including_o))
            .setPositiveButton(getString(R.string.reset_and_connect)) { _, _ ->
                CarPlayBackgroundSession.stop { runOnUiThread { resetWirelessGroup() } }
            }.setNegativeButton(getString(R.string.cancel), null).show()
    }

    private fun resetWirelessGroup() {
        val manager = getSystemService(android.net.wifi.p2p.WifiP2pManager::class.java)
        if (manager == null) { toast(getString(R.string.this_head_unit_does_not_support_wi_fi_direct)); return }
        val channel = manager.initialize(this, mainLooper, null)
        try {
            manager.requestGroupInfo(channel) { group ->
                if (group == null) { channel.closeCompat(); connect(true); return@requestGroupInfo }
                manager.removeGroup(channel, object : android.net.wifi.p2p.WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        val deadline = android.os.SystemClock.elapsedRealtime() + 4000
                        fun waitUntilRemoved() {
                            manager.requestGroupInfo(channel) { remaining ->
                                when {
                                    remaining == null -> { channel.closeCompat(); if (!isFinishing && !isDestroyed) connect(true) }
                                    android.os.SystemClock.elapsedRealtime() >= deadline -> {
                                        channel.closeCompat(); toast(getString(R.string.wi_fi_direct_is_still_busy_close_the_other_projection_app))
                                    }
                                    else -> handler.postDelayed({ waitUntilRemoved() }, 200)
                                }
                            }
                        }
                        waitUntilRemoved()
                    }
                    override fun onFailure(reason: Int) { channel.closeCompat(); toast(getString(R.string.could_not_reset_wi_fi_direct_close_the_other_projection_ap)) }
                })
            }
        } catch (_: SecurityException) {
            channel.closeCompat(); permissionHelp(getString(R.string.wireless_permissions), getString(R.string.allow_nearby_devices_and_on_older_android_versions_locatio))
        }
    }

    private fun refreshStatus() {
        bindStartStatus(CarPlayBackgroundSession.hasSession(), CarPlayBackgroundSession.active,
            com.andrerinas.openheadunit.DiConnectAndroidAuto.isConnected(this))
        refreshReconnectBar()
        refreshReadiness()
    }

    // Presentation only. No session is started or stopped by rendering a state.
    private fun bindStartStatus(running: Boolean, active: Boolean, aaConnected: Boolean) {
        // A USB session shares this card's status and Disconnect, but not its wireless title or Wi-Fi hint (#742).
        val wired = HomeCardTransport.wired(running, AirPlayPersistence.loadWirelessEnabled(this))
        homeCardTitle?.text = when {
            running -> getString(if (wired) R.string.home_usb_carplay else R.string.wireless_carplay)
            // Android Auto owns the same start card while it is connected; CarPlay keeps its own.
            aaConnected -> getString(R.string.di_connect_aa_connected)
            else -> getString(R.string.di_connect_home_title)
        }
        homeConnectionHint?.visibility = if (wired) View.GONE else View.VISIBLE
        if (editorialStart) {
            // Android Auto already reports its active state in the status field.
            homeCardTitle?.visibility = if (aaConnected && !running) View.GONE else View.VISIBLE
        }
        homeStatusDot?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (active || aaConnected) READY
                else ACCENT)
        }
        status?.text = when {
            active -> getString(R.string.carplay_connected)
            running -> getString(R.string.connecting_to_your_iphone)
            aaConnected -> getString(R.string.di_connect_aa_connected)
            com.andrerinas.openheadunit.DiConnectAndroidAuto.phoneName(this) != null -> "${getString(R.string.status_ready_for_prefix)}${com.andrerinas.openheadunit.DiConnectAndroidAuto.phoneName(this)}"
            else -> getString(R.string.ready_when_you_are)
        }
        if (lastRunning != running) {
            connectButton?.text = if (running) getString(R.string.open_carplay) else getString(R.string.connect_phone)
            disconnectButton?.visibility = if (running) View.VISIBLE else View.GONE
            disconnectButton?.isEnabled = true
            lastRunning = running
        }
        connectButton?.isEnabled = setupError == null
        androidAutoButton?.text = getString(if (aaConnected) R.string.di_connect_open_android_auto
            else R.string.di_connect_connect_android_auto)
    }

    private fun authorizeClusterRouting() {
        val app = applicationContext
        Thread({
            val result = runCatching {
                com.shilapi.xcertplay.adb.LocalAdb(com.shilapi.xcertplay.adb.AdbKeys.load(app)).use {
                    it.connect(mayAsk = true)
                }
            }.getOrNull()
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    toast(if (result == com.shilapi.xcertplay.adb.LocalAdb.Access.READY)
                        getString(R.string.adb_access_ready) else getString(R.string.adb_not_approved))
                    if (result == com.shilapi.xcertplay.adb.LocalAdb.Access.READY) ClusterActivityOutput.retry()
                }
            }
        }, "adb-cluster-authorize").start()
    }

    private fun reportFileName() = "DiConnect-${SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())}.txt"

    private fun saveReportToDownloads() {
        if (exportInProgress) return
        if (DiagnosticExportStore.needsStoragePermission(this)) {
            runCatching { reportStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
                .onFailure { exportDiagnostics() }
        } else exportDiagnostics()
    }

    private fun chooseReportDestination() {
        // Some head units omit or disable DocumentsUI. Launch itself can throw, before
        // the result callback and the background writer's exception handler ever run.
        if (exportInProgress) return
        runCatching { export.launch(reportFileName()) }.onFailure { exportDiagnostics() }
    }

    private fun showHavalConnectionReport() {
        val now = android.os.SystemClock.elapsedRealtime()
        val home = GwmVehicleData.latest?.takeIf { now >= it.atMillis && it.fresh(now) }
        val evidence = HavalCapabilityReport.Evidence(
            homeFresh = buildSet {
                if (home?.speedKph != null) add(VehicleReading.SPEED)
                if (home?.gear != null) add(VehicleReading.GEAR)
                if (home?.fuelPercent != null) add(VehicleReading.FUEL)
                if (home?.rangeKm != null) add(VehicleReading.RANGE)
                if (home?.outsideTempC != null) add(VehicleReading.OUTSIDE)
                if (home?.odometerKm != null) add(VehicleReading.ODOMETER)
                if (home?.batteryCurrentA != null) add(VehicleReading.BATTERY_CURRENT)
                if (home?.engineRpm != null) add(VehicleReading.RPM)
            },
            androidAutoFresh = com.andrerinas.openheadunit.DiConnectAndroidAuto.observedVehicleReadings(now),
        )
        val report = HavalCapabilityReport.report(evidence, hotspot = HotspotBandGuard.cachedObservation()).lineSequence()
            .mapNotNull(DiagnosticRedactor::redact).joinToString("\n")
        val body = label(report, 13, TEXT).apply {
            setPadding(dp(24), dp(12), dp(24), dp(12))
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        appDialogBuilder().setTitle(getString(R.string.haval_connection_report))
            .setView(ScrollView(appDialogContext()).apply { addView(body) })
            .setNegativeButton(getString(R.string.close), null)
            .setPositiveButton(getString(R.string.save_diagnostic_report)) { _, _ ->
                exportDiagnostics(reportOverride = report)
            }.show()
    }

    private fun exportDiagnostics(uri: Uri? = null, reportOverride: String? = null) {
        if (exportInProgress) return
        exportInProgress = true
        exportButton?.apply { isEnabled = false; text = getString(R.string.saving_report) }
        val appContext = applicationContext
        val fileName = reportFileName()
        Thread({
            val result = runCatching {
                val report = reportOverride ?: diagnosticReportText(appContext)
                val savedReport = if (uri != null) {
                    DiagnosticExportStore.write(appContext.contentResolver, uri, report)
                    DiagnosticExportStore.SavedReport(uri)
                } else DiagnosticExportStore.saveWithoutPicker(appContext, fileName, report)
                savedReport to report
            }
            runOnUiThread {
                exportInProgress = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                exportButton?.apply { isEnabled = true; text = getString(R.string.save_diagnostic_report) }
                if (result.isSuccess) {
                    val (savedReport, report) = result.getOrThrow()
                    appDialogBuilder().setTitle(getString(R.string.diagnostic_report_saved))
                        .setMessage(when {
                            savedReport.savedInApp -> getString(R.string.diagnostic_report_saved_in_app)
                            savedReport.savedPath != null -> getString(R.string.diagnostic_report_saved_to_path, savedReport.savedPath)
                            uri == null -> "Downloads/Di-Connect/$fileName"
                            else -> getString(R.string.your_report_was_saved_to_the_selected_location)
                        })
                        .setPositiveButton(getString(R.string.view_diagnostic_report)) { _, _ -> showDiagnosticReport(report) }
                        .setNegativeButton(getString(R.string.done), null)
                        .setNeutralButton(getString(R.string.share)) { _, _ ->
                            runCatching {
                                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"; putExtra(Intent.EXTRA_STREAM, savedReport.uri)
                                    clipData = android.content.ClipData.newRawUri(getString(R.string.report_clip_label), savedReport.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }, getString(R.string.share_diagnostic_report)))
                            }.onFailure { showDiagnosticReport(report) }
                        }.show().also { dialog ->
                            listOf(android.content.DialogInterface.BUTTON_NEUTRAL, android.content.DialogInterface.BUTTON_NEGATIVE).forEach { which ->
                                dialog.getButton(which)?.let { b ->
                                    (b.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let { it.marginEnd = dp(24); b.layoutParams = it }
                                }
                            }
                        }
                } else {
                    appDialogBuilder().setTitle(getString(R.string.could_not_save_the_report))
                        .setMessage(getString(R.string.check_that_storage_is_available_or_choose_another_save_loc))
                        .apply {
                            if (reportOverride == null) setPositiveButton(getString(R.string.choose_location)) { _, _ -> chooseReportDestination() }
                            else setPositiveButton(getString(R.string.view_diagnostic_report)) { _, _ -> showDiagnosticReport(reportOverride) }
                        }
                        .setNegativeButton(getString(R.string.close), null).show()
                }
            }
        }, "diplay-export").start()
    }

    /** The text of a diagnostic report. It reads the session logs, so call it off the main thread. */
    private fun diagnosticReportText(appContext: Context): String = buildString {
        appendLine("Di-Connect ${version()} · private beta diagnostic report")
        appendLine("--- Android Auto and GWM HUD ---")
        appendLine(runCatching {
            com.andrerinas.openheadunit.utils.DiagnosticReport.build(appContext)
        }.getOrElse { "Android Auto diagnostics unavailable: ${it.javaClass.simpleName}" })
        appendLine("--- CarPlay diagnostics ---")
        appendLine("Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT}")
        appendLine("Head unit: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Connection: ${if (AirPlayPersistence.loadWirelessEnabled(appContext)) "wireless" else "USB"}")
        AirPlayPersistence.loadUsbChargingCurrent(appContext).let {
            appendLine("USB charging offer: ${it.key} (${it.milliAmps} mA)")
        }
        appendLine("Authentication: local experimental beta identity; no remote fallback")
        appendLine("CarPlay setup: ${if (setupError == null) "ready" else "authentication unavailable"}")
        appendLine("Saved video preference (may differ from active session): ${if (AirPlayPersistence.loadHevcEnabled(appContext)) "HEVC" else "H.264"}; ${AirPlayPersistence.loadFps(appContext)} fps")
        appendLine("Media-key audio focus: ${if (AirPlayPersistence.loadDisableMediaKeyAudioFocus(appContext)) "disabled" else "enabled"}")
        appendLine("MTK decoder tuning preference: ${if (AirPlayPersistence.loadMtkDecoderTuning(appContext)) "enabled" else "disabled"}")
        appendLine("CarPlay size: ${AirPlayPersistence.loadWidthPhysicalMm(appContext).let { mm -> "${com.shilapi.xcertplay.airplay.CarPlaySize.exact(mm)?.label ?: "Custom"}, $mm mm" }}")
        appendLine("Saved resolution preference (may differ from active session): ${AirPlayPersistence.loadDisplayScalePercent(appContext)}%")
        appendLine("Session: ${if (CarPlayBackgroundSession.active) "active" else if (CarPlayBackgroundSession.hasSession()) "connecting" else "stopped"}")
        appendLine(PhoneWakeDiagnostics.report(appContext))
        appendLine("Head-unit board: ${Build.BOARD}; hardware: ${Build.HARDWARE}; build: ${Build.DISPLAY}")
        appendLine()
        appendLine(BluetoothDiagnosticSnapshot.report(appContext))
        appendLine()
        appendLine("--- Current cluster display diagnostics (even when disabled) ---")
        appendLine(ClusterMapPresentation.diagnosticReport(appContext))
        if (H7FuelDoorSide.leftForBuild()) appendLine(H7DisplayPowerEvidence.report(appContext))
        appendLine()
        appendLine("--- ADB cluster activity routing ---")
        appendLine("adbClusterActivityEnabled=${AirPlayPersistence.loadAdbClusterEnabled(appContext)}")
        appendLine("clusterActivityMainTask=${ClusterActivityOutput.mainTaskId} surfaceValid=${ClusterActivityOutput.surface?.isValid}")
        AdbClusterRouter.report(appContext).lineSequence().forEach { line ->
            DiagnosticRedactor.redact(line)?.let { appendLine(it) }
        }
        appendLine()
        appendLine("--- Standalone HUD compatibility ---")
        appendLine(BydOutputSettings.standaloneHudDiagnosticReport(appContext))
        appendLine()
        appendLine("--- BYD vehicle-data probe ---")
        appendLine(
            "mode=${if (BydOutputSettings.legacyVehicleProbe(appContext)) "legacy-probe" else "default"} " +
                "switches location=${AirPlayPersistence.loadLocationReportingEnabled(appContext)} " +
                "battery=${BydOutputSettings.batteryToIphone(appContext)} " +
                "wheelSpeed=${BydOutputSettings.wheelSpeedToIphone(appContext)} " +
                "parkedVideo=${BydOutputSettings.videoWhileParked(appContext)}",
        )
        val bydCapabilities = BydVehicleFieldStore.load(appContext)
        if (bydCapabilities == null) {
            appendLine("no saved successful probe")
        } else {
            appendLine(
                "catalog=${bydCapabilities.catalogAvailable} detectedAt=${bydCapabilities.detectedAtMillis} " +
                    "savedFirmware=${bydCapabilities.firmwareKey} " +
                    "currentFirmware=${BydVehicleFieldStore.firmwareKey()}",
            )
            for (field in BydVehicleField.entries) {
                val probe = bydCapabilities.result(field)
                appendLine("${field.name}: supported=${probe.supported} " +
                    (probe.address?.let { "tx=${it.transaction} dev=${it.device} fid=${it.fid} source=${it.source}" }
                        ?: "address=none"))
            }
        }
        appendLine()
        appendLine("--- Last display negotiation (timestamps distinguish it from current settings) ---")
        appendLine(DisplayDiagnosticSnapshot.report(appContext))
        appendLine()
        appendLine("--- Last received boot and app-launch result ---")
        appendLine(StartupDiagnosticSnapshot.report(appContext))
        appendLine("Startup settings: openAfterBoot=${AirPlayPersistence.loadAutoStartOnBoot(appContext)} " +
            "connectWhenOpened=${DiPlayPreferences.autoConnect(appContext)}")
        appendLine("Car hotspot control: autoEnable=${CarHotspotSettings.enabled(appContext)} " +
            "writeSettings=${CarHotspotTethering.permitted(appContext)} " +
            "bydHeadUnit=${runCatching { CarHotspotSetup.isBydHeadUnit(appContext) }.getOrNull()} " +
            "hotspotOn=${runCatching { com.shilapi.xcertplay.network.CarHotspotStatus.isEnabled(appContext) }.getOrNull()}")
        appendLine(HotspotBandProbe.report())
        appendLine(HotspotBandGuard.report())
        appendLine(DiConnectPhoneWake.report())
        appendLine("App opened at start: ${DiConnectStartApp.last}")
        appendLine("Bluetooth music during Android Auto: ${com.andrerinas.openheadunit.gwm.GwmBluetoothMedia.last}")
        appendLine("Car Wi-Fi during Android Auto: ${com.andrerinas.openheadunit.gwm.GwmCarWifi.last}")
        appendLine("Wheel voice button in Android Auto: ${com.andrerinas.openheadunit.gwm.GwmVoiceKey.last}")
        appendLine("Android Auto now playing from the phone: ${com.andrerinas.openheadunit.DiConnectViews.musicReport()}")
        if (GwmMode.detected()) {
            appendLine("Android Auto exit audio (observations only): ${com.andrerinas.openheadunit.DiConnectViews.exitAudioReport()}")
        }
        appendLine("Home airflow direction: ${HomeAirflow.last}")
        append(CarWifiScanReport.report(appContext))
        appendLine(AdbSwitch.report(appContext))
        appendLine(WheelKeyService.report(appContext))
        WheelKeyLog.report(WheelKeyService.connected()).forEach { appendLine(it) }
        appendLine()
        appendLine(UpdateAvailability.report(appContext, System.currentTimeMillis()))
        appendLine()
        appendLine("--- Recent own-app process exits (Android 11+) ---")
        appendLine(ProcessExitDiagnostics.report(appContext))
        appendLine()
        appendLine("--- Last crash recorded by DiPlay ---")
        appendLine(CrashRecord.report(appContext))
        appendLine()
        for (name in SessionLogFile.REPORT_NAMES) {
            val file = File(appContext.filesDir, "logs/$name")
            if (file.isFile) {
                appendLine("--- $name ---")
                file.useLines { lines -> lines.forEach { line -> DiagnosticRedactor.redact(line)?.let { appendLine(it) } } }
            }
        }
    }

    private fun showDiagnosticReport(report: String) {
        val body = column().apply { setPadding(dp(24), dp(12), dp(24), dp(12)) }
        body.addView(label(getString(R.string.diagnostic_report_copy_hint), 14, MUTED))
        body.addView(label(report, 13, TEXT).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        })
        appDialogBuilder().setTitle(getString(R.string.view_diagnostic_report))
            .setView(ScrollView(appDialogContext()).apply { addView(body) })
            .setPositiveButton(getString(R.string.close), null).show()
    }
    private fun permissionHelp(title: String, body: String) {
        appDialogBuilder().setTitle(title).setMessage(body).setPositiveButton(getString(R.string.app_settings)) { _, _ ->
            openSystem(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }.setNegativeButton(getString(R.string.later), null).show()
    }
    private fun openSystem(intent: Intent) { runCatching { startActivity(intent) }.onFailure { toast(getString(R.string.open_this_setting_from_your_car_s_settings_app)) } }
    private fun toast(message: String) { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }

    private fun playTestTone(streamType: Int) {
        toneStop?.let { handler.removeCallbacks(it) }
        toneStop = null
        testToneTrack?.let { runCatching { it.stop(); it.release() } }
        testToneTrack = null
        var candidate: AudioTrack? = null
        val track = try {
            val pcm = assets.open("navigation_test.pcm").use { it.readBytes() }
            AudioTrack(streamType, 44100, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, pcm.size, AudioTrack.MODE_STREAM).also {
                candidate = it
                check(it.state == AudioTrack.STATE_INITIALIZED)
                check(it.write(pcm, 0, pcm.size) == pcm.size)
                it.play()
            }
        } catch (error: Exception) {
            val state = candidate?.state ?: AudioTrack.STATE_UNINITIALIZED
            candidate?.let { runCatching { it.release() } }
            Log.w("DiPlay", "playTestTone streamType=$streamType unavailable", error)
            toast(getString(R.string.audio_stream_unavailable, streamType, state))
            return
        }
        Log.i("DiPlay", "playTestTone streamType=$streamType state=${track.state} playState=${track.playState}")
        testToneTrack = track
        val stop = Runnable {
            track.stop()
            track.release()
            if (testToneTrack === track) testToneTrack = null
            toneStop = null
        }
        toneStop = stop
        handler.postDelayed(stop, 4500)
    }

    private val channelButtons = mutableListOf<Button>()

    private fun paintChannel(index: Int, selected: Boolean) {
        val target = channelButtons.getOrNull(index) ?: return
        target.isSelected = selected
        target.setTextColor(if (selected) ON_ACCENT else TEXT)
        target.background = android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(RIPPLE),
            buttonShape(if (selected) ACCENT else SURFACE, if (selected) ACCENT else BORDER, target.height),
            null
        )
    }

    private fun channelSelector(): ViewGroup {
        channelButtons.clear()
        val grid = GridLayout(this).apply {
            columnCount = 7
            rowCount = 3
            setPadding(0, dp(8), 0, dp(8))
        }
        for (i in 0..20) {
            val btn = Button(this).apply {
                text = i.toString()
                isAllCaps = false
                textSize = 16f
                minHeight = dp(48)
                stateListAnimator = null
                setOnClickListener {
                    val previous = navigationStreamType
                    navigationStreamType = i
                    if (previous != i) {
                        paintChannel(previous, false)
                        paintChannel(i, true)
                    }
                    playTestTone(i)
                }
            }
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = dp(48)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            grid.addView(btn, params)
            channelButtons.add(btn)
            paintChannel(i, i == navigationStreamType)
        }
        return grid
    }
    private fun version() = packageManager.getPackageInfo(packageName, 0).versionName ?: "0.1.0-beta.1"
    // Keep the standard touch height as a floor when a translated value wraps.
    private fun fitSettingsLabels(card: LinearLayout) {
        for (index in 0 until card.childCount) {
            val button = card.getChildAt(index) as? SettingButton ?: continue
            button.minHeight = dp(if (pairedSettings) 48 else CONTROL_HEIGHT_DP)
            button.minimumHeight = button.minHeight
            button.layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT
        }
    }

    private fun languageSettings(content: LinearLayout) {
        filteredSection(content, SettingsSection.LANGUAGE,
            getString(R.string.language_section_title), R.drawable.ic_dp_language) { card ->
            card.addView(label(getString(R.string.language_hint), 14, MUTED))
            val current = AppLocale.preference(this)
            val languageButton = button("${getString(R.string.language_app_language)} · ${AppLocale.displayName(this, current)}", false) { }
            languageButton.setOnClickListener { AppLocale.showPicker(this) }
            card.addView(languageButton, matchButton(12, 60))
        }
    }

    private fun section(parent: LinearLayout, title: String, icon: Int? = null, build: (LinearLayout) -> Unit) {
        searchIndexSink?.add(title)
        val editorial = page == "settings"
        val card = card()
        if (editorial) {
            card.background = settingsPanel()
            card.setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val heading = row().apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(if (editorial) 8 else 16)) }
        if (icon != null) heading.addView(ImageView(this).apply {
            setImageResource(icon); imageTintList = ColorStateList.valueOf(ACCENT)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(12) })
        heading.addView(label(title, if (editorial) 18 else 22, TEXT, true,
            centreGlyphs = icon != null && usesChineseGlyphAlignment(resources.configuration.locales[0].language, title)),
            LinearLayout.LayoutParams(0, -2, 1f))
        if (editorial) {
            heading.foreground = android.graphics.drawable.LayerDrawable(arrayOf(ColorDrawable(BORDER))).apply {
                setLayerHeight(0, dp(1))
                setLayerGravity(0, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL)
            }
        }
        card.addView(heading, LinearLayout.LayoutParams(-1, -2).apply { if (editorial) bottomMargin = dp(8) })
        build(card)
        if (page == "settings") {
            normalizeSpacing(card)
            if (settingsCategory == SettingsCategory.LANGUAGE || pairedSettings ||
                resources.configuration.fontScale > 1.1f) fitSettingsLabels(card)
        }
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(SETTINGS_BLOCK_GAP_DP) })
    }
    private fun audioFocusControls(parent: LinearLayout) {
        toggle(parent, getString(R.string.settings_disable_media_key_audio_focus),
            getString(R.string.settings_disable_media_key_audio_focus_description),
            AirPlayPersistence.loadDisableMediaKeyAudioFocus(this)) {
            AirPlayPersistence.saveDisableMediaKeyAudioFocus(this, it)
            markReconnectNeeded()
        }
        val enabled = AirPlayPersistence.loadAudioFocusEnabled(this)
        val dependent = column().apply { visibility = if (enabled) View.VISIBLE else View.GONE }
        toggle(parent, getString(R.string.contrib_audio_home_toggle_audio_focus),
            getString(R.string.contrib_audio_home_toggle_audio_focus_desc), enabled) {
            AirPlayPersistence.saveAudioFocusEnabled(this, it)
            markReconnectNeeded()
            dependent.visibility = if (it) View.VISIBLE else View.GONE
        }
        toggle(dependent, getString(R.string.audio_focus_auto_yield), getString(R.string.audio_focus_auto_yield_desc),
            AirPlayPersistence.loadAudioFocusAutoYield(this)) {
            AirPlayPersistence.saveAudioFocusAutoYield(this, it)
            markReconnectNeeded()
        }
        parent.addView(dependent)
    }


    private fun settingsColumns(first: LinearLayout, second: LinearLayout) = row().apply {
        isBaselineAligned = false
        gravity = Gravity.TOP
        addView(first, LinearLayout.LayoutParams(0, -2, 1f))
        addView(second, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14) })
    }

    /** The same builder and callbacks feed both layouts. A narrow page uses one parent. */
    private fun pairedSection(parent: LinearLayout, key: SettingsSection, title: String, icon: Int,
                              build: (LinearLayout, LinearLayout) -> Unit) {
        filteredSection(parent, key, title, icon) { panel ->
            if (!pairedSettings) build(panel, panel)
            else {
                val first = column()
                val second = column()
                build(first, second)
                for (group in listOf(first, second)) {
                    normalizeSpacing(group)
                    fitSettingsLabels(group)
                }
                panel.addView(settingsColumns(first, second))
            }
        }
    }

    private fun filteredSection(
        parent: LinearLayout,
        key: SettingsSection,
        title: String,
        icon: Int? = null,
        build: (LinearLayout) -> Unit,
    ) {
        if (settingsSectionFilter?.contains(key) == false) return
        section(parent, title, icon, build)
    }
    // Routing changes affect the live cluster surface as soon as the host resumes.
    // Ask before saving them instead of promising to defer only part of the change.
    private fun reconnectingToggle(parent: LinearLayout, title: String, description: String,
        value: Boolean, save: (Boolean) -> Unit) {
        toggle(parent, title, description, value) { selected ->
            if (!CarPlayBackgroundSession.hasSession()) {
                save(selected)
            } else {
                appDialogBuilder().setTitle(title).setMessage(description)
                    .setPositiveButton(R.string.apply_and_reconnect) { _, _ ->
                        save(selected)
                        reconnectIfRunning()
                    }
                    .setNegativeButton(R.string.cancel) { _, _ -> render() }
                    .setOnCancelListener { render() }
                    .show()
            }
        }
    }

    private fun toggle(parent: LinearLayout, title: String, description: String, value: Boolean, enabled: Boolean = true, save: (Boolean) -> Unit): Switch {
        searchIndexSink?.add(title)
        val result = SettingsWidgets.createSwitchRow(
            context = this,
            label = title,
            description = description,
            checked = value,
            theme = SettingsTheme.card(palette),
            contentDescription = title,
            enabled = enabled,
            onChanged = save,
        )
        parent.addView(result.rowView)
        return result.switch
    }
    // The car's own music rhythm: saved on only once the head unit's audio call is reachable, from DiPlay itself or
    // over its ADB access.
    private fun carRhythmControl(card: LinearLayout) {
        var row: Switch? = null
        row = toggle(card, getString(R.string.settings_ambient_car_rhythm),
            getString(R.string.settings_ambient_car_rhythm_description), AmbientMusicSettings.load(this).carRhythm) { on ->
            if (!on) {
                AmbientMusicSettings.save(this, AmbientMusicSettings.load(this).copy(carRhythm = false))
                return@toggle
            }
            carRhythmSupportCheck(applicationContext).whenComplete { supported, _ ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    // Switched off again while the check ran (over ADB it takes seconds): that was saved last.
                    if (row?.isChecked != true) return@runOnUiThread
                    if (supported == true) {
                        AmbientMusicSettings.save(this, AmbientMusicSettings.load(this).copy(carRhythm = true))
                    } else {
                        toast(getString(R.string.settings_ambient_car_rhythm_unavailable))
                        row?.isChecked = false
                    }
                }
            }
        }
    }

    private fun ambientConfigurationLabel(value: AmbientMusicSettings.Values): String {
        val mode = if (!value.music) getString(R.string.settings_ambient_static) else when (value.colorMode) {
            AmbientColorMode.ENERGY -> getString(R.string.settings_ambient_energy)
            AmbientColorMode.BEAT -> getString(R.string.settings_ambient_beat)
            AmbientColorMode.TEMPO -> getString(R.string.settings_ambient_tempo)
            AmbientColorMode.BASS -> getString(R.string.settings_ambient_bass)
            AmbientColorMode.SMART -> getString(R.string.settings_ambient_smart)
        }
        val speed = when (value.speed) { AmbientColorSpeed.SLOW -> getString(R.string.settings_ambient_slow); AmbientColorSpeed.STANDARD -> getString(R.string.settings_ambient_standard); AmbientColorSpeed.FAST -> getString(R.string.settings_ambient_fast) }
        return getString(R.string.settings_ambient_configuration) + " · " + getString(R.string.settings_ambient_summary, getString(if (value.enabled) R.string.settings_ambient_enabled else R.string.settings_ambient_disabled), mode, speed, value.selectedColors.size, value.brightness)
    }

    private fun ambientModeDescription(mode: AmbientColorMode): String = getString(when (mode) {
        AmbientColorMode.ENERGY -> R.string.settings_ambient_mode_energy_desc
        AmbientColorMode.BEAT -> R.string.settings_ambient_mode_beat_desc
        AmbientColorMode.TEMPO -> R.string.settings_ambient_mode_tempo_desc
        AmbientColorMode.BASS -> R.string.settings_ambient_mode_bass_desc
        AmbientColorMode.SMART -> R.string.settings_ambient_mode_smart_desc
    })

    private fun ambientBrightnessText(level: Int): String =
        if (level <= 0) getString(R.string.settings_ambient_minimum) else getString(R.string.settings_ambient_brightness_value, level)

    private fun showAmbientConfiguration() {
        var draft = AmbientMusicSettings.load(this)
        val body = column().apply { setPadding(dp(24), dp(12), dp(24), dp(12)) }
        body.addView(label(getString(R.string.settings_ambient_parked_notice), 14, MUTED))
        body.addView(space(12))
        body.addView(label(getString(R.string.settings_ambient_behavior_title), 16, ACCENT, bold = true))
        val behavior = label("", 14, MUTED)
        body.addView(behavior)
        body.addView(space(12))
        lateinit var colorGrid: AmbientSwatchGrid
        lateinit var colorHint: TextView
        lateinit var musicOptions: LinearLayout
        fun refreshAmbient() {
            behavior.text = AmbientBehaviorText.lines(this, draft).joinToString("\n") { "• $it" }
            musicOptions.visibility = if (draft.music) View.VISIBLE else View.GONE
            val album = draft.colorSource == AmbientColorSource.ALBUM
            colorGrid.single = !draft.music
            colorGrid.setInteractive(!album)
            colorHint.text = getString(when {
                album -> R.string.settings_ambient_colors_hint_album
                draft.music -> R.string.settings_ambient_colors_hint_follow
                else -> R.string.settings_ambient_colors_hint_fixed
            })
        }
        toggle(body, getString(R.string.settings_ambient_enable), getString(R.string.settings_ambient_enable_description), draft.enabled) {
            draft = draft.copy(enabled = it)
            refreshAmbient()
        }
        toggle(body, getString(R.string.settings_ambient_music), getString(R.string.settings_ambient_music_description), draft.music) {
            draft = draft.copy(music = it)
            if (!it) {
                // Fixed mode shows a single color, the first of the selection, as the lamps do.
                val only = draft.selectedColors.first()
                draft = draft.copy(selectedColors = listOf(only), color = only)
                colorGrid.setSelection(setOf(only))
            }
            refreshAmbient()
        }
        musicOptions = column()
        val modeNote = choiceNote(ambientModeDescription(draft.colorMode))
        choice(musicOptions, getString(R.string.settings_ambient_color_mode), listOf(getString(R.string.settings_ambient_energy), getString(R.string.settings_ambient_beat), getString(R.string.settings_ambient_tempo), getString(R.string.settings_ambient_bass), getString(R.string.settings_ambient_smart)), draft.colorMode.ordinal, reconnects = false) {
            draft = draft.copy(colorMode = AmbientColorMode.entries[it])
            modeNote.text = ambientModeDescription(draft.colorMode)
        }
        musicOptions.addView(modeNote)
        choice(musicOptions, getString(R.string.settings_ambient_speed), listOf(getString(R.string.settings_ambient_slow), getString(R.string.settings_ambient_standard), getString(R.string.settings_ambient_fast)), draft.speed.ordinal, reconnects = false) {
            draft = draft.copy(speed = AmbientColorSpeed.entries[it])
        }
        body.addView(musicOptions)
        choice(body, getString(R.string.settings_ambient_idle), listOf(getString(R.string.settings_ambient_idle_steady), getString(R.string.settings_ambient_idle_car), getString(R.string.settings_ambient_idle_off)), draft.idle.ordinal, reconnects = false) {
            draft = draft.copy(idle = AmbientIdleBehavior.entries[it])
            refreshAmbient()
        }
        toggle(body, getString(R.string.settings_ambient_album), getString(R.string.settings_ambient_album_description), draft.colorSource == AmbientColorSource.ALBUM) {
            draft = draft.copy(colorSource = if (it) AmbientColorSource.ALBUM else AmbientColorSource.SELECTED)
            refreshAmbient()
        }
        body.addView(space(12))
        body.addView(label(getString(R.string.settings_ambient_colors_title), 16, ACCENT, bold = true))
        colorHint = label("", 13, MUTED)
        body.addView(colorHint)
        body.addView(space(8))
        colorGrid = AmbientSwatchGrid(
            this, ACCENT,
            initial = if (draft.music) draft.selectedColors.toSet() else setOf(draft.selectedColors.first()),
            single = !draft.music,
            onChanged = { colors ->
                val sorted = colors.sorted()
                draft = draft.copy(selectedColors = sorted, color = sorted.first())
            },
            onLastDeselected = { toast(getString(R.string.settings_ambient_select_one)) },
        )
        body.addView(colorGrid)
        body.addView(space(12))
        body.addView(label(getString(R.string.settings_ambient_brightness), 16, ACCENT, bold = true))
        val brightnessValue = label(ambientBrightnessText(draft.brightness), 14, MUTED)
        body.addView(brightnessValue)
        body.addView(SeekBar(this).apply {
            max = 6
            progress = draft.brightness
            contentDescription = getString(R.string.settings_ambient_brightness)
            progressTintList = android.content.res.ColorStateList.valueOf(ACCENT)
            thumbTintList = android.content.res.ColorStateList.valueOf(ACCENT)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, level: Int, fromUser: Boolean) {
                    draft = draft.copy(brightness = level)
                    brightnessValue.text = ambientBrightnessText(level)
                    refreshAmbient()
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }, LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(space(12))
        choice(body, getString(R.string.settings_ambient_area), listOf(getString(R.string.settings_ambient_front), getString(R.string.settings_ambient_rear), getString(R.string.settings_ambient_all)), draft.area - 1, reconnects = false) {
            draft = draft.copy(area = it + 1)
            refreshAmbient()
        }
        refreshAmbient()
        val dialog = AlertDialog.Builder(this).setTitle(getString(R.string.settings_ambient_configuration))
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton(getString(R.string.save), null)
            .setNegativeButton(getString(R.string.cancel), null).create()
        dialog.setOnShowListener {
            val save = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            save.setOnClickListener {
                val selected = draft.copy(colorCycle = draft.music)
                fun commit() {
                    AmbientMusicSettings.save(this, selected)
                    dialog.dismiss()
                    render()
                }
                if (!selected.enabled) commit()
                else {
                    save.isEnabled = false
                    save.text = getString(R.string.settings_ambient_checking)
                    ambientSupportCheck(applicationContext).whenComplete { supported, _ ->
                        runOnUiThread {
                            if (!dialog.isShowing || isFinishing || isDestroyed) return@runOnUiThread
                            save.isEnabled = true
                            save.text = getString(R.string.save)
                            if (supported == true) commit()
                            else toast(getString(R.string.settings_ambient_unavailable))
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    /** Music buffer for one transport. A change reconnects only a running session of that transport. */
    private fun musicBufferChoice(card: LinearLayout, wireless: Boolean) {
        val buffer = com.shilapi.xcertplay.media.MediaAudioBuffer
        val presets = if (wireless) buffer.wirelessPresets else buffer.wiredPresets
        val labels = presets.map { millis ->
            when (millis) {
                buffer.DEFAULT_MILLIS -> getString(R.string.s_300_ms_default)
                buffer.MOST_STABLE_MILLIS -> getString(R.string.s_1000_ms_most_stable)
                else -> getString(R.string.settings_music_buffer_ms, millis)
            }
        }
        val title = getString(if (wireless) R.string.settings_music_buffer_wireless else R.string.settings_music_buffer_wired)
        val sessionTransport = AirPlayPersistence.loadWirelessEnabled(this) == wireless
        choice(card, title, labels,
            presets.indexOf(AirPlayPersistence.loadMediaBufferMillis(this, wireless)).coerceAtLeast(0),
            reconnects = sessionTransport) {
            AirPlayPersistence.saveMediaBufferMillis(this, wireless, presets[it])
        }
    }

    // [announcesReconnect] labels a choice whose [save] reconnects by itself.
    private fun choice(parent: LinearLayout, title: String, options: List<String>, current: Int, reconnects: Boolean = true,
        announcesReconnect: Boolean = reconnects, enabled: Boolean = true, save: (Int) -> Unit) {
        var selection = current
        val button = button("$title · ${options[selection]}", false) {}.apply { isEnabled = enabled }
        button.setOnClickListener {
            var pendingSelection = selection
            appDialogBuilder().setTitle(title)
                .setSingleChoiceItems(options.toTypedArray(), selection) { _, index -> pendingSelection = index }
                .setPositiveButton(getString(if (announcesReconnect && CarPlayBackgroundSession.hasSession()) R.string.apply_and_reconnect else R.string.save)) { _, _ ->
                    if (pendingSelection != selection) {
                        selection = pendingSelection
                        save(selection)
                        button.text = "$title · ${options[selection]}"
                        if (reconnects && CarPlayBackgroundSession.hasSession()) {
                            connect(AirPlayPersistence.loadWirelessEnabled(this))
                        }
                    }
                }.setNegativeButton(getString(R.string.cancel), null).show()
        }
        parent.addView(button, matchButton(0, 60)); parent.addView(space(12))
    }
    private fun card() = column().apply { background = rounded(SURFACE, BORDER); setPadding(dp(24), dp(24), dp(24), dp(24)) }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(-1, -2) }
    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2) }
    private class SettingsSearchEditText(context: android.content.Context) : EditText(context) {
        private val glyphBounds = android.graphics.Rect()
        private var measuredHint: String? = null
        private var measuredHintHeight = -1
        private var measuredHintTextSize = -1f
        private var measuredHintBaseline = 0

        override fun onDraw(canvas: android.graphics.Canvas) {
            val value: CharSequence = if (text.isNullOrEmpty()) hint ?: "" else text
            val drawingBaseline = if (text.isNullOrEmpty() && value.isNotEmpty()) hintBaseline(value) else baseline
            val offset = if (baseline >= 0) {
                val contentCentre = paddingTop + (height - paddingTop - paddingBottom) / 2f
                contentCentre - alignedTextCentreY(this, value, glyphBounds, drawingBaseline)
            } else 0f
            // Text, selection and cursor move together.
            val checkpoint = canvas.save()
            canvas.translate(0f, offset)
            super.onDraw(canvas)
            canvas.restoreToCount(checkpoint)
        }

        /**
         * TextView.baseline describes the editable layout, even while it draws a hint, and a hint in
         * a fallback font can sit differently. Measured once per hint, height and text size rather
         * than on every frame of the blinking cursor.
         */
        private fun hintBaseline(value: CharSequence): Int {
            if (value.toString() != measuredHint || height != measuredHintHeight || paint.textSize != measuredHintTextSize) {
                // The editor scrolls horizontally rather than wrapping: lay the hint out on one line.
                val hintWidth = maxOf(
                    (width - compoundPaddingLeft - compoundPaddingRight).coerceAtLeast(1),
                    kotlin.math.ceil(android.text.Layout.getDesiredWidth(value, paint).toDouble()).toInt(),
                )
                val hintLayout = android.text.StaticLayout.Builder.obtain(value, 0, value.length, paint, hintWidth)
                    .setMaxLines(1).setIncludePad(includeFontPadding).apply {
                        if (Build.VERSION.SDK_INT >= 28) setUseLineSpacingFromFallbacks(isFallbackLineSpacing)
                    }.build()
                measuredHintBaseline = extendedPaddingTop +
                    ((height - extendedPaddingTop - extendedPaddingBottom - hintLayout.height).coerceAtLeast(0) / 2) +
                    hintLayout.getLineBaseline(0)
                measuredHint = value.toString()
                measuredHintHeight = height
                measuredHintTextSize = paint.textSize
            }
            return measuredHintBaseline
        }
    }

    private class HeaderTitleView(context: android.content.Context) : TextView(context) {
        private val glyphBounds = android.graphics.Rect()

        override fun onDraw(canvas: android.graphics.Canvas) {
            val value = text.toString()
            paint.getTextBounds(value, 0, value.length, glyphBounds)
            val checkpoint = canvas.save()
            if (layout?.lineCount == 1 && !glyphBounds.isEmpty && baseline >= 0) {
                val textCentre = alignedTextCentreY(this, value, glyphBounds)
                val contentCentre = paddingTop + (height - paddingTop - paddingBottom) / 2f
                canvas.translate(0f, contentCentre - textCentre)
            }
            super.onDraw(canvas)
            canvas.restoreToCount(checkpoint)
        }
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean = false, centreGlyphs: Boolean = false) =
        (if (centreGlyphs) HeaderTitleView(this) else TextView(this)).apply {
        text = value; textSize = size.toFloat(); setTextColor(color); gravity = Gravity.CENTER_VERTICAL
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.create("sans-serif", Typeface.NORMAL)
        setLineSpacing(dp(3).toFloat(), 1f)
    }
    private fun headerIconSize(compact: Boolean) = dp(if (compact) 20 else 24)

    private fun headerButton(title: String, icon: Int, compact: Boolean, click: () -> Unit) = button(title, false, click).apply {
        alignVisibleGlyphs = false
        if (compact) textSize = 16f
        includeFontPadding = false
        setTextColor(TEXT)
        if (page == "settings") {
            settingRow = true
            // The label is static. Keep the text layout inside its measured button.
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        } else setSingleLine(true)
        gravity = Gravity.CENTER
        val iconSize = headerIconSize(compact)
        val drawable = getDrawable(icon)?.mutate()?.apply {
            setTint(TEXT)
            setBounds(0, 0, iconSize, iconSize)
        }
        setCompoundDrawablesRelative(drawable, null, null, null)
        compoundDrawablePadding = dp(8)
        doOnLayout {
            // Use the same text alignment reference as other buttons in this locale.
            if (baseline >= 0 && text.isNotEmpty()) {
                val glyphCentre = textAlignmentCentreY()
                val drawableCentre = paddingTop + (height - paddingTop - paddingBottom) / 2f
                val offset = (glyphCentre - drawableCentre).roundToInt()
                drawable?.setBounds(0, offset, iconSize, iconSize + offset)
                // Move the aligned icon/text group to the button's visual centre.
                contentOffsetY = drawableCentre - glyphCentre
                invalidate()
            }
        }
    }

    private fun layoutCornerRadius(): Float {
        val compact = isCompactLayout && (page != "settings" || !SettingsLayoutPreferences.isActive(this))
        return dp(if (compact) 44 else 52) * 20f / 56
    }

    private fun buttonShape(color: Int, stroke: Int, heightPx: Int = 0) = rounded(color, stroke).apply {
        cornerRadius = if (heightPx > 0) minOf(dp(24).toFloat(), heightPx * 20f / 56) else layoutCornerRadius()
    }

    private fun buttonFocusRing() = focusRing(
        (layoutCornerRadius() / resources.displayMetrics.density).roundToInt(),
    )

    private fun primaryFill() = if (appNight) DiConnectAccent.fill(this) else ACCENT

    private fun button(title: String, primary: Boolean, click: () -> Unit) = SettingButton(this, MUTED, ACCENT).apply {
        isAllCaps = false; textSize = 18f; setTextColor(if (primary) (if (appNight) Color.WHITE else ON_ACCENT) else TEXT)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        background = android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(RIPPLE), buttonShape(if (primary) primaryFill() else BUTTON, if (primary) ACCENT else BORDER), null)
        setPadding(dp(16), 0, dp(16), 0); minHeight = dp(56); stateListAnimator = null
        compoundDrawablePadding = dp(12)
        foreground = buttonFocusRing()
        text = title
        searchIndexSink?.add(title.substringBefore(VALUE_SEPARATOR))
        setOnClickListener { click() }
        doOnLayout {
            val shape = if (settingRow) GradientDrawable().apply {
                setColor(if (primary) primaryFill() else cockpitTone(galleryBase(), TEXT, .055f))
                cornerRadius = settingsPanelRadius()
            } else buttonShape(if (primary) primaryFill() else BUTTON, if (primary) ACCENT else BORDER, height)
            background = android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(RIPPLE), shape, null)
            foreground = focusRing((shape.cornerRadius / resources.displayMetrics.density).roundToInt())
        }
    }

    private fun iconButton(icon: Int, description: String, click: () -> Unit) = ImageButton(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(ACCENT)
        contentDescription = description
        scaleType = ImageView.ScaleType.CENTER
        setPadding(dp(12), dp(12), dp(12), dp(12))
        minimumWidth = dp(48)
        minimumHeight = dp(48)
        stateListAnimator = null
        background = android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(RIPPLE),
            buttonShape(BUTTON, BORDER),
            null,
        )
        foreground = buttonFocusRing()
        setOnClickListener { click() }
    }

    // For an action whose label happens to contain the separator, such as "Turn on … · ADB".
    private fun actionButton(title: String, primary: Boolean, click: () -> Unit) =
        button(title, primary, click).apply { action = true; text = title }

    /**
     * Text in the "Title · Value" form opens a choice, so it reads as a setting row:
     * start-aligned, muted value, chevron. Any other text stays a centred action button.
     * The plain text is unchanged, so callers and tests keep matching "Title · Value".
     */
    private class SettingButton(
        context: android.content.Context,
        private val muted: Int,
        private val accent: Int,
    ) : Button(context) {
        var action = false
        var settingRow = false
        var contentOffsetY = 0f
        var alignVisibleGlyphs = true
        private val glyphBounds = android.graphics.Rect()

        fun textAlignmentCentreY(): Float {
            return alignedTextCentreY(this, text, glyphBounds)
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            var offset = contentOffsetY
            if (alignVisibleGlyphs) {
                offset = 0f
                // Wrapped labels keep Android's multiline layout. Measure single-line labels
                // on every draw so changing a setting value also updates its visual centre.
                if (layout?.lineCount == 1 && baseline >= 0) {
                    val textCentre = textAlignmentCentreY()
                    val contentCentre = paddingTop + (height - paddingTop - paddingBottom) / 2f
                    offset = contentCentre - textCentre
                }
                // The chevron is already centred by TextView; compensate for the text shift.
                compoundDrawablesRelative.filterNotNull().forEach { drawable ->
                    val bounds = drawable.bounds
                    val top = -offset.roundToInt()
                    drawable.setBounds(bounds.left, top, bounds.right, top + bounds.height())
                }
            }
            val checkpoint = canvas.save()
            canvas.translate(0f, offset)
            super.onDraw(canvas)
            canvas.restoreToCount(checkpoint)
        }

        override fun setText(text: CharSequence?, type: BufferType?) {
            val split = if (action) -1 else text?.indexOf(VALUE_SEPARATOR) ?: -1
            if (text == null || split <= 0) {
                super.setText(text, type)
                gravity = Gravity.CENTER
                setCompoundDrawablesRelative(null, null, null, null)
                return
            }
            val styled = android.text.SpannableString(text).apply {
                setSpan(android.text.style.ForegroundColorSpan(muted), split, text.length,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            super.setText(styled, BufferType.SPANNABLE)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setCompoundDrawablesRelativeWithIntrinsicBounds(null, null,
                context.getDrawable(R.drawable.ic_dp_chevron)?.mutate()?.apply { setTint(accent) }, null)
        }
    }
    // Remote and D-pad users need to see where they are; touch mode never shows it.
    private fun focusRing(radiusDp: Int = 20) = android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
            setColor(Color.TRANSPARENT); cornerRadius = dp(radiusDp).toFloat(); setStroke(dp(3), FOCUS_RING)
        })
    }

    private fun rounded(color: Int, stroke: Int) = DiConnectStyle.glass(color, stroke, layoutCornerRadius() * 1.35f, dp(1))
    private fun matchButton(top: Int = 0, height: Int = 68) = LinearLayout.LayoutParams(-1, dp(height)).apply { topMargin = dp(top) }
    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)); tag = SPACER }

    /**
     * The one-line explanation under a choice row: same 16 dp inset as the control's text so the two
     * line up, and a bottom gap so the note does not touch the control below it.
     */
    private fun choiceNote(value: String) = label(value, 13, MUTED).apply {
        setPadding(
            dp(SETTINGS_CONTROL_INSET_DP), 0,
            dp(SETTINGS_CONTROL_INSET_DP), dp(SETTINGS_NOTE_GAP_DP),
        )
    }

    /**
     * One vertical rhythm for every card, whatever margins each control builder chose:
     * buttons are one height with one gap, a note under a button closes its group with a larger gap,
     * and the last item adds nothing to the card's own padding.
     */
    private fun normalizeSpacing(container: LinearLayout, isCard: Boolean = true) {
        if (container.orientation != LinearLayout.VERTICAL) return
        for (i in container.childCount - 1 downTo 0) {
            if (container.getChildAt(i).tag == SPACER) container.removeViewAt(i)
        }
        fun isNote(view: View?) = view is TextView && view !is Button
        fun isToggleRow(view: View?) = view is LinearLayout && view.orientation == LinearLayout.HORIZONTAL &&
            (0 until view.childCount).any { view.getChildAt(it) is Switch }
        fun isControl(view: View?) = view is Button || isToggleRow(view)
        var previous: View? = null
        var last: View? = null
        var noteFollowsButton = false
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            val next = container.getChildAt(i + 1)
            val lp = child.layoutParams as? LinearLayout.LayoutParams ?: continue
            when {
                child is Button -> {
                    if (page == "settings" && child is SettingButton) {
                        child.settingRow = true
                        child.setPaddingRelative(dp(12), dp(5), dp(12), dp(5))
                        child.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    }
                    lp.height = dp(CONTROL_HEIGHT_DP); lp.topMargin = 0
                    lp.bottomMargin = dp(if (isNote(next)) NOTE_ATTACH_GAP_DP else CONTROL_GAP_DP)
                }
                // Toggle rows carried their own vertical padding, which doubled the gap after a button.
                isToggleRow(child) -> {
                    child.setPadding(child.paddingLeft, 0, child.paddingRight, 0)
                    lp.topMargin = 0
                    lp.bottomMargin = dp(if (isNote(next)) NOTE_ATTACH_GAP_DP else CONTROL_GAP_DP)
                }
                child is TextView -> {
                    if (!isNote(previous)) noteFollowsButton = isControl(previous)
                    child.setPadding(child.paddingLeft, 0, child.paddingRight, 0)
                    lp.topMargin = 0
                    // Lines of one note stay together; the gap after the last line closes the group.
                    lp.bottomMargin = dp(when {
                        isNote(next) -> NOTE_LINE_GAP_DP
                        noteFollowsButton -> GROUP_GAP_DP
                        else -> CONTROL_GAP_DP
                    })
                }
                child is LinearLayout && child.orientation == LinearLayout.VERTICAL -> {
                    normalizeSpacing(child, isCard = false)
                    lp.topMargin = 0; lp.bottomMargin = 0
                }
                // Any other row (an icon preview, a status line) gets the same gap; the card heading keeps its padding.
                i > 0 || !isCard -> { lp.topMargin = 0; lp.bottomMargin = dp(CONTROL_GAP_DP) }
            }
            child.layoutParams = lp
            if (child.visibility != View.GONE) last = child
            previous = child
        }
        // A nested group keeps its trailing gap so it does not touch the control after it.
        if (isCard && !(last is LinearLayout && last.orientation == LinearLayout.VERTICAL)) {
            (last?.layoutParams as? LinearLayout.LayoutParams)?.let { it.bottomMargin = 0; last.layoutParams = it }
        }
    }
    // Rounded, not truncated: below 160 dpi dp(1) became 0 and every border vanished.
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private fun startAppearanceUpdates() {
        appearanceUpdatesResumed = true
        appearanceObserverRemoval?.invoke()
        appearanceObserverRemoval = AppAppearanceRuntime.observeHost {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                checkForAppearanceChange()
            } else {
                handler.post { if (appearanceUpdatesResumed) checkForAppearanceChange() }
            }
        }
        handler.removeCallbacks(appearancePoll)
        handler.post(appearancePoll)
        applyPendingAppearanceRender()
    }

    private fun checkForAppearanceChange() {
        if (refreshAppearance()) {
            requestAppearanceRender()
        }
    }

    private fun requestAppearanceRender(focusAppearanceButton: Boolean = false) {
        appearanceRenderPending = true
        appearanceButtonFocusPending = appearanceButtonFocusPending || focusAppearanceButton
        if (!appearanceUpdatesResumed || shouldDeferAppearanceRender(
                windowKeyLearning = windowLearning != null,
                serviceKeyLearning = WheelKeyService.isLearning(),
            )
        ) return
        appearanceRenderPending = false
        val restoreAppearanceButton = appearanceButtonFocusPending
        appearanceButtonFocusPending = false
        render(
            appearanceOnly = true,
            preferredFocusTag = APPEARANCE_BUTTON_TAG.takeIf { restoreAppearanceButton },
        )
    }

    private fun applyPendingAppearanceRender() {
        if (!appearanceRenderPending) return
        handler.post {
            if (appearanceRenderPending && appearanceUpdatesResumed &&
                !shouldDeferAppearanceRender(
                    windowKeyLearning = windowLearning != null,
                    serviceKeyLearning = WheelKeyService.isLearning(),
                )
            ) {
                requestAppearanceRender()
            }
        }
    }

    private fun refreshAppearance(): Boolean {
        val resolved = resolveAppNightNow()
        val chosen = DiConnectAccent.palette(this, resolved)
        if (resolved == appNight && palette === chosen) return false
        appNight = resolved
        palette = chosen
        return true
    }

    // The system draws the next launch's starting window before any app code runs. API 33 is the first
    // release that lets the app choose it; older head units keep the dark frame. Auto stays dark: the time
    // of the next launch is unknown, and a dark frame in daylight is safer than a bright frame at night.
    private fun rememberLaunchAppearance() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val light = AirPlayPersistence.loadAppAppearance(this) == AppAppearance.LIGHT
        splashScreen.setSplashScreenTheme(if (light) R.style.Theme_Xcertplay_Light else R.style.Theme_Xcertplay)
    }

    private fun applyWindowAppearance() {
        window.setBackgroundDrawable(ColorDrawable(palette.background))
        window.statusBarColor = palette.systemBar
        window.navigationBarColor = palette.systemBar
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = palette.systemBarIconsAreDark
            isAppearanceLightNavigationBars = palette.systemBarIconsAreDark
        }
        applyFullscreenMode()
    }

    private val BG get() = palette.background
    private val SURFACE get() = palette.surface
    private val BUTTON get() = palette.button
    private val BORDER get() = palette.outline
    private val ACCENT get() = palette.accent
    private val ON_ACCENT get() = palette.onAccent
    private val RAIL_SELECTED get() = palette.railSelected
    private val RAIL_SELECTED_BORDER get() = palette.railSelectedOutline
    private val TEXT get() = palette.primaryText
    private val MUTED get() = palette.secondaryText
    private val WARNING get() = palette.warning
    private val READY get() = palette.success
    private val RIPPLE get() = palette.ripple
    private val FOCUS_RING get() = palette.focusRing

    companion object {
        private fun alignedTextCentreY(
            view: TextView,
            text: CharSequence,
            bounds: android.graphics.Rect,
            drawingBaseline: Int = view.baseline,
        ): Float {
            if (usesChineseGlyphAlignment(view.resources.configuration.locales[0].language, text)) {
                val value = text.toString()
                view.paint.getTextBounds(value, 0, value.length, bounds)
                return drawingBaseline + (bounds.top + bounds.bottom) / 2f
            }
            // Keep the baseline stable when labels contain descenders or accents.
            val metrics = view.paint.fontMetrics
            return drawingBaseline + (metrics.ascent + metrics.descent) / 2f
        }

        private fun usesChineseGlyphAlignment(language: String, text: CharSequence): Boolean {
            return language == "zh" && text.isNotBlank() &&
                text.none { it in 'A'..'Z' || it in 'a'..'z' }
        }

        internal fun isLauncherIntent(intent: Intent): Boolean =
            intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER) &&
                !intent.hasExtra("page")

        private const val BYD_VEHICLE_TAG = "DiPlay-BYD13"
        private const val VEHICLE_VALIDATION_RETRY_MILLIS = 500L

        // BYD's settings app answers sixty standard android.settings actions with an activity in its
        // "unsupport" package instead of a real screen. It does nothing but report string/unsupport_tips
        // ("the multimedia system does not support this operation"), and startActivity reports success
        // when it reaches it, so reaching it cannot be told apart from a real screen by catching a throw.
        private const val BYD_SETTINGS_PACKAGE = "com.byd.vehiclesettings"
        private const val BYD_SETTINGS_TAG = "DiPlay-Settings"

        // BYD's own screens. An explicit component skips intent-filter matching, so the decoy cannot
        // answer one. Source: docs/BYD_SETTINGS_ENTRY_POINTS.md.
        private val BYD_BLUETOOTH_MANAGER =
            ComponentName("com.byd.btsetting", "com.byd.btsetting.BluetoothManagerDialog")
        private val BYD_HOTSPOT =
            ComponentName(BYD_SETTINGS_PACKAGE, "$BYD_SETTINGS_PACKAGE.system.mvp.view.link.hotspot.PerHospotActivity")

        private const val ADB_KEY_SAVE_WAIT_MILLIS = 500L
        private const val APPEARANCE_POLL_MILLIS = 2_000L
        private const val APPEARANCE_BUTTON_TAG = "app_appearance_button"
        private const val SETTINGS_SEARCH_BUTTON_TAG = "settings_search_button"
        private const val SETTINGS_HEADER_COMPACT_GAP_DP = 8
        private const val SETTINGS_HEADER_GAP_DP = 12
        private const val SETTINGS_SEARCH_RESULTS_GAP_DP = 6
        private const val SETTINGS_SEARCH_RESULTS_SHORT_HEIGHT_DP = 200
        private const val SETTINGS_SEARCH_RESULTS_HEIGHT_DP = 380
        private const val VALUE_SEPARATOR = " · "
        private const val SEARCH_HIGHLIGHT_MILLIS = 900L
        private const val SPACER = "spacer"
        private const val CONTROL_HEIGHT_DP = 60
        private const val CONTROL_GAP_DP = 12
        private const val GROUP_GAP_DP = 20
        private const val NOTE_LINE_GAP_DP = 4
        private const val NOTE_ATTACH_GAP_DP = 6
        private const val SETTINGS_BLOCK_GAP_DP = 16
        /** The inset a control uses for its text, so a note below it lines up instead of starting at 0. */
        private const val SETTINGS_CONTROL_INSET_DP = 16
        /** Gap under an explanatory note, so it never touches the next control. */
        private const val SETTINGS_NOTE_GAP_DP = 12
    }
}
