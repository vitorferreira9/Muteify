package com.muteify.app.core.playback

import com.muteify.app.data.matching.MatchingService
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A track waiting to play; the YouTube video is looked up only when its turn comes. */
data class QueueItem(
    val trackId: Long,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationMs: Long?,
)

enum class PlayerStatus { IDLE, RESOLVING, BUFFERING, PLAYING, PAUSED }

enum class RepeatMode { OFF, ALL, ONE }

data class PlaybackState(
    val queue: List<QueueItem> = emptyList(),
    val index: Int = -1,
    val status: PlayerStatus = PlayerStatus.IDLE,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val message: String? = null,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    /** Playlist the queue came from, so its screen can show play/pause for it. */
    val sourceId: Long? = null,
    /** Increases with every new queue; the UI opens Now Playing when it changes. */
    val session: Int = 0,
) {
    val current: QueueItem? get() = queue.getOrNull(index)
    val hasNext: Boolean get() = index < queue.lastIndex || (repeat == RepeatMode.ALL && queue.isNotEmpty())
    val isPlaying: Boolean get() = status == PlayerStatus.PLAYING || status == PlayerStatus.BUFFERING
}

/**
 * Queue and state for the official YouTube embedded player. The player itself lives in a
 * view owned by the activity; it is attached here when ready and detached when the view is
 * released. Playback stops with the screen, as YouTube's embed terms require.
 */
class PlayerController(private val matching: MatchingService) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var player: YouTubePlayer? = null
    private var videoId: String? = null
    private var resolveJob: Job? = null
    /** Set when a play request arrives before the player view is ready. */
    private var autoplayPending = false
    /** Automatic resumes after a renderer crash; reset once a track is playing. */
    private var crashRetries = 0
    /**
     * True once the video loaded for the current track reports PLAYING. Until then progress
     * events still come from the previous video and must not become this track's position.
     */
    private var currentStarted = false
    /** Videos that refused to play embedded, per track, so another match is tried. */
    private val refused = mutableMapOf<Long, MutableSet<String>>()

    /** Queue order before shuffling, so turning shuffle off restores it. */
    private var originalQueue: List<QueueItem> = emptyList()

    fun play(queue: List<QueueItem>, startIndex: Int, sourceId: Long? = null) {
        if (queue.isEmpty()) return
        val start = startIndex.coerceIn(queue.indices)
        val old = _state.value
        originalQueue = queue
        _state.value = PlaybackState(
            queue = queue,
            index = start,
            shuffle = false,
            repeat = old.repeat,
            sourceId = sourceId,
            session = old.session + 1,
        )
        if (old.shuffle) toggleShuffle()
        load(autoplay = true)
    }

    /** Shuffles what comes after the current track; turning it off restores the original order. */
    fun toggleShuffle() {
        _state.update { s ->
            val current = s.current ?: return@update s.copy(shuffle = !s.shuffle)
            if (!s.shuffle) {
                val rest = s.queue.filterIndexed { i, _ -> i != s.index }.shuffled()
                s.copy(queue = listOf(current) + rest, index = 0, shuffle = true)
            } else {
                s.copy(queue = originalQueue, index = originalQueue.indexOf(current).coerceAtLeast(0), shuffle = false)
            }
        }
    }

    fun cycleRepeat() {
        _state.update {
            it.copy(repeat = when (it.repeat) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            })
        }
    }

    fun toggle() {
        val p = player
        when (_state.value.status) {
            PlayerStatus.PLAYING, PlayerStatus.BUFFERING -> p?.pause()
            PlayerStatus.PAUSED -> if (p != null && videoId != null) p.play() else load(autoplay = true)
            PlayerStatus.IDLE -> if (_state.value.current != null) load(autoplay = true)
            PlayerStatus.RESOLVING -> Unit
        }
    }

    fun next() {
        val s = _state.value
        if (!s.hasNext) return
        _state.update { it.copy(index = (it.index + 1) % it.queue.size, positionMs = 0, durationMs = 0, message = null) }
        load(autoplay = true)
    }

    /** Restarts the song when past its first seconds, as most players do. */
    fun previous() {
        val s = _state.value
        if (s.positionMs > RESTART_THRESHOLD_MS || s.index == 0) {
            seekTo(0)
            return
        }
        _state.update { it.copy(index = it.index - 1, positionMs = 0, durationMs = 0, message = null) }
        load(autoplay = true)
    }

    fun skipTo(index: Int) {
        if (index !in _state.value.queue.indices) return
        _state.update { it.copy(index = index, positionMs = 0, durationMs = 0, message = null) }
        load(autoplay = true)
    }

    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs / 1000f)
        _state.update { it.copy(positionMs = positionMs) }
    }

    fun stop() {
        resolveJob?.cancel()
        player?.pause()
        videoId = null
        autoplayPending = false
        _state.value = PlaybackState()
    }

    private fun load(autoplay: Boolean) {
        val item = _state.value.current ?: return
        resolveJob?.cancel()
        videoId = null
        currentStarted = false
        _state.update { it.copy(status = PlayerStatus.RESOLVING, positionMs = 0, durationMs = 0) }
        resolveJob = scope.launch {
            val id = matching.videoFor(item.trackId, refused[item.trackId].orEmpty())
            if (_state.value.current?.trackId != item.trackId) return@launch
            if (id == null) {
                skipUnplayable("\"${item.title}\" não foi encontrada no YouTube Music.")
                return@launch
            }
            videoId = id
            val p = player
            if (p == null) {
                // The view is created with the first queue; attach() starts the video.
                autoplayPending = autoplay
                _state.update { it.copy(status = if (autoplay) PlayerStatus.BUFFERING else PlayerStatus.PAUSED) }
            } else if (autoplay) {
                p.loadVideo(id, 0f)
                _state.update { it.copy(status = PlayerStatus.BUFFERING) }
            } else {
                p.cueVideo(id, 0f)
                _state.update { it.copy(status = PlayerStatus.PAUSED) }
            }
        }
    }

    private fun skipUnplayable(message: String) {
        // Not hasNext: with repeat-all a queue of unplayable tracks would loop forever.
        if (_state.value.index < _state.value.queue.lastIndex) {
            _state.update { it.copy(index = it.index + 1, positionMs = 0, durationMs = 0, message = message) }
            load(autoplay = true)
        } else {
            _state.update { it.copy(status = PlayerStatus.PAUSED, message = message) }
        }
    }

    // ---- Calls from the player view ----

    fun attach(youTubePlayer: YouTubePlayer) {
        player = youTubePlayer
        val id = videoId ?: return
        if (autoplayPending) {
            autoplayPending = false
            youTubePlayer.loadVideo(id, _state.value.positionMs / 1000f)
            _state.update { it.copy(status = PlayerStatus.BUFFERING) }
            return
        }
        // Recreated view (rotation, new window): continue where the old one stopped, paused.
        youTubePlayer.cueVideo(id, _state.value.positionMs / 1000f)
        _state.update { it.copy(status = PlayerStatus.PAUSED) }
    }

    /** The view holding [youTubePlayer] is gone; ignored if a newer player is attached. */
    fun detach(youTubePlayer: YouTubePlayer) {
        if (player !== youTubePlayer) return
        player = null
        if (_state.value.isPlaying) _state.update { it.copy(status = PlayerStatus.PAUSED) }
    }

    /** WebView's renderer died; a new view is being built and will cue the same video. */
    fun onPlayerCrashed() {
        player = null
        // Resume on its own once per track; a second crash on the same track waits for the user.
        if (_state.value.isPlaying && crashRetries < MAX_CRASH_RETRIES) {
            crashRetries++
            autoplayPending = true
            _state.update { it.copy(status = PlayerStatus.BUFFERING) }
        } else {
            autoplayPending = false
            _state.update { it.copy(status = PlayerStatus.PAUSED, message = "O player do YouTube reiniciou. Toque em tocar para continuar.") }
        }
    }

    fun onStateChange(state: PlayerConstants.PlayerState) {
        if (videoId == null) return
        when (state) {
            PlayerConstants.PlayerState.PLAYING -> {
                crashRetries = 0
                currentStarted = true
                _state.update { it.copy(status = PlayerStatus.PLAYING, message = null) }
            }
            PlayerConstants.PlayerState.PAUSED -> _state.update { it.copy(status = PlayerStatus.PAUSED) }
            PlayerConstants.PlayerState.BUFFERING -> _state.update { it.copy(status = PlayerStatus.BUFFERING) }
            PlayerConstants.PlayerState.ENDED -> when {
                _state.value.repeat == RepeatMode.ONE -> {
                    player?.seekTo(0f)
                    player?.play()
                }
                _state.value.hasNext -> next()
                else -> _state.update { it.copy(status = PlayerStatus.PAUSED, positionMs = 0) }
            }
            else -> Unit
        }
    }

    fun onSecond(second: Float) {
        if (currentStarted) _state.update { it.copy(positionMs = (second * 1000).toLong()) }
    }

    fun onDuration(seconds: Float) {
        if (currentStarted && seconds > 0) _state.update { it.copy(durationMs = (seconds * 1000).toLong()) }
    }

    fun onError(error: PlayerConstants.PlayerError) {
        val item = _state.value.current ?: return
        val id = videoId ?: return
        when (error) {
            // The owner blocked embedding or the video is gone: try the next best match.
            PlayerConstants.PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER,
            PlayerConstants.PlayerError.VIDEO_NOT_FOUND,
            -> {
                val tried = refused.getOrPut(item.trackId) { mutableSetOf() }
                tried += id
                if (tried.size > MAX_ALTERNATIVES) {
                    skipUnplayable("\"${item.title}\" não pode tocar no player do YouTube.")
                } else {
                    load(autoplay = true)
                }
            }
            else -> skipUnplayable("Erro do player do YouTube ao tocar \"${item.title}\".")
        }
    }

    private companion object {
        const val RESTART_THRESHOLD_MS = 3_000L
        const val MAX_ALTERNATIVES = 3
        const val MAX_CRASH_RETRIES = 1
    }
}
