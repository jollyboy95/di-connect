package com.andrerinas.openheadunit.connection

import android.content.BroadcastReceiver
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import com.andrerinas.openheadunit.utils.Settings
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext

// This fake hotspot lifecycle test needs no TLS. The host JVM cannot load Android conscrypt_jni.
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class SoftApOwnershipTest {
    private val tasks = LinkedBlockingQueue<Pair<String?, Runnable>>()
    private val io = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            tasks.add(context[CoroutineName]?.name to block)
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + io)
    private var receiver: BroadcastReceiver? = null
    private val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun registerReceiver(
            r: BroadcastReceiver?, filter: IntentFilter, permission: String?,
            scheduler: android.os.Handler?, flags: Int
        ): Intent? {
            receiver = r
            return null
        }
        override fun unregisterReceiver(r: BroadcastReceiver) {
            assertSame(receiver, r)
            receiver = null
        }
    }
    private val settings = Settings(context)
    private var calls = 0
    private var invalidations = 0
    private var time = 0L
    private var response: () -> Boolean = { true }
    private var scanning: () -> Unit = {}
    private val provider = SoftApCredentialsProvider(
        context, scope, settings, io, { time }, { calls++; response() }, { scanning(); null }
    )

    @Before fun start() {
        settings.autoEnableHotspot = true
        provider.setInvalidatedListener { invalidations++ }
        provider.start()
        assertNotNull(receiver)
        time += 5000
    }

    @After fun stop() {
        provider.stop()
        scope.cancel()
        drain()
    }

    private fun drain() {
        while (true) (tasks.poll() ?: return).second.run()
    }

    private fun disabled(r: BroadcastReceiver = requireNotNull(receiver)) {
        r.onReceive(context, Intent("android.net.wifi.WIFI_AP_STATE_CHANGED").putExtra("wifi_state", 11))
    }

    private fun replace() {
        provider.stop()
        assertNull(receiver)
        settings.autoEnableHotspot = false
        provider.start()
    }

    // Pause an actual dispatched coroutine inside a fake scan or actuator.
    private fun blocked(retry: Boolean = false, scan: Boolean = false, result: Boolean = true, during: () -> Unit) {
        val entered = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val gate = { entered.countDown(); check(finish.await(5, TimeUnit.SECONDS)) }
        if (scan) scanning = gate else response = { gate(); result }
        val name = if (retry) "SoftApCredentials-Reenable" else "SoftApCredentials-Resolve"
        val task = tasks.first { it.first == name }
        check(tasks.remove(task))
        val worker = FutureTask(task.second, Unit)
        Thread(worker).start()
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            during()
        } finally {
            finish.countDown()
            worker.get(5, TimeUnit.SECONDS)
            response = { true }
            scanning = {}
        }
        drain()
    }

    @Test fun queuedRetryCannotEnterAfterStop() {
        drain(); disabled(); provider.stop(); drain()
        assertTrue(scope.isActive)
        assertEquals(1, calls)
    }

    @Test fun queuedRetryCannotEnterReplacement() {
        drain(); disabled(); replace(); drain()
        assertEquals(1, calls)
        assertEquals(3, invalidations)
    }

    @Test fun oldReceiverCannotConsumeNewOwnership() {
        val old = requireNotNull(receiver)
        provider.stop(); provider.start(); time += 5000; drain()
        disabled(old); drain()
        assertEquals(2, invalidations)
        assertEquals(1, calls)
        disabled(); drain()
        assertEquals(2, calls)
    }

    @Test fun staleScanCannotStart() {
        blocked(scan = true) { provider.stop() }
        assertEquals(0, calls)
    }

    @Test fun lateFailureCannotEraseReplacementSuccess() {
        blocked(result = false) {
            provider.stop()
            provider.start()
            time += 5000
            response = { true }
            drain()
            assertEquals(2, calls)
        }
        disabled(); drain()
        assertEquals(3, calls)
    }

    @Test fun refreshDuringRetryCannotRepeatIt() {
        drain(); disabled()
        blocked(retry = true) { provider.refresh() }
        assertEquals(4, invalidations)
        disabled(); drain()
        assertEquals(2, calls)
    }

    @Test fun lateSuccessCannotGrantReplacementRetry() {
        blocked { replace() }
        disabled(); drain()
        assertEquals(1, calls)
    }

    @Test fun admittedRetryCannotRefreshReplacement() {
        drain(); disabled()
        blocked(retry = true) { replace() }
        assertEquals(2, calls)
        assertEquals(3, invalidations)
    }

    @Test fun refreshPreservesInitialSuccessAndOnlyOneRetry() {
        blocked { provider.refresh() }
        assertEquals(1, calls)
        disabled(); disabled(); drain()
        assertEquals(2, calls)
        assertEquals(5, invalidations)
        disabled(); drain()
        assertEquals(2, calls)
    }

    @Test fun failedEnableDoesNotGrantRetry() {
        blocked(result = false) { provider.refresh() }
        disabled(); drain()
        assertEquals(1, calls)
    }

    @Test fun manualOnly() {
        settings.autoEnableHotspot = false
        drain(); disabled(); drain()
        assertEquals(0, calls)
    }

    @Test fun optOutBeforeRetryAdmission() {
        drain(); disabled(); settings.autoEnableHotspot = false; drain()
        assertEquals(1, calls)
    }

    private fun optOutWhileWaitingForAdmission(name: String) {
        val task = tasks.first { it.first == name }
        check(tasks.remove(task))
        val work = FutureTask(task.second, Unit)
        val worker = Thread(work)
        synchronized(provider) {
            worker.start()
            // Hold the admission monitor until the worker is waiting to acquire it.
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (worker.state != Thread.State.BLOCKED && !work.isDone && System.nanoTime() < deadline) {
                Thread.yield()
            }
            assertEquals(Thread.State.BLOCKED, worker.state)
            settings.autoEnableHotspot = false
        }
        work.get(5, TimeUnit.SECONDS)
        drain()
    }

    @Test fun optOutWhileInitialStartWaitsForAdmission() {
        optOutWhileWaitingForAdmission("SoftApCredentials-Resolve")
        assertEquals(0, calls)
    }

    @Test fun optOutWhileRetryWaitsForAdmission() {
        drain(); disabled()
        optOutWhileWaitingForAdmission("SoftApCredentials-Reenable")
        assertEquals(1, calls)
    }

    @Test fun stopBeforeInitialDispatch() {
        provider.stop(); drain()
        assertEquals(0, calls)
    }

    @Test fun cancelledScopeCannotStartRetry() {
        drain(); disabled(); scope.cancel(); drain()
        assertEquals(1, calls)
    }
}
