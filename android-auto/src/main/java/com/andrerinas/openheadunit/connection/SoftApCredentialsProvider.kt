package com.andrerinas.openheadunit.connection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.aap.ApInterfaceCandidate
import com.andrerinas.openheadunit.aap.SoftApBssidPolicy
import com.andrerinas.openheadunit.aap.NativeCredentialsPolicy
import com.andrerinas.openheadunit.aap.SoftApCredentials
import com.andrerinas.openheadunit.aap.SoftApCredentialsAttempt
import com.andrerinas.openheadunit.aap.SoftApCredentialsPolicy
import com.andrerinas.openheadunit.aap.SoftApNetworkPolicy
import com.andrerinas.openheadunit.aap.SoftApState
import com.andrerinas.openheadunit.utils.AppLog
import com.andrerinas.openheadunit.utils.HotspotConfigReader
import com.andrerinas.openheadunit.utils.HotspotManager
import com.andrerinas.openheadunit.utils.InterfaceMacReader
import com.andrerinas.openheadunit.utils.NetworkAddresses
import com.andrerinas.openheadunit.utils.Settings
import com.andrerinas.openheadunit.utils.SoftApStateReader
import com.andrerinas.openheadunit.utils.ToastUtils
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Supplies the Native AA handshake with the credentials of *this head unit's own access point*,
 * as an alternative to [WifiDirectManager]'s P2P group.
 *
 * A teardown of the OEM ZLink app showed it doing wireless Android Auto over an ordinary WPA2 soft
 * AP — same Bluetooth handshake, same UUID, no WiFi Direct — so the phone accepts a plain access
 * point, and that route sidesteps the P2P failure modes behind most Native AA reports: group
 * churn, the self-wake loop, phones stuck on "Obtaining IP address".
 *
 * It does not copy ZLink's way of *starting* the AP; that needs TETHER_PRIVILEGED and root
 * daemons. Reading a hotspot the user configured is the load-bearing path, switching one on is
 * best effort. Same contract as [WifiDirectManager] so a launcher can treat both transports alike.
 */
class SoftApCredentialsProvider internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: Settings,
    private val io: CoroutineDispatcher,
    private val now: () -> Long,
    private val enable: () -> Boolean,
    private val findAp: SoftApCredentialsProvider.() -> ChosenInterface?
) {
    constructor(context: Context, scope: CoroutineScope, settings: Settings) : this(
        context, scope, settings, Dispatchers.IO, System::currentTimeMillis,
        { HotspotManager.setHotspotEnabled(context, true) }, { pickApInterface() }
    )

    companion object {
        /** Tethering that is not the car hotspot: USB, Bluetooth PAN and Ethernet sharing. */
        private val TETHER_NOT_WIFI = listOf("rndis", "usb", "ncm", "bt-pan", "bnep")
        /** How often to look for the access point while waiting for it to come up. */
        private const val POLL_INTERVAL_MS = 1_000L

        /** How long to keep looking before giving up and saying so. */
        private const val RESOLVE_BUDGET_MS = 30_000L

        /** How long to wait for a user-configured AP before trying to switch one on ourselves. */
        private const val AUTO_ENABLE_AFTER_MS = 5_000L

        /** Not in any public SDK constant: the soft AP state broadcast and its disabled state. */
        private const val WIFI_AP_STATE_CHANGED = "android.net.wifi.WIFI_AP_STATE_CHANGED"
        private const val EXTRA_WIFI_AP_STATE = "wifi_state"
        private const val WIFI_AP_STATE_DISABLED = 11
        private const val WIFI_AP_STATE_ENABLED = 13
    }

    private var onCredentialsReady: ((ssid: String, psk: String, ip: String, bssid: String) -> Unit)? = null
    private var onInvalidated: (() -> Unit)? = null

    private var resolveJob: Job? = null
    /** Fences blocking interface/MAC reads from a resolver superseded by refresh or stop. */
    private var resolveGeneration = 0L
    // A refresh replaces the resolver but keeps this receiver and its one-shot budgets.
    @Volatile private var active: Lifetime? = null
    private val isRunning get() = active != null

    /** So the once-per-second poll reports "nothing here" once, not thirty times. */
    @Volatile private var reportedNoInterface = false
    @Volatile private var reportedMissingOverride = false
    @Volatile private var reportedDualBand = false

    /**
     * When [start] was called, so the budget below measures the run rather than one look.
     *
     * [beginResolve] used to stamp its own deadline, and [refresh] restarts it — which the handshake
     * calls every ~10 s while it waits. A budget of 30 s restarted every 10 s never expires, so the
     * line that tells the user no access point could be found was unreachable in exactly the case it
     * was written for. Measured: an access point down for 3.5 minutes, the resolve polling the whole
     * time, and nothing said.
     */
    @Volatile private var runStartedAt = 0L

    /** So that budget is reported once per run, not once per [refresh]. */
    @Volatile private var reportedBudgetExhausted = false

    /**
     * Same idea for the unreadable-configuration dead end, but latched for the whole run rather
     * than per resolve: the handshake calls [refresh] every time it has been waiting too long, and
     * the phone redials every few seconds, so this would otherwise be said once per attempt for as
     * long as the user keeps trying. It is one instruction and it does not change.
     */
    @Volatile private var reportedConfigUnreadable = false

    private inner class Lifetime : BroadcastReceiver() {
        var registered = false
        @Volatile var triedAutoEnable = false
        var autoEnabled = false
        var retry: Job? = null

        override fun onReceive(context: Context, intent: Intent) {
            val state = intent.getIntExtra(EXTRA_WIFI_AP_STATE, -1)
            if (state != WIFI_AP_STATE_ENABLED && state != WIFI_AP_STATE_DISABLED) return
            onApState(this, state)?.start()
        }
    }

    @Synchronized
    private fun onApState(owner: Lifetime, state: Int): Job? {
        if (active !== owner) return null
        val disabled = state == WIFI_AP_STATE_DISABLED
        if (disabled) AppLog.w("SoftApCredentials: The hotspot went down — the credentials the phone was given are no longer valid.")
        else AppLog.i("SoftApCredentials: The hotspot came up — resolving its current interface and credentials.")
        refresh()
        if (active !== owner || !disabled || !owner.autoEnabled) return null
        owner.autoEnabled = false
        // Publish the cancellable job before starting it outside the receiver's critical section.
        return scope.launch(io + CoroutineName("SoftApCredentials-Reenable"), start = CoroutineStart.LAZY) {
            // Check consent after waiting for admission, outside the provider monitor.
            if (!synchronized(this@SoftApCredentialsProvider) { active === owner && isActive }) return@launch
            if (!settings.autoEnableHotspot || active !== owner || !isActive) return@launch
            AppLog.i("SoftApCredentials: Re-enabling the hotspot we started, once.")
            enable()
            synchronized(this@SoftApCredentialsProvider) {
                if (active === owner && isActive) refresh()
            }
        }.also { owner.retry = it }
    }

    fun setCredentialsListener(callback: (String, String, String, String) -> Unit) {
        this.onCredentialsReady = callback
    }

    fun setInvalidatedListener(callback: () -> Unit) {
        this.onInvalidated = callback
    }

    @Synchronized
    fun start() {
        if (isRunning) {
            refresh()
            return
        }
        val owner = Lifetime()
        active = owner
        runStartedAt = now()
        reportedConfigUnreadable = false
        reportedBudgetExhausted = false
        try {
            // A system broadcast, so EXPORTED: NOT_EXPORTED silently never fires on API 34+.
            ContextCompat.registerReceiver(
                context, owner, IntentFilter(WIFI_AP_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
            owner.registered = true
        } catch (e: Exception) {
            AppLog.w("SoftApCredentials: Could not watch the hotspot state: ${e.message}")
        }
        beginResolve()
    }

    /** Look again, from the top. Called when the handshake has been waiting too long. */
    @Synchronized
    fun refresh() {
        if (!isRunning) return
        beginResolve()
    }

    @Synchronized
    fun stop() {
        val owner = active ?: return
        active = null
        owner.retry?.cancel()
        resolveGeneration++
        resolveJob?.cancel()
        resolveJob = null
        reportedConfigUnreadable = false
        reportedBudgetExhausted = false
        if (owner.registered) {
            try { context.unregisterReceiver(owner) } catch (e: Exception) {}
        }
    }

    /**
     * The one failure on this route the user can actually fix, so it is worth interrupting them
     * for: without it the whole symptom is a phone that connects over Bluetooth and then does
     * nothing, with the reason only in a log they have no reason to read.
     *
     * Forced past the toast preference, because a silent dead end is worse than an unwanted toast.
     * Posted to the main thread rather than switched to it with withContext: the resolve loop is
     * cancelled by [refresh] and by [stop], and a suspending hop would let that cancellation
     * swallow the message after the once-per-run latch had already been set.
     */
    private fun showConfigUnreadableToast() {
        Handler(Looper.getMainLooper()).post {
            ToastUtils.showToast(
                context,
                R.string.aa_hotspot_config_unreadable_toast,
                Toast.LENGTH_LONG,
                force = true
            )
        }
    }

    private fun beginResolve() {
        val owner = active ?: return
        val generation = ++resolveGeneration
        resolveJob?.cancel()
        // Re-resolving is also invalidation: retrying must wait for the new AP, rather than
        // sending the cached eth0 details again while this job looks for ap0.
        onInvalidated?.invoke()
        reportedNoInterface = false
        reportedMissingOverride = false
        reportedDualBand = false
        resolveJob = scope.launch(io + CoroutineName("SoftApCredentials-Resolve")) {
            val deadline = now() + RESOLVE_BUDGET_MS

            while (isActive && isRunning && now() < deadline) {
                val chosen = findAp()
                currentCoroutineContext().ensureActive()
                val apName = chosen?.iface?.name ?: "the access point"
                when (if (chosen == null) SoftApCredentialsAttempt.NO_AP_YET else publish(chosen, generation)) {
                    SoftApCredentialsAttempt.PUBLISHED -> return@launch

                    SoftApCredentialsAttempt.CONFIG_UNREADABLE -> {
                        // Waiting cannot help and the budget would be spent in silence, so stop and
                        // say the one thing that does. Observed on a unit whose hotspot was up and
                        // found the whole time: the resolve loop read "could not read its name" as
                        // "there is no hotspot", switched on an access point that was already on,
                        // and repeated the same line once a second until it gave up.
                        if (!reportedConfigUnreadable) {
                            reportedConfigUnreadable = true
                            AppLog.e(
                                "SoftApCredentials: The access point on $apName is up, but this " +
                                    "device will not let apps read its name, so there is nothing to hand the " +
                                    "phone. Waiting will not change that. Set 'Hotspot name (manual)' and " +
                                    "'Hotspot password (manual)' in Settings to this device's own hotspot name " +
                                    "and password, then connect again."
                            )
                            showConfigUnreadableToast()
                        }
                        invalidateIfCurrent(generation)
                        return@launch
                    }

                    SoftApCredentialsAttempt.NO_AP_YET -> {
                        // Nothing on air yet, which is exactly what auto-enable is for. Reached only
                        // here, so an access point that is up but unreadable never triggers it.
                        val waited = now() - runStartedAt
                        reportBudgetExhaustedOnce(waited)
                        if (!owner.triedAutoEnable && waited >= AUTO_ENABLE_AFTER_MS && settings.autoEnableHotspot) {
                            val admitted = synchronized(this@SoftApCredentialsProvider) {
                                if (active !== owner || generation != resolveGeneration ||
                                    !isActive || owner.triedAutoEnable) false
                                else {
                                    owner.triedAutoEnable = true
                                    true
                                }
                            }
                            // Consent may change while waiting for the monitor. Never hold it
                            // over preference or radio IO. An admitted call cannot be revoked.
                            if (admitted && settings.autoEnableHotspot && active === owner && scope.isActive) {
                                AppLog.i("SoftApCredentials: No access point after ${waited / 1000}s — trying to switch this device's hotspot on.")
                                val enabled = enable()
                                // An ordinary refresh cancels this resolver, not the admitted
                                // start. Only the same live provider run may inherit its result.
                                synchronized(this@SoftApCredentialsProvider) {
                                    if (active === owner && scope.isActive) owner.autoEnabled = enabled
                                }
                            }
                        }
                    }
                }
                delay(POLL_INTERVAL_MS)
            }

            if (isActive && isRunning) {
                reportBudgetExhaustedOnce(now() - runStartedAt, force = true)
                invalidateIfCurrent(generation)
            }
        }
    }

    @Synchronized
    private fun invalidateIfCurrent(generation: Long) {
        if (isRunning && generation == resolveGeneration) onInvalidated?.invoke()
    }

    /**
     * Says once per run that this has been going on too long to be a hotspot still coming up.
     *
     * Reported rather than acted on: the polling continues, because the user switching the hotspot
     * on by hand is a real recovery and the only one left on a device where auto-enable cannot. What
     * this replaces is silence — the old message was tied to a deadline [beginResolve] restamped on
     * every [refresh], so on the path that needed it most it never printed at all.
     */
    private fun reportBudgetExhaustedOnce(waited: Long, force: Boolean = false) {
        if (reportedBudgetExhausted || (!force && waited < RESOLVE_BUDGET_MS)) return
        reportedBudgetExhausted = true
        AppLog.e(
            "SoftApCredentials: No usable access point after ${waited / 1000}s. " +
                "Turn this device's hotspot on before connecting — 5 GHz is strongly " +
                "recommended, Android Auto video is poor over 2.4 GHz — or switch the " +
                "Android Auto network transport back to WiFi Direct."
        )
    }

    /** The interface we settled on, and whether the user named it rather than us guessing. */
    internal data class ChosenInterface(val iface: ApInterfaceCandidate, val namedByUser: Boolean)

    /**
     * The interface our access point is running on, if it is up.
     *
     * Every reference implementation of this protocol — aa-proxy-rs, the Raspberry Pi dongles, the
     * OEM ZLink app — either creates the access point itself or reads the interface name from
     * configuration; none of them infer it. We are the only one reading an access point we did not
     * create, on hardware we do not control, which is why [Settings.hotspotInterface] comes first
     * and the heuristic is the fallback.
     */
    private fun pickApInterface(): ChosenInterface? {
        val candidates = try {
            NetworkInterface.getNetworkInterfaces().toList().map { nif ->
                ApInterfaceCandidate(
                    name = nif.name,
                    isLoopback = try { nif.isLoopback } catch (e: Exception) { false },
                    isUp = try { nif.isUp } catch (e: Exception) { false },
                    siteLocalIpv4 = nif.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .firstOrNull { it.isSiteLocalAddress }
                        ?.hostAddress
                )
            }
        } catch (e: Exception) {
            AppLog.w("SoftApCredentials: Could not enumerate network interfaces: ${e.message}")
            return null
        }

        val named = settings.hotspotInterface.trim()
        if (named.isNotEmpty()) {
            val match = candidates.firstOrNull { it.name.equals(named, ignoreCase = true) }
            if (match != null) {
                val picked = SoftApNetworkPolicy.pickApInterface(candidates, namedInterface = named)
                if (picked == null) {
                    AppLog.w("SoftApCredentials: Waiting for interface '$named' to be up with a private IPv4 address.")
                    return null
                }
                AppLog.i("SoftApCredentials: Using '${picked.name}' (${picked.siteLocalIpv4}) as named in settings.")
                return ChosenInterface(picked, namedByUser = true)
            }
            // A name that does not exist at all is a stale setting (wifi_br0 after the band changed),
            // not a hotspot that is still starting. Waiting for it can never succeed.
            if (!reportedMissingOverride) {
                reportedMissingOverride = true
                AppLog.w("SoftApCredentials: Hotspot network interface '$named' does not exist on this device " +
                    "(present: ${candidates.joinToString { it.name }}). Ignoring it and finding the hotspot automatically.")
                showToastOnce("Hotspot network interface '$named' not found - finding the car hotspot automatically. " +
                    "Clear it in Android Auto settings.")
            }
        }

        tetheredAccessPoint(candidates)?.let { tethered ->
            warnIfDualBand(tethered.name)
            AppLog.i("SoftApCredentials: Using '${tethered.name}' (${tethered.siteLocalIpv4}), the interface Android reports as tethering.")
            return ChosenInterface(tethered, namedByUser = false)
        }

        val stationIpv4 = NetworkAddresses.stationIpv4(context)
        val eligible = SoftApNetworkPolicy.eligible(candidates, stationIpv4)
        val picked = SoftApNetworkPolicy.pickApInterface(candidates, stationIpv4) ?: run {
            // Rejecting everything is the correct answer when no hotspot is up, but saying nothing
            // for the whole 30s budget reads as a hang. Name what was there so the reader can pick
            // one for the override if the access point is on an interface we did not recognise.
            if (!reportedNoInterface) {
                reportedNoInterface = true
                AppLog.i(
                    "SoftApCredentials: No interface looks like an access point; waiting for one. " +
                        "Present: " + candidates.filter { it.isUp && !it.isLoopback }
                        .joinToString { "${it.name} (${it.siteLocalIpv4 ?: "no private address"})" }
                )
            }
            return null
        }
        if (eligible.size > 1) {
            // More than one survivor means the name decided it, which is a guess. Nothing else
            // reports having guessed, and picking wrong hands the phone an unreachable address.
            AppLog.w(
                "SoftApCredentials: More than one interface could be the access point — " +
                    eligible.joinToString { "${it.name} (${it.siteLocalIpv4})" } +
                    " — choosing ${picked.name} by name. Set the hotspot interface by hand if that is wrong."
            )
        }
        return ChosenInterface(picked, namedByUser = false)
    }

    /**
     * The access point Android itself reports as tethering, read from the sticky tether broadcast
     * (the same evidence the CarPlay side uses). Name heuristics cannot see a bridge like wifi_br0.
     */
    private fun tetheredAccessPoint(candidates: List<ApInterfaceCandidate>): ApInterfaceCandidate? {
        val tethered = try {
            context.registerReceiver(null, IntentFilter("android.net.conn.TETHER_STATE_CHANGED"))
                ?.getStringArrayListExtra("tetherArray").orEmpty()
        } catch (e: Exception) {
            emptyList<String>()
        }
        return tethered.asSequence()
            .filterNot { name -> TETHER_NOT_WIFI.any { name.startsWith(it) } }
            .mapNotNull { name -> candidates.firstOrNull { it.name == name } }
            .firstOrNull { it.isUp && !it.isLoopback && it.siteLocalIpv4 != null }
    }

    /**
     * A bridge over two or more radios is the car's "Both" band setting: one SSID per band behind
     * one address. The phone is told one name and one radio address and does not join reliably,
     * so ask for a single band instead of failing silently.
     */
    private fun warnIfDualBand(name: String) {
        if (reportedDualBand) return
        val radios = try {
            val bridge = java.io.File("/sys/class/net/$name/brif")
            if (!bridge.isDirectory) return
            bridge.list().orEmpty().count { member ->
                java.io.File("/sys/class/net/$member/wireless").exists() || member.startsWith("wlan")
            }
        } catch (e: Exception) {
            return
        }
        if (radios < 2) return
        reportedDualBand = true
        AppLog.w("SoftApCredentials: '$name' bridges $radios radios - the car hotspot band is set to Both. " +
            "Android Auto needs one band: set AP Band to 2.4 GHz or 5 GHz in the car's hotspot settings.")
        showToastOnce("Car hotspot is on both bands. Set AP Band to 2.4 GHz or 5 GHz in the car's hotspot settings for Android Auto.")
    }

    private fun showToastOnce(message: String) {
        Handler(Looper.getMainLooper()).post {
            ToastUtils.showToast(context, message, Toast.LENGTH_LONG, force = true)
        }
    }

    /** Resolves the rest of the credentials for [iface] and hands them over. */
    private suspend fun publish(chosen: ChosenInterface, generation: Long): SoftApCredentialsAttempt {
        val iface = chosen.iface
        val ip = iface.siteLocalIpv4 ?: return SoftApCredentialsAttempt.NO_AP_YET

        // User's override first, then the system's own configuration: getSoftApConfiguration() is
        // reflection over a non-public API and can simply refuse on a locked-down device. What the
        // two of them add up to is SoftApCredentialsPolicy's question, not this method's — the
        // device it matters on is not one we can test against, so the rule lives where a test can
        // reach it.
        val manualSsid = settings.hotspotSsid
        val systemConfig = if (manualSsid.isEmpty()) {
            HotspotConfigReader.getSystemHotspotConfig(context)?.let { SoftApCredentials(it.first, it.second) }
        } else null

        val attempt = SoftApCredentialsPolicy.decide(manualSsid, settings.hotspotPassword, systemConfig, ip)
        if (attempt != SoftApCredentialsAttempt.PUBLISHED) return attempt
        val (ssid, psk) = SoftApCredentialsPolicy.resolve(manualSsid, settings.hotspotPassword, systemConfig)

        if (psk.isEmpty()) {
            AppLog.w("SoftApCredentials: No passphrase for '$ssid'. An open network will be refused by the phone; set one by hand if this fails.")
        }

        val apState = SoftApStateReader.read(context)
        if (!NativeCredentialsPolicy.shouldPublishCredentials(apState, chosen.namedByUser)) {
            AppLog.w(
                "SoftApCredentials: the system reports no access point running, so ${iface.name} " +
                    "($ip) is some other network — a modem bridge or a wired link will look just " +
                    "like this. Not handing the phone a network that is not on air. Switch the " +
                    "hotspot on, or name the interface by hand if you know it is up."
            )
            return SoftApCredentialsAttempt.NO_AP_YET
        }
        if (apState == SoftApState.UNKNOWN) {
            AppLog.i("SoftApCredentials: This device does not let apps read the hotspot state; proceeding without confirming the access point is up.")
        }

        val bssid = SoftApBssidPolicy.choose(
            staticOverride = settings.staticBSSID,
            shellMac = InterfaceMacReader.read(iface.name),
            hardwareAddress = hardwareAddressOf(iface.name),
            // BYD masks MAC APIs but exposes the AP's MAC-derived IPv6 link-local address.
            // Read only the already selected AP; never substitute the Wi-Fi client or P2P MAC.
            ipv6DerivedMac = P2pInterfaceBssid.read(iface.name)
        )
        AppLog.i("SoftApCredentials: AP address resolution ${if (bssid.isEmpty()) "unavailable" else "ready"} on ${iface.name}")
        if (bssid.isEmpty()) {
            // Not fatal on this route — see NativeCredentialsPolicy. The handshake decides.
            AppLog.w("SoftApCredentials: Could not resolve a real BSSID for ${iface.name}; the credentials will go out without one.")
        }

        currentCoroutineContext().ensureActive()
        return synchronized(this) {
            if (!isRunning || generation != resolveGeneration) {
                SoftApCredentialsAttempt.NO_AP_YET
            } else {
                AppLog.i("SoftApCredentials: SUCCESS - Providing credentials from ${iface.name}: SSID=$ssid, IP=$ip, BSSID=${bssid.ifEmpty { "<none>" }}")
                onCredentialsReady?.invoke(ssid, psk, ip, bssid)
                SoftApCredentialsAttempt.PUBLISHED
            }
        }
    }

    private fun hardwareAddressOf(name: String): String? = try {
        NetworkInterface.getByName(name)?.hardwareAddress
            ?.joinToString(":") { String.format("%02x", it) }
    } catch (e: Exception) {
        null
    }
}
