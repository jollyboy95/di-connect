package com.shilapi.xcertplay

import com.shilapi.xcertplay.diagnostics.ConnectionTimeline
import com.shilapi.xcertplay.diagnostics.VehicleReading
import org.junit.Assert.assertTrue
import org.junit.Test

class HavalCapabilityReportTest {
    @Test fun projectionEvidenceSurvivesExportWithoutImplyingHotspotUse() {
        val timeline = ConnectionTimeline { 0L }
        val source = ConnectionTimeline.Source.ANDROID_AUTO_PROJECTION
        timeline.record(source, ConnectionTimeline.State.TCP_LINK_READY)
        timeline.record(source, ConnectionTimeline.State.HANDSHAKE_NOT_COMPLETED,
            ConnectionTimeline.Reason.PEER_SILENT)
        val export = HavalCapabilityReport.report(
            HavalCapabilityReport.Evidence(emptySet(), emptySet()), timeline,
        ).lineSequence().mapNotNull(DiagnosticRedactor::redact).joinToString("\n")
        assertTrue(export.contains("TCP does not identify the car hotspot or its band"))
        assertTrue(export.contains("An unobserved stage is unknown, not a failure"))
        assertTrue(export.contains("ANDROID_AUTO_PROJECTION TCP_LINK_READY"))
        assertTrue(export.contains("ANDROID_AUTO_PROJECTION HANDSHAKE_NOT_COMPLETED (PEER_SILENT)"))
    }

    @Test fun reportsProvenanceWithoutGuessingOrTreatingReadbackAsWriteSupport() {
        val report = HavalCapabilityReport.report(
            HavalCapabilityReport.Evidence(setOf(VehicleReading.SPEED), setOf(VehicleReading.SPEED, VehicleReading.GEAR)),
            ConnectionTimeline(),
        )
        assertTrue(report.contains("Speed | Confirmed | DiConnect GWM Home/CarPlay reader + DiConnect GWM Android Auto reader"))
        assertTrue(report.contains("Gear | Confirmed | DiConnect GWM Android Auto reader"))
        assertTrue(report.contains("Odometer | Unknown"))
        assertTrue(report.contains("historical, not checked"))
        assertTrue(report.contains("Partially confirmed"))
        assertTrue(report.contains("Airflow positions and mappings | Unknown"))
        assertTrue(report.contains("Remote vehicle commands via diagnostics | Unsupported"))
    }
}
