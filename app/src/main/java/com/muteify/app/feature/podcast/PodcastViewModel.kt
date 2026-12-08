package com.muteify.app.feature.podcast

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.playback.PlaybackContext
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteEpisode
import com.muteify.app.domain.catalog.RemotePodcastPage
import com.muteify.app.feature.artist.RemotePage
import com.muteify.app.feature.artist.loadPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A podcast's page: its episodes, newest first, with older ones loaded as the list ends. */
class PodcastViewModel(
    private val catalog: MusicCatalog,
    private val player: PlayerController,
    private val browseId: String,
) : ViewModel() {
    private val _page = MutableStateFlow<RemotePage<RemotePodcastPage>>(RemotePage.Loading)
    val page: StateFlow<RemotePage<RemotePodcastPage>> = _page.asStateFlow()

    private val _loadingMore = MutableStateFlow(false)
    val loadingMore: StateFlow<Boolean> = _loadingMore.asStateFlow()

    val playback = player.state
    val source = PlaybackSource.podcast(browseId)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { loadPage(_page) { catalog.podcast(browseId) } }
    }

    /** Adds the next, older episodes; a failure leaves the list as it is, to try again later. */
    fun loadMore() {
        val current = (_page.value as? RemotePage.Loaded)?.page ?: return
        val token = current.more ?: return
        if (_loadingMore.value) return
        _loadingMore.value = true
        viewModelScope.launch {
            runCatchingCancellable { catalog.moreEpisodes(token) }.onSuccess { more ->
                _page.update { page ->
                    val loaded = (page as? RemotePage.Loaded)?.page ?: return@update page
                    RemotePage.Loaded(
                        loaded.copy(
                            episodes = (loaded.episodes + more.episodes).distinctBy { it.videoId },
                            more = more.more,
                        ),
                    )
                }
            }
            _loadingMore.value = false
        }
    }

    /** Plays [episode] alone: a podcast does not roll on into the next one. */
    fun play(episode: RemoteEpisode) {
        val page = (_page.value as? RemotePage.Loaded)?.page ?: return
        player.play(
            listOf(queueItem(episode, page)),
            0,
            source,
            PlaybackContext(PlaybackContext.Kind.PODCAST, page.podcast.title),
        )
    }

    fun queueItem(episode: RemoteEpisode, page: RemotePodcastPage): QueueItem = QueueItem(
        trackId = 0,
        title = episode.title,
        artist = page.podcast.title,
        artworkUrl = page.podcast.thumbnailUrl ?: episode.thumbnailUrl,
        durationMs = episode.durationMs,
        videoId = episode.videoId,
        episode = true,
    )
}
