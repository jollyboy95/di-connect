// SPDX-License-Identifier: AGPL-3.0-only
package com.shilapi.xcertplay.airplay

/** Manual parked comparison only. No logging, storage, vehicle reads or protocol decisions. */
class SetupObservation internal constructor(private val elapsed: () -> Long) {
    companion object {
        val local = SetupObservation { android.os.SystemClock.elapsedRealtime() }
        const val RETENTION_MS = 300_000L
        private const val WINDOW_MS = 60_000L
    }

    private enum class Stage { INFO, SETUP, RECORD, COMMAND, MAIN, CLUSTER, AUDIO, DATA, OTHER }
    private var token: Any? = null
    private var started = 0L
    private var claimed = false
    private var stopped = false
    private val lines = mutableListOf<String>()

    private fun age(): Long {
        val age = elapsed() - started
        if (age !in 0L until RETENTION_MS) clear()
        else if (age >= WINDOW_MS) stopped = true
        return age
    }

    private fun clear() {
        token = null
        lines.clear()
        stopped = true
    }

    @Synchronized fun pending(): Boolean {
        if (token != null) age()
        return token != null
    }

    @Synchronized fun arm(): Any? {
        if (pending()) return null
        started = elapsed()
        claimed = false
        stopped = false
        return Any().also { token = it }
    }

    @Synchronized fun discard(id: Any) {
        if (token === id) clear()
    }

    @Synchronized fun consume(): String? {
        if (!pending()) return null
        val result = lines.joinToString("\n").ifEmpty { "NO SETUP EVENTS" }
        clear()
        return result
    }

    // A session takes its ticket only at construction. A later connection cannot inherit it.
    @Synchronized internal fun claim(): Ticket? {
        if (token == null || claimed || age() !in 0L until WINDOW_MS) return null
        claimed = true
        return Ticket(token!!)
    }

    internal inner class Ticket(private val owner: Any) {
        private inline fun record(line: () -> String) = synchronized(this@SetupObservation) {
            if (token === owner && !stopped && age() in 0L until WINDOW_MS && lines.size < 32) {
                lines.add(line())
            }
        }

        fun end() = synchronized(this@SetupObservation) {
            if (token === owner) stopped = true
        }

        // Only classifications leave this call. No paths, command names, keys or values.
        fun handled(method: String, path: String, status: Int) {
            val stage = when {
                method == "SETUP" -> Stage.SETUP
                method == "RECORD" -> Stage.RECORD
                method == "GET" && path.endsWith("/info") -> Stage.INFO
                method == "POST" && path.endsWith("/command") -> Stage.COMMAND
                else -> return
            }
            record { "$stage handler " + if (status in 200..299) "2xx" else "error" }
        }

        fun features(proposed: Int?, enabled: Int, alternate: Boolean) = record {
            val count = proposed?.coerceIn(0, 99)?.toString() ?: "absent"
            "SETUP offered=$count enabled=${enabled.coerceIn(0, 99)} altScreen=$alternate"
        }

        fun stream(type: Int, accepted: Boolean) = record {
            val stage = when (type) {
                110 -> Stage.MAIN
                111 -> Stage.CLUSTER
                in 100..103 -> Stage.AUDIO
                130 -> Stage.DATA
                else -> Stage.OTHER
            }
            "$stage stream " + if (accepted) "accepted" else "declined"
        }
    }
}
