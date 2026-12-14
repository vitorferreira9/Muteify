package com.muteify.app.core.playback

/**
 * Decides when a queue entry was really listened to, for the play history: after
 * [playedAfterMs], or at its end when shorter. Each entry counts once, except with repeat-one,
 * where [reset] lets every time round count.
 */
internal class PlayCounter(
    private val playedAfterMs: Long = PLAYED_AFTER_MS,
    private val report: (trackId: Long, positionMs: Long, completed: Boolean, source: String?) -> Unit,
) {
    /** Queue entry already counted. */
    private var countedUid: Long? = null

    /** The current entry of [state] reached [positionMs]. */
    fun onPosition(state: PlaybackState, positionMs: Long) {
        if (positionMs >= playedAfterMs) count(state, positionMs, completed = false)
    }

    /** The current entry of [state] played to its end. */
    fun onCompleted(state: PlaybackState) {
        count(state, state.durationMs, completed = true)
    }

    /** The same entry starts again (repeat-one): it counts once more. */
    fun reset() {
        countedUid = null
    }

    private fun count(state: PlaybackState, positionMs: Long, completed: Boolean) {
        val item = state.current ?: return
        if (!item.isSaved || countedUid == item.uid) return
        countedUid = item.uid
        // Songs autoplay added after the list are not plays of that list.
        report(item.trackId, positionMs, completed, state.source.takeUnless { item.suggested })
    }

    companion object {
        /** Listening this long counts as a play, as on Spotify. */
        const val PLAYED_AFTER_MS = 30_000L
    }
}
