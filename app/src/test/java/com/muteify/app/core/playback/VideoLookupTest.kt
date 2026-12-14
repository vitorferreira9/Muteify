package com.muteify.app.core.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VideoLookupTest {

    /** Answers from [answers] in turn; an exception in the list is thrown. */
    private class FakeResolver(vararg answers: Any?) : VideoResolver {
        private val queue = ArrayDeque(answers.toList())
        val calls = mutableListOf<Pair<Long, Set<String>>>()
        var hang = false

        override suspend fun videoFor(trackId: Long, exclude: Set<String>): String? {
            calls += trackId to exclude
            if (hang) awaitCancellation()
            return when (val next = queue.removeFirstOrNull()) {
                is Exception -> throw next
                else -> next as String?
            }
        }
    }

    private fun item(trackId: Long) = QueueItem(trackId = trackId, title = "t$trackId", artist = "a", artworkUrl = null, durationMs = null)

    @Test
    fun `a failed lookup is tried once more`() = runTest {
        val resolver = FakeResolver(RuntimeException("network"), "video")
        val lookup = VideoLookup(resolver, backgroundScope)
        assertEquals("video", lookup.resolve(item(1)))
        assertEquals(2, resolver.calls.size)
    }

    @Test
    fun `a lookup that never answers times out as a failure`() = runTest {
        val resolver = FakeResolver().apply { hang = true }
        val lookup = VideoLookup(resolver, backgroundScope, timeoutMs = 1_000)
        try {
            lookup.resolve(item(1))
            fail("expected a failure")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("timed out"))
        }
    }

    @Test
    fun `refused videos are not offered again`() = runTest {
        val resolver = FakeResolver("b")
        val lookup = VideoLookup(resolver, backgroundScope)
        assertEquals(1, lookup.refuse(1, "a"))
        assertEquals(1, lookup.refuse(1, "a"))
        assertEquals(2, lookup.refuse(1, "c"))
        lookup.resolve(item(1))
        assertEquals(setOf("a", "c"), resolver.calls.single().second)
    }

    @Test
    fun `prefetch looks up each saved track once`() = runTest {
        val resolver = FakeResolver("x", "y")
        val lookup = VideoLookup(resolver, backgroundScope)
        val unsaved = item(0).copy(videoId = "v")
        lookup.prefetch(listOf(item(1), unsaved, item(1), item(2)))
        runCurrent()
        assertEquals(listOf(1L, 2L), resolver.calls.map { it.first })
    }
}
