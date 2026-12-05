package com.shilapi.xcertplay.adb

import com.shilapi.xcertplay.diagnostics.ConnectionTimeline
import com.shilapi.xcertplay.diagnostics.ConnectionTimeline.State
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class LocalAdbTimelineTest {
    @Test fun recordsAnExistingReconnectWithoutExportingCommandOrEndpoint() {
        val key = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val timeline = ConnectionTimeline()
        val error = AtomicReference<Throwable>()
        ServerSocket(0).use { server ->
            server.soTimeout = 3000
            val worker = thread(isDaemon = true) {
                runCatching {
                    repeat(2) { attempt ->
                        server.accept().use { socket ->
                            socket.soTimeout = 3000
                            AdbPacket.read(socket.getInputStream())
                            socket.getOutputStream().write(AdbPacket(AdbPacket.CNXN, AdbPacket.VERSION,
                                AdbPacket.MAX_PAYLOAD, "fixture::\u0000".toByteArray()).encode())
                            if (attempt == 0) AdbPacket.read(socket.getInputStream()) // close before a shell reply
                        }
                    }
                }.onFailure { error.set(it) }
            }
            LocalAdb(key, port = server.localPort, timeline = timeline).use {
                assertEquals(LocalAdb.Access.READY, it.connect(mayAsk = false))
                assertNull(it.shell("fixture-command-not-for-export"))
                assertEquals(LocalAdb.Access.READY, it.connect(mayAsk = false))
            }
            worker.join(4000)
            assertFalse(worker.isAlive)
            assertNull(error.get())
        }
        assertEquals(listOf(State.ATTEMPT, State.CONNECTED, State.DISCONNECTED,
            State.ATTEMPT, State.RECONNECTED, State.DISCONNECTED), timeline.snapshot().map { it.state })
        assertFalse(timeline.report().contains("fixture-command"))
        assertFalse(timeline.report().contains("127.0.0.1"))
    }
}
