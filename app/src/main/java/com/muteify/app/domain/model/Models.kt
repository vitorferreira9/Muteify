package com.muteify.app.domain.model

import androidx.annotation.StringRes
import com.muteify.app.R

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val artworkUrl: String?,
    val isFavorite: Boolean,
)

/** A track in a playlist; [position] keeps order and lets duplicates coexist. */
/** [userAdded]: the user added it to an imported playlist, so it is theirs to move or remove. */
data class PlaylistEntry(val position: Int, val track: Track, val userAdded: Boolean = false)

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val description: String?,
    val sourceLabel: String,
    val artworkUrl: String?,
    val trackCount: Int,
    val totalDurationMs: Long,
    val updatedAt: Long,
    /** Made in Muteify, not imported: no source to sync, and tracks can be added to it. */
    val isLocal: Boolean = false,
    /** Pinned to the top of the library. */
    val pinned: Boolean = false,
    /** [PlaylistFolder] it sits in; null at the top level of the library. */
    val folderId: Long? = null,
    /** [artworkUrl] is an image the user chose. */
    val hasOwnCover: Boolean = false,
)

data class PlaylistFolder(val id: Long, val name: String, val playlistCount: Int, val pinned: Boolean)

data class ArtistSummary(val id: Long, val name: String, val trackCount: Int)

data class AlbumSummary(
    val id: Long,
    val title: String,
    val artist: String?,
    val trackCount: Int,
    val artworkUrl: String? = null,
)

/** Services playlists can be imported from. [id] is what Room stores. */
enum class MusicProvider(val id: String, val label: String) {
    SPOTIFY("spotify", "Spotify"),
    YOUTUBE("youtube", "YouTube"),
    YOUTUBE_MUSIC("youtube_music", "YouTube Music"),
    ;

    companion object {
        fun fromId(id: String?): MusicProvider? = entries.firstOrNull { it.id == id }
    }
}

/** Where playback audio comes from. The user picks one in Settings. */
enum class PlaybackProvider(val id: String, val label: String, @StringRes val description: Int) {
    YOUTUBE("youtube", "YouTube Music", R.string.provider_youtube_description),
    ;

    companion object {
        val DEFAULT = YOUTUBE
        fun fromId(id: String?): PlaybackProvider = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** Metadata of one track as read from an import source, before it is saved or matched. */
data class ImportedTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val isrc: String? = null,
    val provider: String? = null,
    val externalId: String? = null,
    val artworkUrl: String? = null,
)

/** A Home mix: YouTube Music's radio from [artistName]'s most played song. */
data class MixSeed(val artistId: Long, val artistName: String, val seedTrackId: Long, val artworkUrl: String?)
