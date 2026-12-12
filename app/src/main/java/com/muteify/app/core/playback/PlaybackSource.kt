package com.muteify.app.core.playback

/**
 * Where a queue was started from, kept in [PlaybackState.source]. A list shows the playing
 * song, and a playlist row shows it is playing, only when the queue came from that list:
 * the same song in another playlist is not marked.
 */
object PlaybackSource {
    fun playlist(id: Long) = "playlist:$id"

    /** An artist or album page ([kind] is a `CollectionKind`). */
    fun collection(kind: String, id: Long) = "$kind:$id"

    /** The popular songs on an artist's page. */
    fun popular(artistId: Long) = "popular:$artistId"

    fun mix(artistId: Long) = "mix:$artistId"

    /** The songs suggested at the end of a playlist. */
    fun similar(playlistId: Long) = "similar:$playlistId"

    /** An artist's or album's YouTube Music page, by its browse id. */
    fun remote(browseId: String) = "yt:$browseId"

    /** A podcast's page, by its browse id. */
    fun podcast(browseId: String) = "podcast:$browseId"

    const val RECENT = "recent"
    const val SEARCH = "search"
}
