package com.andrerinas.openheadunit.aap

/**
 * In-memory observations only. A display broadcast does not prove ignition or door state.
 * Relative timing and booleans only: no phone, playback content, or vehicle identifiers.
 */
internal class AaExitAudioEvidence {
    enum class Event { SESSION_START, SESSION_END, SCREEN_OFF, SCREEN_ON, POWER_DISCONNECTED, SHUTDOWN, PAUSE_REQUESTED }
    private data class Sample(val event: Event, val atMs: Long, val connected: Boolean, val playing: Boolean?)
    private val recent = ArrayDeque<Sample>(LIMIT)

    @Synchronized
    fun record(event: Event, atMs: Long, connected: Boolean, playing: Boolean?) {
        if (atMs < 0 || recent.lastOrNull()?.let { it.atMs > atMs } == true) return
        if (recent.size == LIMIT) recent.removeFirst()
        recent.addLast(Sample(event, atMs, connected, playing))
    }

    @Synchronized
    fun report(): String {
        val first = recent.firstOrNull() ?: return "no observations"
        return recent.joinToString(" | ") {
            val playing = when (it.playing) {
                true -> "yes"
                false -> "no"
                null -> "unknown"
            }
            "+${it.atMs - first.atMs}ms ${it.event.name} connected=${it.connected} playing=$playing"
        }
    }

    companion object {
        private const val LIMIT = 16
        val current = AaExitAudioEvidence()
    }
}
