package com.muteify.app.domain.catalog

/*
 * What the online catalog gives the app: songs, artists, albums, charts and podcasts. These
 * are the app's own types; the catalog's implementation (YouTube Music, in `data/youtube`)
 * builds them from its responses, so a change on YouTube's side stays inside that folder.
 */

/** One song or video as the catalog lists it in playlists and search results. */
data class RemoteSong(
    /** The video that plays it. */
    val videoId: String,
    val title: String,
    val artists: List<String>,
    val album: String?,
    val durationMs: Long?,
    val thumbnailUrl: String?,
    /** Official audio track, the cleanest source for a song. */
    val isSong: Boolean,
    /** Sent by a user rather than by the artist or label: covers, live takes, rarities. */
    val isUpload: Boolean = false,
    /** The album's page, when the catalog links it. */
    val albumId: String? = null,
    /** Pages of the artists the catalog links, by name. */
    val artistIds: Map<String, String> = emptyMap(),
) {
    /** "Artist A, Artist B". */
    val artistLine: String get() = artists.joinToString(", ")
}

/** Header of a playlist or album page. */
data class RemotePlaylistHeader(val title: String, val owner: String?, val thumbnailUrl: String?)

/** A public playlist read in full (up to a page limit). */
data class RemotePlaylist(
    val header: RemotePlaylistHeader,
    val songs: List<RemoteSong>,
    /** Rows that were not songs (deleted or private videos). */
    val skipped: Int,
    /** True when the page limit stopped the read before the end. */
    val truncated: Boolean,
)

/** An artist as search and "fans also like" list it; [browseId] opens their page. */
data class RemoteArtist(val browseId: String, val name: String, val thumbnailUrl: String?, val subtitle: String?)

/** An album, single or EP of an artist page or a search; [browseId] opens it. */
data class RemoteAlbum(val browseId: String, val title: String, val subtitle: String, val thumbnailUrl: String?)

/** A titled row of releases: "Álbuns", "Singles e EPs". */
data class RemoteAlbumShelf(val title: String, val albums: List<RemoteAlbum>)

data class RemoteArtistPage(
    val name: String,
    /** Wide banner photo, about 2.4 : 1. */
    val bannerUrl: String?,
    /** "3,88 mi ouvintes mensais". */
    val listeners: String?,
    val topSongs: List<RemoteSong>,
    /** Playlist with the full list of top songs, when the catalog offers one. */
    val topSongsBrowseId: String?,
    val shelves: List<RemoteAlbumShelf>,
    val related: List<RemoteArtist>,
)

data class RemoteAlbumPage(
    val title: String,
    val artist: String?,
    val artistBrowseId: String?,
    /** "Álbum • 2025". */
    val kind: String?,
    /** "14 músicas • 58 minutos". */
    val meta: String?,
    val thumbnailUrl: String?,
    val tracks: List<RemoteSong>,
)

/** A genre of "Moods & genres"; [color] is its ARGB accent. */
data class RemoteGenre(val title: String, val params: String, val color: Long?)

/** A chart playlist such as "Top 100 music videos — Mexico". */
data class RemoteChartPlaylist(val browseId: String, val title: String, val thumbnailUrl: String?) {
    /** The playlist id as share links carry it. */
    val playlistId: String get() = browseId.removePrefix("VL")
}

/** A country's charts: its chart playlists and its most played artists. */
data class RemoteCharts(val playlists: List<RemoteChartPlaylist>, val artists: List<RemoteArtist>)

/** A podcast show; [browseId] opens its page of episodes. */
data class RemotePodcast(val browseId: String, val title: String, val author: String?, val thumbnailUrl: String?)

/** One episode of a podcast; it plays like a song, through its video. */
data class RemoteEpisode(
    val videoId: String,
    val title: String,
    val description: String?,
    /** "95 mil visualizações • há 1 h". */
    val published: String?,
    val durationMs: Long?,
    val thumbnailUrl: String?,
)

/** A podcast's page: what it is and its latest episodes, newest first. */
data class RemotePodcastPage(
    val podcast: RemotePodcast,
    val description: String?,
    val episodes: List<RemoteEpisode>,
    /** Token for the next, older episodes; null when all are shown. */
    val more: String?,
)

/** The next batch of a podcast's episodes. */
data class RemoteEpisodes(val episodes: List<RemoteEpisode>, val more: String?)

/** What a search is limited to. */
enum class SearchKind { SONGS, VIDEOS, ARTISTS, PODCASTS }
