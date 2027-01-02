// SPDX-License-Identifier: AGPL-3.0-only
package com.shilapi.xcertplay.airplay

import org.junit.Assert.*
import org.junit.Test

class SetupObservationTest {
    private var now = 0L
    private val trace = SetupObservation { now }

    private fun connect() = trace.candidate(false, System.nanoTime() + 1)?.also { it.setup() }

    @Test fun disabledProductionEntryDoesNotReadPlatformClock() {
        assertNull(SetupObservation.local.candidate(false, System.nanoTime()))
        assertFalse(SetupObservation.local.pending())
    }

    @Test fun disabledAndSingleOwner() {
        assertNull(connect())
        assertNull(trace.consume())
        trace.arm()
        assertNull(trace.arm())
        val ticket = connect()!!
        assertNull(connect())
        ticket.handled("GET", "/info", 200)
        ticket.end()
        ticket.stream(111, true)
        assertNull(connect())
        assertEquals("INFO handler 2xx", trace.consume())
        assertNull(trace.consume())
    }

    @Test fun deadlineIncludesWaitingAndExpiresReadout() {
        trace.arm()
        now = 59_999
        val ticket = connect()!!
        ticket.stream(110, true)
        now++
        ticket.stream(111, true)
        assertEquals("MAIN stream accepted", trace.consume())
        trace.arm()
        now += 60_000
        assertNull(connect())
        now += 240_000
        assertNull(trace.consume())
    }

    @Test fun staleTimerAndCallbacksCannotTouchNextRun() {
        val first = trace.arm()!!
        val old = connect()!!
        trace.consume()
        trace.arm()
        val next = connect()!!
        old.end()
        old.stream(110, true)
        trace.discard(first)
        next.stream(111, true)
        assertEquals("CLUSTER stream accepted", trace.consume())
    }

    @Test fun redactionAndOutcomes() {
        trace.arm()
        val t = connect()!!
        t.handled("PRIVATE", "/info", 200)
        t.handled("POST", "/private", 200)
        t.handled("POST", "/private/command", 200)
        t.handled("SETUP", "sensitive", 481)
        t.features(null, listOf("viewAreas"))
        t.features(List(120) { object { override fun toString(): String = error("private") } },
            listOf("altScreen", "private"))
        t.stream(Int.MAX_VALUE, false)
        assertEquals("COMMAND handler 2xx\nSETUP handler error\nSETUP offered=absent enabled=1 [viewAreas] other=0\n" +
            "SETUP offered=99 [] other=64 (first 64) enabled=2 [altScreen] other=1\nOTHER stream declined", trace.consume())
    }

    @Test fun boundedAndDiscardable() {
        trace.arm()
        val ticket = connect()!!
        repeat(500) { ticket.stream(100, true) }
        assertEquals(32, trace.consume()!!.lines().size)
        val id = trace.arm()!!
        trace.discard(id)
        assertFalse(trace.pending())
        assertNull(connect())
    }

    @Test fun onlyFirstEligibleSetupClaimsEvenWithEarlierInfoProbe() {
        val before = System.nanoTime() - 1
        trace.arm()
        assertNull(trace.candidate(false, before))
        assertNull(trace.candidate(true, System.nanoTime() + 1))
        val probe = trace.candidate(false, System.nanoTime() + 1)!!
        val delayed = trace.candidate(false, System.nanoTime() + 1)!!
        probe.handled("GET", "/info", 500)
        probe.end()
        probe.setup()
        val next = trace.candidate(false, System.nanoTime() + 1)!!
        next.handled("GET", "/info", 200)
        next.setup()
        delayed.setup()
        delayed.stream(130, true)
        delayed.end()
        next.handled("SETUP", "", 200)
        assertEquals("INFO handler 2xx\nSETUP handler 2xx", trace.consume())
    }

    @Test fun partialTeardownKeepsClusterEligibleUntilWholeTeardown() {
        trace.arm()
        val t = connect()!!
        fun teardown(body: Any?, status: Int) {
            t.teardown(teardownStreamTypes(body) == null)
            t.handled("TEARDOWN", "", status)
        }
        teardown(mapOf("streams" to listOf(mapOf("type" to 130, "streamID" to 2))), 200)
        t.stream(111, true)
        teardown(mapOf("streams" to listOf(mapOf("type" to 111))), 500)
        t.stream(110, true)
        teardown(null, 200)
        t.stream(130, true)
        assertEquals("TEARDOWN partial handler 2xx\nCLUSTER stream accepted\n" +
            "TEARDOWN partial handler error\nMAIN stream accepted\nTEARDOWN whole handler 2xx", trace.consume())
    }

    @Test fun knownFeaturesOnlyAndStalePendingProbeCannotClaimNewArm() {
        trace.arm()
        val old = trace.candidate(false, System.nanoTime() + 1)!!
        trace.consume()
        trace.arm()
        old.setup()
        val t = connect()!!
        val keys = listOf("hevc", "iAPChannel", "viewAreas", "altScreen", "cornerMasks",
            "videoPlayback", "mainBuffered")
        t.features(keys + "unknown private label", listOf("iAPChannel", "viewAreas"))
        assertEquals("SETUP offered=8 [${keys.joinToString()}] other=1 " +
            "enabled=2 [iAPChannel, viewAreas] other=0", trace.consume())
    }
}
