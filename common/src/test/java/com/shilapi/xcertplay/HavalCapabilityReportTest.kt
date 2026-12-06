package com.shilapi.xcertplay

import com.shilapi.xcertplay.diagnostics.ConnectionTimeline
import com.shilapi.xcertplay.diagnostics.VehicleReading
import org.junit.Assert.assertTrue
import org.junit.Test

class HavalCapabilityReportTest {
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
