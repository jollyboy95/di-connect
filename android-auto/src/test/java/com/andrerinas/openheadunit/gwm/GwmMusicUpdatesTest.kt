package com.andrerinas.openheadunit.gwm

import android.os.Looper
import com.andrerinas.openheadunit.aap.protocol.proto.MediaPlayback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
// The scheduler test does not use TLS or require a native SSL provider.
@ConscryptMode(ConscryptMode.Mode.OFF)
@LooperMode(LooperMode.Mode.PAUSED)
class GwmMusicUpdatesTest {
    @Test fun rapidTrackChangesAreNotReplacedByPlaybackStatus() {
        val state = GwmMusicState
        val recorded = mutableListOf<GwmMusicState.Snapshot>()
        state.clear()
        val stop = state.observe { recorded += it }
        try {
            state.onMetadata(track("One", "Artist one"))
            drainMain()
            assertEquals("One", recorded.last().title)
            state.onStatus(playingAt(21))
            state.onMetadata(track("Two", "Artist two"))
            state.onStatus(playingAt(3))
            state.onMetadata(track("Three", "Artist three"))
            assertNull(state.current.positionMillis)
            state.onStatus(playingAt(2))
            drainMain()
            assertEquals("Three", recorded.last().title)
            assertEquals("Artist three", recorded.last().artist)
            assertEquals(2_000L, recorded.last().positionMillis)
            assertTrue(recorded.last().playing)
            assertNull(recorded.last().artwork)
        } finally {
            stop()
            state.clear()
            drainMain()
        }
    }

    @Test fun queuedNotificationsReadLatestStateAndDisconnectClearsTheCard() {
        val state = GwmMusicState
        val titles = mutableListOf<String?>()
        state.clear()
        val stop = state.observe { titles += it.title }
        try {
            drainMain()
            titles.clear()
            state.onMetadata(track("Old", "Artist"))
            state.onStatus(playingAt(18))
            state.onMetadata(track("Current", "Artist"))
            drainMain()
            assertTrue(titles.isNotEmpty())
            assertTrue(titles.all { it == "Current" })
            state.clear()
            drainMain()
            assertNull(titles.last())
            assertFalse(state.current.hasTrack)
            assertFalse(state.current.playing)
        } finally {
            stop()
            state.clear()
            drainMain()
        }
    }

    @Test fun releasingObserverCancelsItsQueuedInitialNotification() {
        val state = GwmMusicState
        var calls = 0
        val stop = state.observe { calls++ }
        stop()
        drainMain()
        assertEquals(0, calls)
    }

    private fun track(title: String, artist: String) =
        MediaPlayback.MediaMetaData.newBuilder().setSong(title).setArtist(artist).build()

    private fun playingAt(seconds: Int) = MediaPlayback.MediaPlaybackStatus.newBuilder()
        .setState(MediaPlayback.MediaPlaybackStatus.State.PLAYING).setPlaybackSeconds(seconds).build()

    private fun drainMain() = shadowOf(Looper.getMainLooper()).idle()
}
