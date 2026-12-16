package com.muteify.app.feature.podcast

import com.muteify.app.core.playback.PlaybackContext
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.VideoResolver
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteAlbum
import com.muteify.app.domain.catalog.RemoteAlbumPage
import com.muteify.app.domain.catalog.RemoteArtist
import com.muteify.app.domain.catalog.RemoteArtistPage
import com.muteify.app.domain.catalog.RemoteCharts
import com.muteify.app.domain.catalog.RemoteEpisode
import com.muteify.app.domain.catalog.RemoteEpisodes
import com.muteify.app.domain.catalog.RemoteGenre
import com.muteify.app.domain.catalog.RemotePlaylist
import com.muteify.app.domain.catalog.RemotePodcast
import com.muteify.app.domain.catalog.RemotePodcastPage
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.catalog.SearchKind
import com.muteify.app.feature.artist.RemotePage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PodcastViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private fun episode(id: String) = RemoteEpisode(id, "ep $id", null, null, 60_000, null)

    private val podcast = RemotePodcast("pod", "Podcast", "Host", "cover")

    /** Only the podcast calls; the rest of the catalog is not used by this screen. */
    private open class FakeCatalog : MusicCatalog {
        var page: suspend () -> RemotePodcastPage = { error("no page") }
        var more: suspend (String) -> RemoteEpisodes = { error("no more") }
        override suspend fun podcast(browseId: String) = page()
        override suspend fun moreEpisodes(token: String) = more(token)
        override suspend fun radio(videoId: String): List<RemoteSong> = TODO()
        override suspend fun search(query: String, kind: SearchKind): List<RemoteSong> = TODO()
        override suspend fun searchArtists(query: String): List<RemoteArtist> = TODO()
        override suspend fun searchAlbums(query: String): List<RemoteAlbum> = TODO()
        override suspend fun artist(browseId: String): RemoteArtistPage = TODO()
        override suspend fun album(browseId: String): RemoteAlbumPage = TODO()
        override suspend fun playlistSongs(browseId: String): List<RemoteSong> = TODO()
        override suspend fun playlist(playlistId: String, maxPages: Int): RemotePlaylist = TODO()
        override suspend fun song(videoId: String): RemoteSong? = TODO()
        override suspend fun genres(language: String): List<RemoteGenre> = TODO()
        override suspend fun charts(country: String, language: String): RemoteCharts = TODO()
        override suspend fun searchPodcasts(query: String): List<RemotePodcast> = TODO()
        override suspend fun popularPodcasts(): List<RemotePodcast> = TODO()
    }

    private val noVideos = object : VideoResolver {
        override suspend fun videoFor(trackId: Long, exclude: Set<String>): String? = null
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun loaded(vm: PodcastViewModel) = (vm.page.value as RemotePage.Loaded).page

    @Test
    fun `opens with the podcast's episodes`() = runTest(dispatcher) {
        val catalog = FakeCatalog().apply { page = { RemotePodcastPage(podcast, null, listOf(episode("1")), null) } }
        val vm = PodcastViewModel(catalog, PlayerController(noVideos), "pod")
        assertEquals(listOf("1"), loaded(vm).episodes.map { it.videoId })
    }

    @Test
    fun `a failed load shows an error and can be retried`() = runTest(dispatcher) {
        val catalog = FakeCatalog()
        val vm = PodcastViewModel(catalog, PlayerController(noVideos), "pod")
        assertTrue(vm.page.value is RemotePage.Failed)
        catalog.page = { RemotePodcastPage(podcast, null, listOf(episode("1")), null) }
        vm.load()
        assertTrue(vm.page.value is RemotePage.Loaded)
    }

    @Test
    fun `older episodes are added once, without repeats`() = runTest(dispatcher) {
        val answer = CompletableDeferred<RemoteEpisodes>()
        var asked = 0
        val catalog = FakeCatalog().apply {
            page = { RemotePodcastPage(podcast, null, listOf(episode("1"), episode("2")), "next") }
            more = { asked++; answer.await() }
        }
        val vm = PodcastViewModel(catalog, PlayerController(noVideos), "pod")
        vm.loadMore()
        vm.loadMore() // still loading: not asked again
        assertTrue(vm.loadingMore.value)
        answer.complete(RemoteEpisodes(listOf(episode("2"), episode("3")), null))
        assertEquals(1, asked)
        assertFalse(vm.loadingMore.value)
        assertEquals(listOf("1", "2", "3"), loaded(vm).episodes.map { it.videoId })
        assertEquals(null, loaded(vm).more)
    }

    @Test
    fun `a failed load of older episodes keeps the list`() = runTest(dispatcher) {
        val catalog = FakeCatalog().apply {
            page = { RemotePodcastPage(podcast, null, listOf(episode("1")), "next") }
        }
        val vm = PodcastViewModel(catalog, PlayerController(noVideos), "pod")
        vm.loadMore()
        assertEquals(listOf("1"), loaded(vm).episodes.map { it.videoId })
        assertEquals("next", loaded(vm).more)
        assertFalse(vm.loadingMore.value)
    }

    @Test
    fun `an episode plays alone, from the podcast`() = runTest(dispatcher) {
        val catalog = FakeCatalog().apply { page = { RemotePodcastPage(podcast, null, listOf(episode("1"), episode("2")), null) } }
        val player = PlayerController(noVideos)
        val vm = PodcastViewModel(catalog, player, "pod")
        vm.play(episode("2"))
        val state = player.state.value
        assertEquals(1, state.queue.size)
        assertTrue(state.current!!.episode)
        assertEquals("2", state.current!!.videoId)
        assertEquals(PlaybackContext(PlaybackContext.Kind.PODCAST, "Podcast"), state.context)
        player.stop()
    }
}
