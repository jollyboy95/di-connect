package com.shilapi.xcertplay

import com.shilapi.xcertplay.diagnostics.ConnectionTimeline
import com.shilapi.xcertplay.diagnostics.VehicleReading

/** Formats only presence and provenance, never actual readings or device identifiers. */
internal object HavalCapabilityReport {
    enum class Status(val title: String) {
        CONFIRMED("Confirmed"), PARTIAL("Partially confirmed"), UNKNOWN("Unknown"), UNSUPPORTED("Unsupported")
    }

    data class Evidence(val homeFresh: Set<VehicleReading>, val androidAutoFresh: Set<VehicleReading>)


    fun report(evidence: Evidence, timeline: ConnectionTimeline = ConnectionTimeline.current,
               hotspot: HotspotBandGuard.Observation? = null): String = buildString {
        appendLine("DiConnect | Connection and vehicle capabilities")
        appendLine("Read-only report. Timeline is limited to the current app process; times are UTC.")
        appendLine("No new queries or commands were sent for this report.")
        appendLine()
        appendLine("Vehicle reading | Status | Source")
        for (reading in VehicleReading.entries) {
            val sources = listOfNotNull(
                "DiConnect GWM Home/CarPlay reader".takeIf { reading in evidence.homeFresh },
                "DiConnect GWM Android Auto reader".takeIf { reading in evidence.androidAutoFresh },
            )
            appendLine(row(reading.title, if (sources.isEmpty()) Status.UNKNOWN else Status.CONFIRMED,
                sources.joinToString(" + ").ifEmpty { "No fresh cached reading" }))
        }
        appendLine()
        appendLine("H7 compatibility evidence (historical, not checked by this export)")
        appendLine(row("Zone temperatures, fan, power, A/C, AUTO, Sync, ECO, seat ventilation",
            Status.PARTIAL, "H7 head-unit survey: GWM adapter readback confirmed on surveyed firmware; not write proof"))
        appendLine(row("Airflow positions and mappings", Status.UNKNOWN, "No validated H7 mapping"))
        appendLine(row("Seat heating", Status.UNKNOWN, "H7 head-unit survey: no response; not proof of no support"))
        appendLine(row("Remote vehicle commands via diagnostics", Status.UNSUPPORTED, "DiConnect read-only report design"))
        appendLine()
        appendLine("Last hotspot band check (cached, not current connection)")
        appendLine(hotspot?.report() ?: "No completed band check observed in this app process.")
        appendLine("This does not establish whether a phone joined the car hotspot.")
        appendLine()
        appendLine("Connection and startup timeline")
        appendLine("Service started, peer link, handshake and read-loop request are separate observations.")
        appendLine("TCP does not identify the car hotspot or its band. A read-loop request does not prove a video frame.")
        appendLine("Wireless CarPlay TCP accepted and session active do not prove phone association or video display.")
        appendLine("An unobserved stage is unknown, not a failure.")
        append(timeline.report())
    }

    private fun row(label: String, status: Status, source: String) = "$label | ${status.title} | $source"
}
