package com.muteify.app.domain.catalog

import com.muteify.app.core.common.UserFacingException

/**
 * The online catalog the app searches and browses. Screens and repositories depend on this,
 * never on the implementation, so the service behind it (YouTube Music today, see
 * `data/youtube/YouTubeMusicClient`) can be fixed or replaced in one place.
 *
 * Failures come out as [com.muteify.app.data.importer.UserFacingException] with a message for the
 * user.
 */
interface MusicCatalog {
    /** Songs like [videoId]'s, as the catalog's radio plays after it; the first is the song itself. */
    suspend fun radio(videoId: String): List<RemoteSong>

    /** Search limited to songs (official audio) or to videos. */
    suspend fun search(query: String, kind: SearchKind): List<RemoteSong>

    /** Artists whose name matches [query], best first. */
    suspend fun searchArtists(query: String): List<RemoteArtist>

    /** Albums, singles and EPs matching [query], best first. */
    suspend fun searchAlbums(query: String): List<RemoteAlbum>

    /** An artist's page: top songs, albums, singles and similar artists. */
    suspend fun artist(browseId: String): RemoteArtistPage

    /** An album, single or EP with its tracks. */
    suspend fun album(browseId: String): RemoteAlbumPage

    /** First page of songs of a playlist page, such as an artist's full top songs. */
    suspend fun playlistSongs(browseId: String): List<RemoteSong>

    /** A public playlist by its id (as in share links), up to [maxPages] pages. */
    suspend fun playlist(playlistId: String, maxPages: Int): RemotePlaylist

    /** The song or video [videoId], or null when it does not exist. */
    suspend fun song(videoId: String): RemoteSong?

    /** The genres of "Moods & genres", named in [language] (an ISO code such as "pt"). */
    suspend fun genres(language: String): List<RemoteGenre>

    /** The charts of [country] (ISO code, or [GLOBAL_CHARTS] for the whole world). */
    suspend fun charts(country: String, language: String): RemoteCharts

    /** Podcast shows matching [query], best first. */
    suspend fun searchPodcasts(query: String): List<RemotePodcast>

    /** Podcasts the catalog features now, for the country the request comes from. */
    suspend fun popularPodcasts(): List<RemotePodcast>

    /** A podcast and its latest episodes. */
    suspend fun podcast(browseId: String): RemotePodcastPage

    /** Older episodes, from [RemotePodcastPage.more] or [RemoteEpisodes.more]. */
    suspend fun moreEpisodes(token: String): RemoteEpisodes

    companion object {
        /** Country code for the worldwide charts. */
        const val GLOBAL_CHARTS = "ZZ"
    }
}
