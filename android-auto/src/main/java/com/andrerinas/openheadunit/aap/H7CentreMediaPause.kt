package com.andrerinas.openheadunit.aap

/** One explicit pause per reported playing episode while the centre display is confirmed off. */
internal class H7CentreMediaPause {
    private var centreOff = false
    private var playing = false
    private var sent = false

    @Synchronized
    fun onDisplay(confirmedOff: Boolean, connected: Boolean): Boolean {
        centreOff = confirmedOff
        if (!centreOff) sent = false
        return takePause(connected)
    }

    @Synchronized
    fun onPlayback(playingNow: Boolean, connected: Boolean): Boolean {
        playing = playingNow
        if (!playing) sent = false
        return takePause(connected)
    }

    @Synchronized
    fun resetSession() {
        playing = false
        sent = false
    }

    private fun takePause(connected: Boolean): Boolean {
        if (!connected || !centreOff || !playing || sent) return false
        sent = true
        return true
    }
}
