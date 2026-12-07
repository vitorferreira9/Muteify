package com.muteify.app.core.playback

import android.os.SystemClock
import android.util.Log
import com.muteify.app.data.matching.MatchingService
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * A track waiting to play; the YouTube video is looked up only when its turn comes. [uid]
 * tells apart two entries of the same track, so the queue can be reordered and edited.
 *
 * A [suggested] song was added by autoplay: it joins the library only when it plays, so
 * until then [trackId] is 0 and [videoId] says what to play.
 */
data class QueueItem(
    val trackId: Long,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationMs: Long?,
    val uid: Long = nextUid.incrementAndGet(),
    val videoId: String? = null,
    val suggested: Boolean = false,
) {
    /** Saved in the library; a suggestion is not until its turn comes. */
    val isSaved: Boolean get() = trackId > 0

    private companion object {
        val nextUid = AtomicLong()
    }
}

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
    /** Where the queue came from ([PlaybackSource]), so only that list marks what plays. */
    val source: String? = null,
    /** Increases with every new queue; the UI opens Now Playing when it changes. */
    val session: Int = 0,
    /** Increases when Now Playing should open without a new queue (see [PlayerController.play]). */
    val expandRequest: Int = 0,
    /** Sleep timer: when to pause, in [SystemClock.elapsedRealtime] milliseconds. */
    val sleepAt: Long? = null,
    /** Sleep timer set to pause when the current song ends. */
    val sleepAtEndOfTrack: Boolean = false,
) {
    val sleepTimerOn: Boolean get() = sleepAt != null || sleepAtEndOfTrack

    val current: QueueItem? get() = queue.getOrNull(index)
    val hasNext: Boolean get() = index < queue.lastIndex || (repeat == RepeatMode.ALL && queue.isNotEmpty())
    val isPlaying: Boolean get() = status == PlayerStatus.PLAYING || status == PlayerStatus.BUFFERING

    /** Whether the queue came from [source] (paused counts too). */
    fun isFrom(source: String): Boolean = this.source == source && current != null

    /** Whether library track [trackId] is the current song of a queue from [source]. */
    fun isCurrent(source: String, trackId: Long): Boolean = isFrom(source) && current?.trackId == trackId
}

/**
 * Queue and state for the official YouTube embedded player. The player itself lives in a
 * view owned by the activity; it is attached here when ready and detached when the view is
 * released. [PlaybackService] mirrors this state so music keeps playing with the screen off.
 */
class PlayerController(private val matching: MatchingService) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var player: YouTubePlayer? = null
    private var videoId: String? = null
    private var resolveJob: Job? = null
    private var prefetchJob: Job? = null
    private var startWatchJob: Job? = null
    /** Shows a mid-song stall as loading only once it lasts; see [onStateChange]. */
    private var stallJob: Job? = null
    /** Queue entry for which the stuck player was already rebuilt once. */
    private var rebuiltFor: Long? = null

    /**
     * Set by the player view's owner: throw the current player away and build a new one. Used
     * when a video never starts, see [watchStart].
     */
    var onPlayerStuck: () -> Unit = {}
    private var loadStartedAt = 0L

    /**
     * Called once per queue entry that was really listened to: after [PLAYED_AFTER_MS], or
     * at its end when shorter. Feeds the play history.
     */
    var onPlayed: (trackId: Long, positionMs: Long, completed: Boolean, source: String?) -> Unit = { _, _, _, _ -> }
    /** Queue entry already counted by [onPlayed]. */
    private var countedUid: Long? = null

    /** Called when a queue starts, while the app is on screen; starts the playback service. */
    var onActive: () -> Unit = {}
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

    /** Where autoplay finds songs to keep playing after the queue; null turns it off. */
    var autoplay: AutoplaySource? = null
    private var extendJob: Job? = null
    private var sleepJob: Job? = null
    /** Video the last suggestions came from, so the same radio is not asked for twice. */
    private var extendedFrom: String? = null

    /**
     * Starts [queue] at [startIndex]. Tapping the song that is already playing from the same
     * [source] does not restart it: it resumes if paused and opens Now Playing.
     */
    fun play(queue: List<QueueItem>, startIndex: Int, source: String? = null) {
        if (queue.isEmpty()) return
        val start = startIndex.coerceIn(queue.indices)
        val old = _state.value
        val current = old.current
        if (source != null && old.source == source && current != null && sameSong(current, queue[start])) {
            resume()
            _state.update { it.copy(expandRequest = it.expandRequest + 1) }
            return
        }
        originalQueue = queue
        extendJob?.cancel()
        extendedFrom = null
        _state.value = PlaybackState(
            queue = queue,
            index = start,
            shuffle = false,
            repeat = old.repeat,
            source = source,
            session = old.session + 1,
            expandRequest = old.expandRequest,
            sleepAt = old.sleepAt,
            sleepAtEndOfTrack = old.sleepAtEndOfTrack,
        )
        if (old.shuffle) toggleShuffle()
        load(autoplay = true)
        onActive()
    }

    /** Pauses after [minutes]; replaces any timer already set. */
    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        val at = SystemClock.elapsedRealtime() + minutes * 60_000L
        _state.update { it.copy(sleepAt = at, sleepAtEndOfTrack = false) }
        sleepJob = scope.launch {
            delay(at - SystemClock.elapsedRealtime())
            _state.update { it.copy(sleepAt = null) }
            pause()
        }
    }

    /** Pauses when the song playing now ends, instead of going on to the next one. */
    fun sleepAtEndOfTrack() {
        sleepJob?.cancel()
        _state.update { it.copy(sleepAt = null, sleepAtEndOfTrack = true) }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        _state.update { it.copy(sleepAt = null, sleepAtEndOfTrack = false) }
    }

    /** Puts [item] right after the song playing now; with nothing playing, plays it. */
    fun playNext(item: QueueItem) = enqueue(item, next = true)

    /**
     * Adds [item] after what the user queued, before autoplay's suggestions, as Spotify's
     * "Add to queue" does; with nothing playing, plays it.
     */
    fun addToQueue(item: QueueItem) = enqueue(item, next = false)

    private fun enqueue(item: QueueItem, next: Boolean) {
        val s = _state.value
        val current = s.current
        if (current == null) {
            play(listOf(item), 0)
            return
        }
        fun insert(list: List<QueueItem>, from: Int): List<QueueItem> {
            val at = if (next) {
                from
            } else {
                (from..list.lastIndex).firstOrNull { list[it].suggested } ?: list.size
            }
            return list.toMutableList().apply { add(at.coerceIn(0, size), item) }
        }
        _state.update { it.copy(queue = insert(it.queue, it.index + 1)) }
        val inOriginal = originalQueue.indexOfFirst { it.uid == current.uid }
        originalQueue = insert(originalQueue, inOriginal + 1)
        prefetchUpcoming()
    }

    /** Shuffles what comes after the current track; turning it off restores the original order. */
    fun toggleShuffle() {
        _state.update { s ->
            val current = s.current ?: return@update s.copy(shuffle = !s.shuffle)
            if (!s.shuffle) {
                val rest = s.queue.filterIndexed { i, _ -> i != s.index }.shuffled()
                s.copy(queue = listOf(current) + rest, index = 0, shuffle = true)
            } else {
                s.copy(queue = originalQueue, index = originalQueue.indexOfFirst { it.uid == current.uid }.coerceAtLeast(0), shuffle = false)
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

    /** Plays if paused; does nothing while already playing (media buttons, lock screen). */
    fun resume() {
        if (!_state.value.isPlaying) toggle()
    }

    fun pause() {
        if (_state.value.isPlaying) player?.pause()
    }

    fun next() {
        val s = _state.value
        if (!s.hasNext) return
        _state.update { it.copy(index = (it.index + 1) % it.queue.size, positionMs = 0, durationMs = 0, message = null) }
        load(autoplay = true)
    }

    /** Restarts the song when past its first seconds, as most players do. */
    /**
     * Previous song; past the first seconds the button restarts the current one instead.
     * [restartFirst] false (the mini player's swipe) always goes back a song.
     */
    fun previous(restartFirst: Boolean = true) {
        val s = _state.value
        if ((restartFirst && s.positionMs > RESTART_THRESHOLD_MS) || s.index == 0) {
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

    /** Moves a queue entry; the current track keeps playing wherever it ends up. */
    fun moveInQueue(from: Int, to: Int) {
        _state.update { s ->
            if (from !in s.queue.indices || to !in s.queue.indices || from == to) return@update s
            val current = s.current
            val queue = s.queue.toMutableList().apply { add(to, removeAt(from)) }
            // Without shuffle the edited order is the order to come back to.
            if (!s.shuffle) originalQueue = queue
            s.copy(queue = queue, index = queue.indexOfFirst { it.uid == current?.uid }.coerceAtLeast(0))
        }
        prefetchUpcoming()
    }

    /** Removes an upcoming or past entry; the current track cannot be removed while playing. */
    fun removeFromQueue(index: Int) {
        _state.update { s ->
            if (index !in s.queue.indices || index == s.index) return@update s
            val removed = s.queue[index]
            originalQueue = originalQueue.filter { it.uid != removed.uid }
            val queue = s.queue.filterIndexed { i, _ -> i != index }
            s.copy(queue = queue, index = if (index < s.index) s.index - 1 else s.index)
        }
        prefetchUpcoming()
    }

    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs / 1000f)
        _state.update { it.copy(positionMs = positionMs) }
    }

    fun stop() {
        sleepJob?.cancel()
        resolveJob?.cancel()
        prefetchJob?.cancel()
        startWatchJob?.cancel()
        extendJob?.cancel()
        extendedFrom = null
        player?.pause()
        videoId = null
        autoplayPending = false
        _state.value = PlaybackState()
    }

    private fun load(autoplay: Boolean) {
        val queued = _state.value.current ?: return
        resolveJob?.cancel()
        startWatchJob?.cancel()
        videoId = null
        currentStarted = false
        stallJob?.cancel()
        loadStartedAt = SystemClock.elapsedRealtime()
        _state.update { it.copy(status = PlayerStatus.RESOLVING, positionMs = 0, durationMs = 0) }
        resolveJob = scope.launch {
            val item = if (queued.isSaved) queued else save(queued) ?: return@launch
            val id = try {
                resolveVideo(item)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The network or YouTube Music failed: not the song's fault, so stay on it
                // instead of skipping the whole queue one failure at a time.
                Log.w(TAG, "could not resolve ${item.title}", e)
                if (_state.value.current?.uid == item.uid) {
                    _state.update {
                        it.copy(status = PlayerStatus.PAUSED, message = "Não foi possível carregar \"${item.title}\". Verifique a internet e toque em tocar.")
                    }
                }
                return@launch
            }
            if (_state.value.current?.uid != item.uid) return@launch
            if (id == null) {
                skipUnplayable("\"${item.title}\" não foi encontrada no YouTube Music.")
                return@launch
            }
            videoId = id
            Log.d(TAG, "resolved ${item.title} in ${SystemClock.elapsedRealtime() - loadStartedAt} ms")
            prefetchUpcoming()
            extendIfNeeded(id)
            val p = player
            if (p == null) {
                // The view is created with the first queue; attach() starts the video.
                autoplayPending = autoplay
                _state.update { it.copy(status = if (autoplay) PlayerStatus.BUFFERING else PlayerStatus.PAUSED) }
            } else if (autoplay) {
                p.loadVideo(id, 0f)
                _state.update { it.copy(status = PlayerStatus.BUFFERING) }
                watchStart(item.uid)
            } else {
                p.cueVideo(id, 0f)
                _state.update { it.copy(status = PlayerStatus.PAUSED) }
            }
        }
    }

    /** [MatchingService.videoFor], tried once more after a short pause, within [RESOLVE_TIMEOUT_MS]. */
    private suspend fun resolveVideo(item: QueueItem): String? = try {
        withTimeout(RESOLVE_TIMEOUT_MS) {
            try {
                matching.videoFor(item.trackId, refused[item.trackId].orEmpty())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                delay(RESOLVE_RETRY_DELAY_MS)
                matching.videoFor(item.trackId, refused[item.trackId].orEmpty())
            }
        }
    } catch (e: TimeoutCancellationException) {
        // Not a cancellation of the caller: report it as the failure it is.
        throw IllegalStateException("resolving ${item.title} timed out", e)
    }

    /**
     * Watchdog for a video that was asked to play but never starts: the embedded player can
     * get stuck (a WebView that lost its page, a request that never came back) and would
     * show "loading" forever. After [START_TIMEOUT_MS] the video is loaded again; if that
     * does not help either, the player view is rebuilt, as reopening the app would.
     */
    private fun watchStart(uid: Long) {
        startWatchJob?.cancel()
        startWatchJob = scope.launch {
            repeat(2) { attempt ->
                delay(START_TIMEOUT_MS)
                val s = _state.value
                if (currentStarted || s.current?.uid != uid || s.status != PlayerStatus.BUFFERING) return@launch
                val id = videoId ?: return@launch
                Log.w(TAG, "video $id did not start, attempt ${attempt + 1}")
                when {
                    attempt == 0 && player != null -> player?.loadVideo(id, 0f)
                    rebuiltFor != uid -> {
                        rebuiltFor = uid
                        autoplayPending = true
                        player = null
                        onPlayerStuck()
                        return@launch
                    }
                    else -> {
                        // Already rebuilt for this song: wait for the user instead of looping.
                        // Without a video id, the play button looks the song up again.
                        videoId = null
                        _state.update {
                            it.copy(status = PlayerStatus.PAUSED, message = "A música não começou a tocar. Verifique a internet e toque em tocar.")
                        }
                        return@launch
                    }
                }
            }
        }
    }

    /**
     * A suggested song joins the library when its turn comes, so it can be favorited and
     * gets lyrics. Null when the queue moved on meanwhile or saving failed (then skipped).
     */
    private suspend fun save(item: QueueItem): QueueItem? {
        val trackId = try {
            autoplay?.trackIdFor(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "could not save suggestion ${item.title}", e)
            null
        }
        if (_state.value.current?.uid != item.uid) return null
        if (trackId == null) {
            skipUnplayable("\"${item.title}\" não pode tocar agora.")
            return null
        }
        val saved = item.copy(trackId = trackId)
        val swap = { list: List<QueueItem> -> list.map { if (it.uid == item.uid) saved else it } }
        originalQueue = swap(originalQueue)
        _state.update { it.copy(queue = swap(it.queue)) }
        return saved
    }

    /**
     * Autoplay: when the current song is the last or next to last, adds songs like it (the
     * YouTube Music radio of [seedVideoId]) so the music does not stop. Not with repeat on,
     * which already keeps it going.
     */
    private fun extendIfNeeded(seedVideoId: String) {
        val source = autoplay ?: return
        val s = _state.value
        if (s.repeat != RepeatMode.OFF || s.queue.lastIndex - s.index > AUTOPLAY_REMAINING) return
        if (extendJob?.isActive == true || extendedFrom == seedVideoId) return
        extendJob = scope.launch {
            if (!source.isEnabled()) return@launch
            val related = try {
                source.related(seedVideoId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "autoplay failed", e)
                return@launch
            }
            if (_state.value.session != s.session) return@launch
            extendedFrom = seedVideoId
            val known = _state.value.queue.flatMapTo(HashSet()) { listOfNotNull(it.videoId, songKey(it)) }
            val fresh = related
                .filter { it.videoId != seedVideoId && it.videoId !in known && songKey(it) !in known }
                .distinctBy(::songKey)
                .take(AUTOPLAY_BATCH)
            if (fresh.isEmpty()) return@launch
            originalQueue = originalQueue + fresh
            _state.update { it.copy(queue = it.queue + fresh) }
            prefetchUpcoming()
        }
    }

    /**
     * Looks up the next tracks' videos while this one plays, so skipping or reaching the end
     * starts the next song without waiting for a YouTube Music search.
     */
    private fun prefetchUpcoming() {
        val s = _state.value
        val upcoming = (1..PREFETCH_AHEAD).mapNotNull { offset ->
            val i = s.index + offset
            when {
                i <= s.queue.lastIndex -> s.queue[i]
                s.repeat == RepeatMode.ALL && s.queue.isNotEmpty() -> s.queue[i % s.queue.size]
                else -> null
            }
        }.filter { it.isSaved }.distinctBy { it.trackId }
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            upcoming.forEach {
                try {
                    matching.videoFor(it.trackId, refused[it.trackId].orEmpty())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Only a head start; the track is looked up again when its turn comes.
                    return@launch
                }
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
            _state.value.current?.let { if (!currentStarted) watchStart(it.uid) }
            return
        }
        // Recreated view after a paused state: continue where the old one stopped, paused.
        youTubePlayer.cueVideo(id, _state.value.positionMs / 1000f)
        _state.update { it.copy(status = PlayerStatus.PAUSED) }
    }

    /** The view holding [youTubePlayer] is gone; ignored if a newer player is attached. */
    fun detach(youTubePlayer: YouTubePlayer) {
        if (player !== youTubePlayer) return
        player = null
        // The activity is being recreated (or closed): the next view picks up where this one
        // was, still playing if it was, so background playback survives window changes.
        if (_state.value.isPlaying) {
            autoplayPending = true
            _state.update { it.copy(status = PlayerStatus.BUFFERING) }
        }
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
                stallJob?.cancel()
                crashRetries = 0
                if (!currentStarted) Log.d(TAG, "playing after ${SystemClock.elapsedRealtime() - loadStartedAt} ms")
                currentStarted = true
                _state.update { it.copy(status = PlayerStatus.PLAYING, message = null) }
            }
            PlayerConstants.PlayerState.PAUSED -> {
                stallJob?.cancel()
                _state.update { it.copy(status = PlayerStatus.PAUSED) }
            }
            PlayerConstants.PlayerState.BUFFERING -> {
                stallJob?.cancel()
                if (currentStarted && _state.value.status == PlayerStatus.PLAYING) {
                    // YouTube's stream often stalls for a fraction of a second mid-song. Keep
                    // showing it as playing, so the UI does not flash a spinner each time.
                    stallJob = scope.launch {
                        delay(STALL_SHOWN_AFTER_MS)
                        _state.update { if (it.status == PlayerStatus.PLAYING) it.copy(status = PlayerStatus.BUFFERING) else it }
                    }
                } else {
                    _state.update { it.copy(status = PlayerStatus.BUFFERING) }
                }
            }
            PlayerConstants.PlayerState.ENDED -> {
                if (currentStarted) countPlay(_state.value.durationMs, completed = true)
                onEnded()
            }
            else -> Unit
        }
    }

    private fun onEnded() {
        when {
            _state.value.sleepAtEndOfTrack -> _state.update {
                it.copy(status = PlayerStatus.PAUSED, positionMs = 0, sleepAtEndOfTrack = false)
            }
            _state.value.repeat == RepeatMode.ONE -> {
                countedUid = null // each time round counts as a play
                player?.seekTo(0f)
                player?.play()
            }
            _state.value.hasNext -> next()
            // Autoplay is still fetching what comes next: continue once it has.
            extendJob?.isActive == true -> scope.launch {
                extendJob?.join()
                if (_state.value.hasNext) next() else _state.update { it.copy(status = PlayerStatus.PAUSED, positionMs = 0) }
            }
            else -> _state.update { it.copy(status = PlayerStatus.PAUSED, positionMs = 0) }
        }
    }

    fun onSecond(second: Float) {
        if (!currentStarted) return
        val positionMs = (second * 1000).toLong()
        _state.update { it.copy(positionMs = positionMs) }
        if (positionMs >= PLAYED_AFTER_MS) countPlay(positionMs, completed = false)
    }

    private fun countPlay(positionMs: Long, completed: Boolean) {
        val item = _state.value.current ?: return
        if (!item.isSaved || countedUid == item.uid) return
        countedUid = item.uid
        // Songs autoplay added after the list are not plays of that list.
        onPlayed(item.trackId, positionMs, completed, _state.value.source.takeUnless { item.suggested })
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
        const val PREFETCH_AHEAD = 2
        /** Longest wait for a song's video, both tries included. */
        const val RESOLVE_TIMEOUT_MS = 45_000L
        const val RESOLVE_RETRY_DELAY_MS = 1_500L
        /** Time a loaded video has to start before the player is nudged. */
        const val START_TIMEOUT_MS = 15_000L
        /** A stall shorter than this, once a song plays, is not shown as loading. */
        const val STALL_SHOWN_AFTER_MS = 1_200L
        /** Listening this long counts as a play, as on Spotify. */
        const val PLAYED_AFTER_MS = 30_000L
        /** Songs left after the current one when autoplay adds more. */
        const val AUTOPLAY_REMAINING = 1
        const val AUTOPLAY_BATCH = 25
        const val TAG = "MuteifyPlayer"

        /** Same library track, or the same video for songs not saved yet. */
        fun sameSong(a: QueueItem, b: QueueItem): Boolean =
            (a.isSaved && a.trackId == b.trackId) || (a.videoId != null && a.videoId == b.videoId)

        /** Same song for autoplay, whatever its source: title and artist, case ignored. */
        fun songKey(item: QueueItem): String = "${item.title.trim().lowercase()}|${item.artist.trim().lowercase()}"
    }
}
