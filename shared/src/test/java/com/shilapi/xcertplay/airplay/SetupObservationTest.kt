// SPDX-License-Identifier: AGPL-3.0-only
package com.shilapi.xcertplay.airplay

import org.junit.Assert.*
import org.junit.Test

class SetupObservationTest {
    private var now = 0L
    private val trace = SetupObservation { now }

    @Test fun disabledProductionEntryDoesNotReadPlatformClock() {
        assertNull(SetupObservation.local.claim())
        assertFalse(SetupObservation.local.pending())
    }

    @Test fun disabledAndSingleOwner() {
        assertNull(trace.claim())
        assertNull(trace.consume())
        trace.arm()
        assertNull(trace.arm())
        val ticket = trace.claim()!!
        assertNull(trace.claim())
        ticket.handled("GET", "/info", 200)
        ticket.end()
        ticket.stream(111, true)
        assertNull(trace.claim())
        assertEquals("INFO handler 2xx", trace.consume())
        assertNull(trace.consume())
    }

    @Test fun deadlineIncludesWaitingAndExpiresReadout() {
        trace.arm()
        now = 59_999
        val ticket = trace.claim()!!
        ticket.stream(110, true)
        now++
        ticket.stream(111, true)
        assertEquals("MAIN stream accepted", trace.consume())
        trace.arm()
        now += 60_000
        assertNull(trace.claim())
        now += 240_000
        assertNull(trace.consume())
    }

    @Test fun staleTimerAndCallbacksCannotTouchNextRun() {
        val first = trace.arm()!!
        val old = trace.claim()!!
        trace.consume()
        trace.arm()
        val next = trace.claim()!!
        old.end()
        old.stream(110, true)
        trace.discard(first)
        next.stream(111, true)
        assertEquals("CLUSTER stream accepted", trace.consume())
    }

    @Test fun redactionAndOutcomes() {
        trace.arm()
        val t = trace.claim()!!
        t.handled("PRIVATE", "/info", 200)
        t.handled("POST", "/private", 200)
        t.handled("POST", "/private/command", 200)
        t.handled("SETUP", "sensitive", 481)
        t.features(null, 3, false)
        t.features(Int.MAX_VALUE, Int.MAX_VALUE, true)
        t.stream(Int.MAX_VALUE, false)
        assertEquals("COMMAND handler 2xx\nSETUP handler error\nSETUP offered=absent enabled=3 altScreen=false\n" +
            "SETUP offered=99 enabled=99 altScreen=true\nOTHER stream declined", trace.consume())
    }

    @Test fun boundedAndDiscardable() {
        trace.arm()
        val ticket = trace.claim()!!
        repeat(500) { ticket.stream(100, true) }
        assertEquals(32, trace.consume()!!.lines().size)
        val id = trace.arm()!!
        trace.discard(id)
        assertFalse(trace.pending())
        assertNull(trace.claim())
    }
}
