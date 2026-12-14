package com.muteify.app.core.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayCounterTest {

    private data class Play(val trackId: Long, val positionMs: Long, val completed: Boolean, val source: String?)

    private val plays = mutableListOf<Play>()
    private val counter = PlayCounter(playedAfterMs = 30_000) { id, pos, done, source -> plays += Play(id, pos, done, source) }

    private fun item(trackId: Long, suggested: Boolean = false) = QueueItem(
        trackId = trackId, title = "t$trackId", artist = "a", artworkUrl = null, durationMs = null, suggested = suggested,
    )

    @Test
    fun `counts once after thirty seconds`() {
        val state = PlaybackState(queue = listOf(item(1)), index = 0, source = "playlist:1")
        counter.onPosition(state, 29_999)
        counter.onPosition(state, 30_000)
        counter.onPosition(state, 45_000)
        counter.onCompleted(state.copy(durationMs = 200_000))
        assertEquals(listOf(Play(1, 30_000, false, "playlist:1")), plays)
    }

    @Test
    fun `a short song counts at its end`() {
        counter.onCompleted(PlaybackState(queue = listOf(item(2)), index = 0, durationMs = 20_000))
        assertEquals(listOf(Play(2, 20_000, true, null)), plays)
    }

    @Test
    fun `repeat one counts every time round`() {
        val state = PlaybackState(queue = listOf(item(3)), index = 0, durationMs = 60_000)
        counter.onCompleted(state)
        counter.reset()
        counter.onCompleted(state)
        assertEquals(2, plays.size)
    }

    @Test
    fun `autoplay songs are not plays of the list`() {
        counter.onPosition(PlaybackState(queue = listOf(item(4, suggested = true)), index = 0, source = "playlist:1"), 31_000)
        assertEquals(listOf(Play(4, 31_000, false, null)), plays)
    }

    @Test
    fun `songs not saved yet are not counted`() {
        counter.onPosition(PlaybackState(queue = listOf(item(0)), index = 0), 31_000)
        assertEquals(emptyList<Play>(), plays)
    }
}
