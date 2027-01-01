package com.andrerinas.openheadunit.connection

import java.io.Closeable

/** One start cycle. A ticket exists before launch, including while open() is blocked.
 * Retire resources under the monitor, perform platform close calls outside it. */
internal class NativeListenerGeneration {
    private var discovering = true
    private var stopped = false
    @Volatile var handedOff = false
        private set
    private val tickets = mutableSetOf<Ticket>()

    fun discover(register: () -> Unit) {
        try {
            register()
        } finally {
            discovered()
        }
    }

    @Synchronized fun discovered() { discovering = false }

    @Synchronized fun active(busy: () -> Boolean): Boolean =
        !stopped && !handedOff && (discovering || tickets.any { it.aa } || busy())

    @Synchronized fun reserve(aa: Boolean): Ticket? {
        if (stopped || (aa && handedOff)) return null
        return Ticket(aa).also { tickets.add(it) }
    }

    inner class Ticket(val aa: Boolean) {
        private var resource: Closeable? = null

        fun attach(server: Closeable): Boolean {
            synchronized(this@NativeListenerGeneration) {
                if (current()) {
                    resource = server
                    return true
                }
            }
            runCatching { server.close() }
            return false
        }

        fun current() = synchronized(this@NativeListenerGeneration) { !stopped && !(aa && handedOff) && this in tickets }

        // Transfer a queued phone socket to the handshake owner without a re-arm gap.
        fun claim(block: () -> Unit): Boolean = synchronized(this@NativeListenerGeneration) {
            if (!current() || !tickets.remove(this)) return false
            resource = null
            block()
            true
        }

        fun finish() {
            val owned = synchronized(this@NativeListenerGeneration) {
                if (!tickets.remove(this)) return
                resource
            }
            runCatching { owned?.close() }
        }
    }

    // Share the claim monitor so a replacement cannot arrive between the identity
    // check and cleanup. Only manager field updates belong here, never socket I/O.
    @Synchronized fun finishHandshake(owns: () -> Boolean, clear: () -> Unit) {
        if (!stopped && owns()) clear()
    }

    fun retire(handoff: Boolean) {
        val retired = synchronized(this) {
            if (handoff) handedOff = true else stopped = true
            tickets.filter { !handoff || it.aa }
        }
        retired.forEach { it.finish() }
    }
}
