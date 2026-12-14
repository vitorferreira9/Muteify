package com.muteify.app.core.playback

import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.BooleanProvider
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.YouTubePlayerListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerControllerTest {

    private val dispatcher = UnconfinedTestDispatcher()

    /** Videos per track, best match first; [exclude] skips the ones that refused to play. */
    private class FakeResolver(private val videos: Map<Long, List<String>>) : VideoResolver {
        var failing = false
        val asked = mutableListOf<Pair<Long, Set<String>>>()

        override suspend fun videoFor(trackId: Long, exclude: Set<String>): String? {
            asked += trackId to exclude
            if (failing) throw RuntimeException("offline")
            return videos[trackId].orEmpty().firstOrNull { it !in exclude }
        }
    }

    /** Records what the controller asks of the embedded player. */
    private class FakePlayer : YouTubePlayer {
        val loaded = mutableListOf<String>()
        val cued = mutableListOf<String>()
        override fun loadVideo(videoId: String, startSeconds: Float) { loaded += videoId }
        override fun cueVideo(videoId: String, startSeconds: Float) { cued += videoId }
        override fun play() = Unit
        override fun pause() = Unit
        override fun nextVideo() = Unit
        override fun previousVideo() = Unit
        override fun playVideoAt(index: Int) = Unit
        override fun setLoop(loop: Boolean) = Unit
        override fun setShuffle(shuffle: Boolean) = Unit
        override fun mute() = Unit
        override fun unMute() = Unit
        override fun isMutedAsync(callback: BooleanProvider) = Unit
        override fun setVolume(volumePercent: Int) = Unit
        override fun seekTo(time: Float) = Unit
        override fun setPlaybackRate(playbackRate: PlayerConstants.PlaybackRate) = Unit
        override fun addListener(listener: YouTubePlayerListener) = true
        override fun removeListener(listener: YouTubePlayerListener) = true
    }

    private fun song(trackId: Long) =
        QueueItem(trackId = trackId, title = "t$trackId", artist = "a$trackId", artworkUrl = null, durationMs = null)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun test(
        videos: Map<Long, List<String>>,
        body: suspend TestScope.(PlayerController, FakePlayer, FakeResolver) -> Unit,
    ) = runTest(dispatcher) {
        val resolver = FakeResolver(videos)
        val controller = PlayerController(resolver)
        val player = FakePlayer()
        controller.attach(player)
        try {
            body(controller, player, resolver)
        } finally {
            controller.stop()
        }
    }

    @Test
    fun `play looks up the video and loads it`() = test(mapOf(1L to listOf("v1"))) { controller, player, _ ->
        controller.play(listOf(song(1)), 0, source = "playlist:1")
        assertEquals(listOf("v1"), player.loaded)
        assertEquals(PlayerStatus.BUFFERING, controller.state.value.status)
        controller.onStateChange(PlayerConstants.PlayerState.PLAYING)
        assertEquals(PlayerStatus.PLAYING, controller.state.value.status)
    }

    @Test
    fun `a video that refuses to play embedded is swapped for the next match`() =
        test(mapOf(1L to listOf("blocked", "ok"))) { controller, player, resolver ->
            controller.play(listOf(song(1)), 0)
            controller.onError(PlayerConstants.PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER)
            assertEquals(listOf("blocked", "ok"), player.loaded)
            assertEquals(setOf("blocked"), resolver.asked.last { it.first == 1L }.second)
        }

    @Test
    fun `a song without a video is skipped`() =
        test(mapOf(2L to listOf("v2"))) { controller, player, _ ->
            controller.play(listOf(song(1), song(2)), 0)
            assertEquals(listOf("v2"), player.loaded)
            assertEquals(1, controller.state.value.index)
            assertNotNull(controller.state.value.message)
        }

    @Test
    fun `a network failure stays on the song, paused`() =
        test(mapOf(1L to listOf("v1"))) { controller, player, resolver ->
            resolver.failing = true
            controller.play(listOf(song(1), song(2)), 0)
            testScheduler.advanceUntilIdle()
            assertEquals(emptyList<String>(), player.loaded)
            assertEquals(0, controller.state.value.index)
            assertEquals(PlayerStatus.PAUSED, controller.state.value.status)
            assertNotNull(controller.state.value.message)
        }

    @Test
    fun `the end of a song starts the next one`() =
        test(mapOf(1L to listOf("v1"), 2L to listOf("v2"))) { controller, player, _ ->
            controller.play(listOf(song(1), song(2)), 0)
            controller.onStateChange(PlayerConstants.PlayerState.PLAYING)
            controller.onStateChange(PlayerConstants.PlayerState.ENDED)
            assertEquals(listOf("v1", "v2"), player.loaded)
            assertEquals(1, controller.state.value.index)
        }

    @Test
    fun `thirty seconds of a song count as one play`() =
        test(mapOf(1L to listOf("v1"))) { controller, _, _ ->
            val plays = mutableListOf<Long>()
            controller.onPlayed = { trackId, _, _, _ -> plays += trackId }
            controller.play(listOf(song(1)), 0, source = "playlist:1")
            controller.onSecond(10f)
            assertEquals(emptyList<Long>(), plays)
            controller.onStateChange(PlayerConstants.PlayerState.PLAYING)
            controller.onSecond(31f)
            controller.onSecond(60f)
            assertEquals(listOf(1L), plays)
        }

    @Test
    fun `progress before the new video starts is not its position`() =
        test(mapOf(1L to listOf("v1"))) { controller, _, _ ->
            controller.play(listOf(song(1)), 0)
            controller.onSecond(95f)
            assertEquals(0L, controller.state.value.positionMs)
        }

    @Test
    fun `stop clears the queue`() = test(mapOf(1L to listOf("v1"))) { controller, _, _ ->
        controller.play(listOf(song(1)), 0)
        controller.stop()
        assertNull(controller.state.value.current)
        assertEquals(PlayerStatus.IDLE, controller.state.value.status)
    }
}
