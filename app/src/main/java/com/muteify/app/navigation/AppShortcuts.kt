package com.muteify.app.navigation

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.muteify.app.R
import com.muteify.app.core.playback.PlaybackState
import com.muteify.app.feature.importer.ShareLinkActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach

/**
 * The launcher shortcut that changes: the playlist played last, next to the fixed ones in
 * `res/xml/shortcuts.xml` (Liked, Search, Import).
 */
object AppShortcuts {
    private const val LAST_PLAYLIST = "last-playlist"
    private const val PLAYLIST_SOURCE = "playlist:"
    private const val TAG = "MuteifyShortcuts"

    /** Keeps the shortcut on the playlist that [state] plays, as it changes. */
    fun follow(context: Context, state: StateFlow<PlaybackState>, scope: CoroutineScope) {
        state
            .mapNotNull { s ->
                val id = s.source?.removePrefix(PLAYLIST_SOURCE)?.takeIf { s.source.startsWith(PLAYLIST_SOURCE) }?.toLongOrNull()
                val name = s.context?.name
                if (id != null && !name.isNullOrBlank()) id to name else null
            }
            .distinctUntilChanged()
            .onEach { (id, name) -> push(context, id, name) }
            .launchIn(scope)
    }

    /** The playlist is gone: its shortcut goes too. */
    fun removePlaylist(context: Context, playlistId: Long) {
        val current = ShortcutManagerCompat.getDynamicShortcuts(context).firstOrNull { it.id == LAST_PLAYLIST }
        if (current?.intent?.data == OpenRequests.uri(OpenRequests.Request.Playlist(playlistId))) {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(LAST_PLAYLIST))
        }
    }

    private fun push(context: Context, playlistId: Long, name: String) {
        val shortcut = ShortcutInfoCompat.Builder(context, LAST_PLAYLIST)
            .setShortLabel(name.take(SHORT_LABEL_MAX))
            .setLongLabel(name)
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_playlist))
            .setIntent(
                Intent(Intent.ACTION_VIEW, OpenRequests.uri(OpenRequests.Request.Playlist(playlistId)))
                    .setClass(context, ShareLinkActivity::class.java),
            )
            .build()
        // A launcher that refuses shortcuts is no reason to fail playback.
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut) }
            .onFailure { Log.w(TAG, "could not update the playlist shortcut", it) }
    }

    /** Launchers cut short labels past about 10 characters. */
    private const val SHORT_LABEL_MAX = 25
}
