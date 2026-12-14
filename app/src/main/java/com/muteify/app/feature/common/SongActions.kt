package com.muteify.app.feature.common

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.userMessage
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.radio.MusicRadio
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.domain.model.PlaylistSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * What a song's menu does: like it, add it to a playlist, play it next or add it to the
 * queue. A song not in the library yet (a search result or suggestion) is saved first.
 *
 * Each action runs in the application's [scope], not the sheet's: the sheet leaves the
 * composition as soon as an option is tapped, and its own scope would cancel a save half
 * way. A toast says what was done, or why it failed.
 */
class SongActions(
    private val context: Context,
    private val library: LibraryRepository,
    private val player: PlayerController,
    private val radio: MusicRadio,
    private val scope: CoroutineScope,
) {
    fun observeIsFavorite(trackId: Long?): Flow<Boolean> = trackId?.let(library::observeIsFavorite) ?: flowOf(false)

    fun observePlaylists(): Flow<List<PlaylistSummary>> = library.observePlaylists()

    fun setFavorite(song: Song, favorite: Boolean) = run(song) {
        library.setFavorite(song.savedId(), favorite)
        UiText.of(if (favorite) R.string.toast_liked else R.string.toast_unliked)
    }

    fun addToPlaylist(song: Song, playlist: PlaylistSummary) = run(song) {
        library.addTrackToPlaylist(playlist.id, song.savedId())
        UiText.of(R.string.search_added_to, playlist.name)
    }

    fun addToNewPlaylist(song: Song, name: String) = run(song) {
        library.addTrackToPlaylist(library.createPlaylist(name), song.savedId())
        UiText.of(R.string.search_playlist_created, name)
    }

    fun enqueue(song: Song, next: Boolean) = run(song) {
        val item = song.queueItem()
        if (next) player.playNext(item) else player.addToQueue(item)
        UiText.of(if (next) R.string.toast_play_next else R.string.toast_added_to_queue)
    }

    /** The song a menu acts on: its library id when known, else how to queue (and save) it. */
    class Song(val title: String, val trackId: Long?, val queueItem: suspend () -> QueueItem)

    private suspend fun Song.savedId(): Long =
        trackId ?: queueItem().let { if (it.isSaved) it.trackId else radio.trackIdFor(it) }

    private fun run(song: Song, work: suspend () -> UiText) {
        scope.launch(Dispatchers.Main.immediate) {
            val message = runCatchingCancellable { work() }
                .onFailure { Log.w(TAG, "song action failed for ${song.title}", it) }
                .getOrElse { it.userMessage(UiText.of(R.string.error_offline)) }
            Toast.makeText(context, message.resolve(context), Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val TAG = "MuteifySongActions"
    }
}
