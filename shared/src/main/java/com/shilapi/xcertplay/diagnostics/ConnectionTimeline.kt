package com.shilapi.xcertplay.diagnostics

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** In-memory, bounded, process-local observations. No arbitrary strings or transport actions. */
class ConnectionTimeline(private val capacity: Int = 120, private val now: () -> Long = System::currentTimeMillis) {
    init { require(capacity > 0) }
    enum class Source { LOCAL_ADB, BOOT, CARPLAY_SERVICE, CARPLAY_WIRELESS, ANDROID_AUTO_SERVICE, ANDROID_AUTO_PROJECTION, GWM_HOME, GWM_ANDROID_AUTO }
    enum class State { ATTEMPT, CONNECTED, RECONNECTED, FAILED, DISCONNECTED, STARTING, STARTED,
        STOP_REQUESTED, RECEIVED, DISABLED, LAUNCH_REQUESTED, AVAILABLE, UNAVAILABLE,
        USB_LINK_READY, NEARBY_LINK_READY, TCP_LINK_READY,
        HANDSHAKE_COMPLETED, HANDSHAKE_NOT_COMPLETED, READ_LOOP_REQUESTED, TCP_ACCEPTED, SESSION_ACTIVE }
    enum class Reason { APPROVAL_REQUIRED, UNSUPPORTED_PROTOCOL, TIMEOUT, IO, CANCELLED,
        CLIENT_CLOSED, NOT_REACHABLE, PERMISSION_DENIED, NO_READINGS, START_REJECTED, PEER_SILENT }

    data class Event(val timestampMillis: Long, val source: Source, val state: State, val reason: Reason?)
    private val events = ArrayDeque<Event>()
    private val last = mutableMapOf<Source, Pair<State, Reason?>>()

    @Synchronized
    fun record(source: Source, state: State, reason: Reason? = null, changesOnly: Boolean = false) {
        val status = state to reason
        if (changesOnly && last[source] == status) return
        last[source] = status
        if (events.size == capacity) events.removeFirst()
        events.addLast(Event(now(), source, state, reason))
    }

    @Synchronized fun snapshot(): List<Event> = events.toList()

    fun report(): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val recorded = snapshot()
        return if (recorded.isEmpty()) "No events observed in this app process yet."
        else recorded.joinToString("\n") {
            "${format.format(Date(it.timestampMillis))} ${it.source} ${it.state}" +
                (it.reason?.let { reason -> " ($reason)" } ?: "")
        }
    }

    companion object { val current = ConnectionTimeline() }
}

enum class VehicleReading(val title: String) {
    SPEED("Speed"), GEAR("Gear"), FUEL("Fuel level"), RANGE("Range"), OUTSIDE("Outside temperature"),
    ODOMETER("Odometer"), BATTERY_CURRENT("Battery current"), RPM("Engine RPM")
}
