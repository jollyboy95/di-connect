package com.shilapi.xcertplay

import com.shilapi.xcertplay.diagnostics.ConnectionTimeline
import com.shilapi.xcertplay.diagnostics.VehicleReading
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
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

    @Test fun oneReportIncludesTheCachedRadioCheckAndSeparateProjectionStages() {
        val state = HotspotBandGuard.ApState(-1, 5745, "wlanSecret", 0)
        val radio = HotspotBandGuard.observation(state, 0L)
        val timeline = ConnectionTimeline { 1L }
        timeline.record(ConnectionTimeline.Source.CARPLAY_WIRELESS, ConnectionTimeline.State.TCP_ACCEPTED)
        timeline.record(ConnectionTimeline.Source.ANDROID_AUTO_PROJECTION, ConnectionTimeline.State.TCP_LINK_READY)
        val report = HavalCapabilityReport.report(
            HavalCapabilityReport.Evidence(emptySet(), emptySet()), timeline, hotspot = radio,
        ).lineSequence().mapNotNull(DiagnosticRedactor::redact).joinToString("\n")
        assertTrue(report.contains("Last hotspot band check (cached, not current connection)"))
        assertTrue(report.contains("1970-01-01T00:00:00.000Z"))
        assertTrue(report.contains("Configured band: Auto"))
        assertTrue(report.contains("observed frequency: 5745 MHz"))
        assertTrue(report.contains("5 GHz only could not be confirmed"))
        assertTrue(report.contains("This does not establish whether a phone joined"))
        assertTrue(report.contains("CARPLAY_WIRELESS TCP_ACCEPTED"))
        assertTrue(report.contains("ANDROID_AUTO_PROJECTION TCP_LINK_READY"))
        assertFalse(report.contains("wlanSecret"))
    }

    @Test fun absentOrUnavailableChecksHaveNoStaleFrequencyOrAssociation() {
        val evidence = HavalCapabilityReport.Evidence(emptySet(), emptySet())
        val none = HavalCapabilityReport.report(evidence, ConnectionTimeline())
        assertTrue(none.contains("No completed band check observed in this app process"))
        for (outcome in listOf(HotspotBandGuard.Outcome.ADB_UNAVAILABLE, HotspotBandGuard.Outcome.ERROR)) {
            val report = HavalCapabilityReport.report(evidence, ConnectionTimeline(),
                hotspot = HotspotBandGuard.Observation(10L, outcome,
                    HotspotBandGuard.Band.FIVE_OR_BOTH, 5745, HotspotBandGuard.Topology.DIRECT,
                    HotspotBandGuard.FiveGhz.CONFIRMED))
            assertTrue(report.contains("no band evidence from this check"))
            assertFalse(report.contains("observed frequency:"))
            assertFalse(report.contains("5745"))
            assertFalse(report.contains("5 GHz only confirmed at check"))
        }
    }

    @Test fun cachedObservationSeparatesMixedDirectAndMissingRadioEvidence() {
        val direct = HotspotBandGuard.ApState(1, 5745, "wlan1", 0)
        val manual = HotspotBandGuard.observation(direct, 12L).report()
        assertTrue(manual.contains("Configured band: 5 GHz or Both"))
        assertTrue(manual.contains("direct radio observed"))
        assertTrue(manual.contains("5 GHz only confirmed at check"))
        val both = HotspotBandGuard.observation(direct.copy(iface = "bridge0", bridgedRadios = 2), 13L).report()
        assertTrue(both.contains("bridge observed"))
        assertTrue(both.contains("5 GHz only not observed at check"))
        val two = HotspotBandGuard.observation(direct.copy(band = 0, frequency = 2437), 14L).report()
        assertTrue(two.contains("observed frequency: 2437 MHz"))
        assertTrue(two.contains("5 GHz only not observed at check"))
        for (state in listOf(direct.copy(frequency = null, bridgedRadios = null),
                             direct.copy(frequency = 5955), direct.copy(frequency = 5179))) {
            val unknown = HotspotBandGuard.observation(state, 15L).report()
            assertTrue(unknown.contains("5 GHz only could not be confirmed"))
        }
        val empty = HotspotBandGuard.observation(HotspotBandGuard.ApState(null,null,null), 16L).report()
        assertTrue(empty.contains("Configured band: unreported; observed frequency: unreported; radio topology: unreported"))
    }
    @Test fun ambiguousAccessPointFieldsDoNotAppearAsAConfirmedBand() {
        val ambiguous = HotspotBandGuard.parseAp(
            "mApConfig.apBand: 1\nmApInterfaceName: wlan1\nmReportedFrequency: 5745\nmReportedFrequency: 2437")
        val radio = HotspotBandGuard.observation(ambiguous, 12L)
        val report = HavalCapabilityReport.report(
            HavalCapabilityReport.Evidence(emptySet(), emptySet()), ConnectionTimeline(), radio)
        assertTrue(report.contains("Multiple access-point fields were returned"))
        assertFalse(report.contains("5745"))
        assertFalse(report.contains("2437"))
        assertFalse(report.contains("5 GHz only confirmed"))
    }
}
