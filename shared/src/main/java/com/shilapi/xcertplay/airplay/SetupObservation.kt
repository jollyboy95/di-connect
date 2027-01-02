// SPDX-License-Identifier: AGPL-3.0-only
package com.shilapi.xcertplay.airplay

/** Manual parked comparison only. No logging, storage, vehicle reads or protocol decisions. */
class SetupObservation internal constructor(private val elapsed: () -> Long) {
    companion object {
        val local = SetupObservation { android.os.SystemClock.elapsedRealtime() }
        const val RETENTION_MS = 300_000L
        private val known = listOf("hevc", "iAPChannel", "viewAreas", "altScreen", "cornerMasks",
            "mainBuffered", "videoPlayback")
        private const val WINDOW_MS = 60_000L
    }

    private enum class Stage { INFO, SETUP, RECORD, COMMAND, MAIN, CLUSTER, AUDIO, DATA, OTHER }
    private var token: Any? = null
    private var started = 0L
    private var acceptedAfter = 0L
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
        acceptedAfter = System.nanoTime()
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

    // Bind eligibility to this arm and the existing accept timestamp. A TCP or /info
    // probe cannot consume the one shot. No endpoint or session object is retained.
    @Synchronized internal fun candidate(internalPeer: Boolean, acceptedAtNanos: Long): Ticket? {
        if (internalPeer || token == null || claimed || acceptedAtNanos - acceptedAfter <= 0L ||
            age() !in 0L until WINDOW_MS) return null
        return Ticket(token!!)
    }

    inner class Ticket internal constructor(private val owner: Any) {
        private var selected = false
        private var ended = false
        private var infoOk: Boolean? = null
        private var wholeTeardown: Boolean? = null

        private fun current() = token === owner && !ended && !stopped && age() in 0L until WINDOW_MS

        internal fun setup() = synchronized(this@SetupObservation) {
            if (current() && !claimed) {
                claimed = true
                selected = true
                infoOk?.let { lines.add(if (it) "INFO handler 2xx" else "INFO handler error") }
            }
        }

        private inline fun record(line: () -> String) = synchronized(this@SetupObservation) {
            if (selected && current() && lines.size < 32) lines.add(line())
        }

        internal fun end() = synchronized(this@SetupObservation) {
            ended = true
            if (token === owner && selected) stopped = true
        }

        internal fun teardown(whole: Boolean) = synchronized(this@SetupObservation) {
            if (selected && current()) wholeTeardown = whole
        }

        internal fun handled(method: String, path: String, status: Int) = synchronized(this@SetupObservation) {
            if (!current()) return@synchronized
            val ok = status in 200..299
            val outcome = if (ok) "2xx" else "error"
            if (method == "TEARDOWN") {
                val whole = wholeTeardown
                wholeTeardown = null
                val scope = when (whole) { true -> "whole"; false -> "partial"; null -> "unknown" }
                record { "TEARDOWN $scope handler $outcome" }
                if (whole == true) end()
                return@synchronized
            }
            val stage = when {
                method == "SETUP" -> Stage.SETUP
                method == "RECORD" -> Stage.RECORD
                method == "GET" && path.endsWith("/info") -> Stage.INFO
                method == "POST" && path.endsWith("/command") -> Stage.COMMAND
                else -> return@synchronized
            }
            if (stage == Stage.INFO && !claimed) infoOk = ok
            record { "$stage handler $outcome" }
        }

        // Never interpolate a peer value or call its toString. Bound work even for a malformed list.
        private fun summary(items: List<*>?): String {
            if (items == null) return "absent"
            var unknown = 0
            val found = linkedSetOf<String>()
            for (i in 0 until minOf(items.size, 64)) {
                val item = items[i] as? String
                val name = known.firstOrNull { it == item }
                if (name == null) unknown++ else found.add(name)
            }
            return "${items.size.coerceAtMost(99)} [${found.joinToString()}] other=$unknown" +
                if (items.size > 64) " (first 64)" else ""
        }

        internal fun features(proposed: List<*>?, enabled: List<String>) = record {
            "SETUP offered=${summary(proposed)} enabled=${summary(enabled)}"
        }

        internal fun stream(type: Int, accepted: Boolean) = record {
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
