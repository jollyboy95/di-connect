package com.shilapi.xcertplay

import android.content.Context
import android.util.Log
import com.shilapi.xcertplay.adb.AdbKeys
import com.shilapi.xcertplay.adb.LocalAdb
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Reads the H7 hotspot band in the background and reports it in diagnostics. */
internal object HotspotBandGuard {
    private const val TAG = "DiConnect-Hotspot"
    private const val PREFS = "di_connect_hotspot"
    private const val KEY_ENABLED = "keep_5ghz"
    private const val DIRECT_RADIO = "DICONNECT_AP_DIRECT"
    private const val BRIDGE_LIST_OK = "DICONNECT_AP_BRIDGE_OK"

    @Volatile private var last: String? = null
    @Volatile private var latestObservation: Observation? = null
    @Volatile private var checkedThisRun = false

    fun enabled(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, on).apply()
    }

    fun report(): String = "Hotspot band guard: ${last ?: "not run"}"

    /** In-memory snapshot of the last completed existing check, not a current radio query. */
    fun cachedObservation(): Observation? = latestObservation

    enum class Outcome { READ, AMBIGUOUS, ADB_UNAVAILABLE, ERROR }
    enum class Band(val title: String) {
        AUTO("Auto"), TWO_GHZ("2.4 GHz"), FIVE_OR_BOTH("5 GHz or Both"),
        UNREPORTED("unreported"), UNRECOGNISED("unrecognised")
    }

    enum class Topology(val title: String) {
        DIRECT("direct radio observed"), BRIDGED("bridge observed"), UNKNOWN("unreported")
    }
    enum class FiveGhz(val title: String) {
        CONFIRMED("5 GHz only confirmed at check"),
        NOT_ONLY("5 GHz only not observed at check"),
        UNKNOWN("5 GHz only could not be confirmed")
    }

    /** Fixed enums plus band/frequency/time only. No raw shell text, interface names or device IDs. */
    data class Observation(
        val completedUtcMillis: Long, val outcome: Outcome,
        val band: Band = Band.UNREPORTED, val frequencyMhz: Int? = null,
        val topology: Topology = Topology.UNKNOWN, val fiveGhz: FiveGhz = FiveGhz.UNKNOWN
    ) {
        fun report(): String {
            val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val detail = when (outcome) {
                Outcome.ADB_UNAVAILABLE -> "Local ADB unavailable; no band evidence from this check."
                Outcome.ERROR -> "Band check unsuccessful; no band evidence from this check."
                Outcome.AMBIGUOUS -> "Multiple access-point fields were returned; no single-radio band evidence from this check."
                Outcome.READ -> "Configured band: ${band.title}; observed frequency: " +
                    (frequencyMhz?.let { "$it MHz" } ?: "unreported") +
                    "; radio topology: ${topology.title}; ${fiveGhz.title}."
            }
            return "Completed ${format.format(Date(completedUtcMillis))} UTC — $detail"
        }
    }

    internal fun observation(state: ApState, completedUtcMillis: Long): Observation {
        if (state.ambiguous) return Observation(completedUtcMillis, Outcome.AMBIGUOUS)
        val knownBand = when (state.band) {
            -1 -> Band.AUTO
            0 -> Band.TWO_GHZ
            1 -> Band.FIVE_OR_BOTH
            null -> Band.UNREPORTED
            else -> Band.UNRECOGNISED
        }
        val topology = when {
            (state.bridgedRadios ?: 0) > 0 -> Topology.BRIDGED
            state.bridgedRadios == 0 && state.iface?.startsWith("wlan") == true -> Topology.DIRECT
            else -> Topology.UNKNOWN
        }
        val assessment = when {
            state.fiveGhzOnly -> FiveGhz.CONFIRMED
            (state.bridgedRadios ?: 0) >= 2 ||
                (state.channel != null && (state.frequency ?: 0) in 2412..2484) -> FiveGhz.NOT_ONLY
            else -> FiveGhz.UNKNOWN
        }
        return Observation(completedUtcMillis, Outcome.READ, knownBand,
            state.frequency?.takeIf { it > 0 }, topology, assessment)
    }

    /**
     * The hotspot as the shell sees it: saved band (-1 any, 0 2.4 GHz, 1 5 GHz or Both on this car),
     * running frequency, AP interface, and how many radios that interface bridges (null: not read).
     */
    internal data class ApState(val band: Int?, val frequency: Int?, val iface: String?, val bridgedRadios: Int? = null,
                                val ambiguous: Boolean = false) {
        val channel: Int? get() = frequency?.let { channelOf(it) }
        private val onFiveGhz: Boolean get() = (frequency ?: 0) in 5160..5885 && channel != null
        /** Auto and unreadable topology are not evidence that only the 5 GHz radio is enabled. */
        val fiveGhzOnly: Boolean get() = !ambiguous && band == 1 && onFiveGhz &&
            iface?.startsWith("wlan") == true && bridgedRadios == 0

        fun diagnostic() = when {
            ambiguous -> "5 GHz only could not be confirmed: multiple access-point fields"
            fiveGhzOnly -> "5 GHz only"
            (bridgedRadios ?: 0) >= 2 || (channel != null && (frequency ?: 0) in 2412..2484) ->
                "not running on 5 GHz only"
            else -> "5 GHz only could not be confirmed"
        } + " (${describe()})"

        fun describe() = "configured band ${when (band) {
            1 -> "5 GHz or Both"; 0 -> "2.4 GHz"; -1 -> "Auto"; null -> "unreported"; else -> "unrecognised"
        }}, " + (frequency?.let {
            "observed $it MHz${channel?.let { c -> ", channel $c" } ?: ""}"
        } ?: "running frequency unreported") +
            (iface?.let { " on $it" } ?: "") +
            (bridgedRadios?.takeIf { it >= 2 }?.let { " bridging $it radios (Both)" } ?: "")
    }

    // The filtered shell output loses AP record boundaries. Never pair first matches
    // across multiple records; even repeated identical fields can refer to different APs.
    internal fun parseAp(dump: String): ApState {
        // Count labels, including malformed or empty values, before interpreting them.
        if (listOf("mApConfig.apBand:", "mReportedFrequency:", "mApInterfaceName:").any { label ->
                Regex(Regex.escape(label)).findAll(dump).take(2).count() > 1
            }) return ApState(null, null, null, ambiguous = true)
        return ApState(
            Regex("""mApConfig\.apBand:\s*(-?\d+)""").find(dump)?.groupValues?.get(1)?.toIntOrNull(),
            Regex("""mReportedFrequency:\s*(\d+)""").find(dump)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 },
            Regex("""mApInterfaceName:\s*([A-Za-z0-9_.-]+)""").find(dump)?.groupValues?.get(1),
        )
    }

    /** Members of `/sys/class/net/<iface>/brif` that are radios; 0 when the interface is not a bridge. */
    internal fun bridgedRadios(brifListing: String): Int =
        brifListing.split(Regex("\\s+")).count { it.startsWith("wlan") }

    /** Empty shell text may also mean access failed; require explicit positive evidence. */
    internal fun parseRadioTopology(result: String?): Int? {
        val lines = result?.lineSequence()?.map(String::trim)?.filter(String::isNotEmpty)?.toList()
            ?: return null
        if (lines == listOf(DIRECT_RADIO)) return 0
        if (lines.lastOrNull() != BRIDGE_LIST_OK) return null
        val members = lines.dropLast(1)
        if (members.any { safeIface(it) == null }) return null
        return bridgedRadios(members.joinToString("\n")).takeIf { it > 0 }
    }

    internal fun safeIface(name: String?) = name?.takeIf { Regex("[A-Za-z0-9_.-]{1,15}").matches(it) }

    internal fun channelOf(mhz: Int): Int? = when (mhz) {
        2484 -> 14
        in 2412..2472 -> (mhz - 2407).takeIf { it % 5 == 0 }?.div(5)
        in 5160..5885 -> (mhz - 5000).takeIf { it % 5 == 0 }?.div(5)
        else -> null
    }

    @Volatile private var needsHelp = false

    fun needsHelp(): Boolean = needsHelp

    /** Once per app start when switched on, off the main thread. */
    fun checkOnStart(context: Context) {
        if (checkedThisRun || !enabled(context)) return
        checkedThisRun = true
        val app = context.applicationContext
        // Straight after the head unit boots, adbd is often not listening yet, and the car has
        // usually put the band back to Both at that same boot. Keep trying until ADB answers.
        Thread({
            val deadline = System.currentTimeMillis() + 5 * 60_000L
            var result = checkBand(app)
            var tries = 1
            while (result.contains("Local ADB not available") && System.currentTimeMillis() < deadline) {
                runCatching { Thread.sleep(if (tries < 6) 10_000L else 30_000L) }
                tries++
                result = checkBand(app)
            }
            if (tries > 1) last = "$last (attempt $tries)"
        }, "hotspot-band-guard").start()
    }

    /** Blocking. Returns what happened, in one line. */
    fun checkBand(context: Context): String {
        var observed: ApState? = null
        var outcome = Outcome.ERROR
        val result = runCatching {
            LocalAdb(AdbKeys.load(context)).use { adb ->
                val access = adb.connect(mayAsk = false)
                if (access != LocalAdb.Access.READY) {
                    needsHelp = true
                    outcome = Outcome.ADB_UNAVAILABLE
                    return@use "Local ADB not available ($access)"
                }
                fun sh(command: String) = adb.shell(command, 10_000)
                val read = parseAp(sh("dumpsys wifi | grep -E 'mApConfig.apBand|mReportedFrequency|mApInterfaceName'").orEmpty())
                val radios = safeIface(read.iface)?.let { iface ->
                    val net = "/sys/class/net/$iface"
                    parseRadioTopology(sh(
                        "if [ -d $net/brif ]; then ls -1 $net/brif 2>/dev/null && echo $BRIDGE_LIST_OK; " +
                            "elif [ -d $net ] && [ -r $net ] && [ -x $net ]; then echo $DIRECT_RADIO; fi"
                    ))
                }
                val state = read.copy(bridgedRadios = radios)
                needsHelp = !state.fiveGhzOnly
                observed = state
                outcome = Outcome.READ
                state.diagnostic()
            }
        }.getOrElse {
            needsHelp = true
            observed = null
            outcome = Outcome.ERROR
            "failed: ${it.javaClass.simpleName}"
        }
        val completedUtcMillis = System.currentTimeMillis()
        latestObservation = observed?.let { observation(it, completedUtcMillis) }
            ?: Observation(completedUtcMillis, outcome)
        val line = "${SimpleDateFormat("h:mm:ss a", Locale.US).format(Date())} $result"
        Log.i(TAG, line)
        last = line
        return line
    }
}
