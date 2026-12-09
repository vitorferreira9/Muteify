package com.muteify.app.core.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Plays downloaded songs from their file with ExoPlayer: no network, no WebView, so it also
 * costs far less battery than the YouTube player. [PlayerController] picks it for a song
 * that is on the device and gets the same kind of events back through [Listener].
 *
 * Use from the main thread only; ExoPlayer is created there on first use.
 */
class LocalAudioPlayer(private val context: Context) {

    interface Listener {
        fun onLocalState(state: State)
        fun onLocalPosition(positionMs: Long)
        fun onLocalDuration(durationMs: Long)
        fun onLocalError(error: PlaybackException)
    }

    enum class State { BUFFERING, PLAYING, PAUSED, ENDED }

    var listener: Listener? = null
    private var exo: ExoPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    private fun player(): ExoPlayer = exo ?: ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            /* handleAudioFocus = */ true,
        )
        // PlaybackService pauses on unplugged headphones for both players.
        .setHandleAudioBecomingNoisy(false)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()
        .also {
            it.addListener(Events())
            exo = it
        }

    /** Loads [file] at [startMs]; starts it when [play]. */
    fun load(file: File, startMs: Long, play: Boolean) {
        val p = player()
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)), startMs)
        p.playWhenReady = play
        p.prepare()
        if (!play) listener?.onLocalState(State.PAUSED)
    }

    fun play() {
        val p = exo ?: return
        if (p.playbackState == Player.STATE_ENDED) p.seekTo(0)
        p.play()
    }

    fun pause() {
        exo?.pause()
    }

    fun seekTo(positionMs: Long) {
        exo?.seekTo(positionMs)
    }

    /** Stops and lets go of the file; the player itself is kept for the next song. */
    fun stop() {
        ticker?.cancel()
        exo?.run {
            stop()
            clearMediaItems()
        }
    }

    private fun report() {
        val p = exo ?: return
        val state = when {
            p.playbackState == Player.STATE_ENDED -> State.ENDED
            p.playbackState == Player.STATE_BUFFERING && p.playWhenReady -> State.BUFFERING
            p.isPlaying -> State.PLAYING
            else -> State.PAUSED
        }
        if (p.duration != C.TIME_UNSET) listener?.onLocalDuration(p.duration)
        listener?.onLocalState(state)
        if (p.isPlaying) startTicker() else ticker?.cancel()
    }

    /** ExoPlayer has no position events; read it twice a second while playing. */
    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                exo?.let { listener?.onLocalPosition(it.currentPosition) }
                delay(POSITION_EVERY_MS)
            }
        }
    }

    private inner class Events : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                )
            ) {
                report()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            ticker?.cancel()
            listener?.onLocalError(error)
        }
    }

    private companion object {
        const val POSITION_EVERY_MS = 500L
    }
}
