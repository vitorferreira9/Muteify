package com.muteify.app.core.playback

import kotlinx.coroutines.flow.Flow

/*
 * What playback needs from the rest of the app, as interfaces: core/ does not depend on
 * data/, and the player can be tested with fakes. [AutoplaySource] is the third one.
 */

/** Finds the YouTube video that plays a library track. */
interface VideoResolver {
    /** The video for [trackId], skipping [exclude] (videos that failed to play); null when none. */
    suspend fun videoFor(trackId: Long, exclude: Set<String> = emptySet()): String?
}

/** Liked songs, for the favorite button of the notification. */
interface FavoriteStore {
    fun observeIsFavorite(trackId: Long): Flow<Boolean>

    suspend fun setFavorite(trackId: Long, favorite: Boolean)
}
