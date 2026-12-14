package com.muteify.app.core.playback

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueuesTest {

    private fun song(title: String, suggested: Boolean = false, smart: Boolean = false, videoId: String? = null) =
        QueueItem(trackId = 1, title = title, artist = "Artist", artworkUrl = null, durationMs = null, videoId = videoId, suggested = suggested, smart = smart)

    private fun titles(items: List<QueueItem>) = items.map { it.title }

    @Test
    fun `play next goes right after the current song`() {
        val list = listOf(song("a"), song("b"), song("c"))
        assertEquals(listOf("a", "x", "b", "c"), titles(Queues.insert(list, 1, song("x"), next = true)))
    }

    @Test
    fun `add to queue goes after what the user queued, before suggestions`() {
        val list = listOf(song("a"), song("b"), song("s1", suggested = true), song("s2", suggested = true))
        assertEquals(listOf("a", "b", "x", "s1", "s2"), titles(Queues.insert(list, 1, song("x"), next = false)))
        assertEquals(listOf("a", "x"), titles(Queues.insert(listOf(song("a")), 1, song("x"), next = false)))
    }

    @Test
    fun `shuffle keeps the current song first and off restores the original order`() {
        val original = (1..6).map { song("$it") }
        val playing = PlaybackState(queue = original, index = 2)
        val shuffled = Queues.shuffle(playing, ShuffleMode.ON, original, Random(7))
        assertEquals("3", shuffled.current?.title)
        assertEquals(0, shuffled.index)
        assertEquals(original.toSet(), shuffled.queue.toSet())
        val off = Queues.shuffle(shuffled, ShuffleMode.OFF, original)
        assertEquals(original, off.queue)
        assertEquals(2, off.index)
    }

    @Test
    fun `turning smart shuffle into plain shuffle takes its songs out`() {
        val queue = listOf(song("a"), song("smart", smart = true), song("b"))
        val state = PlaybackState(queue = queue, index = 0, shuffleMode = ShuffleMode.SMART)
        val on = Queues.shuffle(state, ShuffleMode.ON, queue)
        assertEquals(listOf("a", "b"), titles(on.queue))
        assertEquals(ShuffleMode.ON, on.shuffleMode)
    }

    @Test
    fun `smart picks alternate radios and skip songs already queued`() {
        val queue = listOf(song("a", videoId = "va"))
        val picks = Queues.smartPicks(
            listOf(listOf(song("r1", videoId = "1"), song("A", videoId = "x")), listOf(song("q1", videoId = "2"), song("r1", videoId = "3"))),
            queue,
        )
        assertEquals(listOf("r1", "q1"), titles(picks))
        assertTrue(picks.all { it.smart && it.suggested })
    }

    @Test
    fun `smart songs go one after every few songs, at least one`() {
        val queue = (1..6).map { song("$it") }
        val picks = listOf(song("p1", smart = true), song("p2", smart = true))
        val mixed = Queues.mixSmart(PlaybackState(queue = queue, index = 0), picks, every = 2, max = 10)
        assertEquals(listOf("1", "2", "3", "p1", "4", "5", "p2", "6"), titles(mixed.queue))
        val short = Queues.mixSmart(PlaybackState(queue = queue.take(2), index = 0), picks, every = 4, max = 10)
        assertEquals(listOf("1", "2", "p1"), titles(short.queue))
    }

    @Test
    fun `move keeps the current song playing and remove shifts the index`() {
        val queue = listOf(song("a"), song("b"), song("c"))
        val moved = Queues.move(PlaybackState(queue = queue, index = 1), 1, 2)!!
        assertEquals(listOf("a", "c", "b"), titles(moved.queue))
        assertEquals("b", moved.current?.title)
        assertNull(Queues.move(PlaybackState(queue = queue, index = 1), 0, 0))
        val removed = Queues.remove(PlaybackState(queue = queue, index = 2), 0)!!
        assertEquals("c", removed.current?.title)
        assertNull(Queues.remove(PlaybackState(queue = queue, index = 2), 2))
    }

    @Test
    fun `autoplay skips the seed, songs already queued and repeats`() {
        val queue = listOf(song("a", videoId = "va"))
        val related = listOf(
            song("seed", videoId = "seed"),
            song("A", videoId = "other"),
            song("b", videoId = "va"),
            song("c", videoId = "vc"),
            song("C", videoId = "vc2"),
            song("d", videoId = "vd"),
        )
        assertEquals(listOf("c", "d"), titles(Queues.autoplayPicks(related, queue, "seed", max = 5)))
        assertEquals(listOf("c"), titles(Queues.autoplayPicks(related, queue, "seed", max = 1)))
    }

    @Test
    fun `upcoming goes round only with repeat all`() {
        val queue = listOf(song("a"), song("b"), song("c"))
        assertEquals(listOf("c"), titles(Queues.upcoming(PlaybackState(queue = queue, index = 1), 2)))
        val repeating = PlaybackState(queue = queue, index = 2, repeat = RepeatMode.ALL)
        assertEquals(listOf("a", "b"), titles(Queues.upcoming(repeating, 2)))
    }
}
