package com.andrerinas.openheadunit.connection

import java.io.Closeable
import org.junit.Test

class NativeListenerGenerationTest {
    private class FakeSocket : Closeable {
        var closes = 0
        override fun close() { closes++ }
    }

    private val cycle = NativeListenerGeneration()
    private fun aa() = checkNotNull(cycle.reserve(true))
    private fun active() = cycle.active { false }

    @Test fun failedOpensAndCancelledLaunchWaitForAllRadios() {
        aa().finish()
        check(active()) // Still discovering secondary radios.
        val late = aa()
        cycle.discovered()
        check(active())
        late.finish()
        check(!active())
    }

    @Test fun eitherRadioCanSurviveAcceptFailure() {
        for (first in 0..1) {
            val owner = NativeListenerGeneration()
            val servers = List(2) { FakeSocket() }
            val loops = servers.map { server ->
                owner.reserve(true)!!.also { check(it.attach(server)) }
            }
            owner.discovered()
            loops[first].finish()
            check(owner.active { false } && loops[1 - first].current())
            loops[1 - first].finish()
            check(!owner.active { false })
            owner.retire(false)
            check(servers.all { it.closes == 1 })
        }
    }

    @Test fun acceptedClientBridgesLastFailureUntilHandshakeOrTransportEnds() {
        val listener = aa()
        cycle.discovered()
        val socket = FakeSocket()
        val queued = aa()
        check(queued.attach(socket))
        listener.finish()
        check(active())
        var busy = false
        check(queued.claim { busy = true })
        queued.finish()
        check(cycle.active { busy } && socket.closes == 0)
        check(!queued.claim { error("duplicate") })
        check(!active())
    }

    @Test fun handoffRetainsHfpUntilStopAndRejectsLateAccept() {
        val hfp = cycle.reserve(false)!!
        val handsFree = FakeSocket()
        check(hfp.attach(handsFree))
        val pending = aa()
        val socket = FakeSocket()
        check(pending.attach(socket))
        cycle.retire(true)
        check(!pending.claim { error("retired") })
        check(socket.closes == 1 && !active() && cycle.reserve(true) == null)
        check(hfp.current() && handsFree.closes == 0)
        cycle.retire(false)
        hfp.finish()
        check(handsFree.closes == 1)
    }

    @Test fun hfpCannotMaskAaLossOrCauseIt() {
        val hfp = cycle.reserve(false)!!
        val listener = aa()
        cycle.discovered()
        hfp.finish()
        check(active())
        val replacement = cycle.reserve(false)!!
        listener.finish()
        check(!active() && replacement.current())
    }

    @Test fun stoppedGenerationCannotAttachOrRetireReplacement() {
        val old = aa()
        cycle.retire(false)
        val next = NativeListenerGeneration()
        val replacement = next.reserve(true)!!
        next.discovered()
        val late = FakeSocket()
        check(!old.attach(late))
        old.finish()
        cycle.retire(true)
        check(!active() && late.closes == 1)
        check(next.active { false } && replacement.current())
    }

    @Test fun cancelledQueuedHandshakeClosesOnceAndCannotStealOwnership() {
        val queued = aa()
        val socket = FakeSocket()
        check(queued.attach(socket))
        cycle.discovered()
        queued.finish()
        check(!queued.claim { error("cancelled") })
        cycle.retire(false)
        check(socket.closes == 1 && !active())
    }

    @Test fun duplicateRearmRequestsOnlyReinitializeOnceWhileOpening() {
        var current = cycle
        val failed = aa()
        cycle.discovered()
        failed.finish()
        var rearms = 0
        repeat(2) {
            if (!current.active { false }) {
                current.retire(false)
                current = NativeListenerGeneration()
                checkNotNull(current.reserve(true))
                current.discovered()
                rearms++
            }
        }
        check(rearms == 1)
    }

    @Test fun failedDiscoveryPropagatesAndDoesNotMaskListenerLoss() {
        val failure = IllegalStateException("discovery")
        val thrown = runCatching { cycle.discover { aa().finish(); throw failure } }
        check(thrown.exceptionOrNull() === failure)
        check(!active())
    }

    @Test fun cancelledDiscoveryStillCountsPendingSecondaryUntilCompletion() {
        lateinit var pending: NativeListenerGeneration.Ticket
        val cancellation = java.util.concurrent.CancellationException()
        val thrown = runCatching {
            cycle.discover {
                aa().finish()
                pending = aa()
                throw cancellation
            }
        }
        check(thrown.exceptionOrNull() === cancellation)
        check(active())
        pending.finish()
        check(!active())
    }

    @Test fun finishChecksAndClearsUnderTheClaimMonitor() {
        val first = FakeSocket()
        val next = FakeSocket()
        var owner: FakeSocket? = null
        check(aa().claim { owner = first })
        check(aa().claim { owner = next })
        cycle.finishHandshake({ owner === first }) { error("stale cleanup") }
        cycle.retire(handoff = true)
        cycle.finishHandshake({
            check(Thread.holdsLock(cycle))
            owner === next
        }) {
            check(Thread.holdsLock(cycle))
            owner = null
        }
        check(owner == null)
    }

    @Test fun stoppedGenerationCannotClearRestartedManager() {
        check(aa().claim {})
        cycle.retire(handoff = false)
        cycle.finishHandshake({ true }) { error("retired cleanup") }
    }
}
