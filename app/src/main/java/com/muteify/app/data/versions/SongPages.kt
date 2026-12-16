package com.muteify.app.data.versions

import com.muteify.app.R
import com.muteify.app.core.common.UserFacingException
import com.muteify.app.core.common.textKey
import com.muteify.app.data.matching.MatchQuery
import com.muteify.app.data.matching.TrackMatcher
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.catalog.SearchKind

/**
 * Finds the album and artist pages of a song that came without links to them, as songs of
 * the library do.
 */
class SongPages(
    private val catalog: MusicCatalog,
    /** The album a library song was saved with, by the song's id. */
    private val savedAlbum: suspend (Long) -> String?,
) {
    /** The page of the album the song is on; [album] is its name and [trackId] the library's song, when known. */
    suspend fun albumId(title: String, artist: String, album: String?, trackId: Long): String {
        val name = album ?: if (trackId > 0) savedAlbum(trackId) else null
        val found = pickAlbum(catalog.search(query(title, artist), SearchKind.SONGS), title, artist, name)
        if (found != null && (name == null || sameAlbum(found.second, name))) return found.first
        // The song also came out elsewhere: its own album is looked for by name.
        val named = name?.let { albumNamed(it, artist) }
        return named ?: found?.first ?: throw UserFacingException(R.string.album_missing)
    }

    /**
     * An artist's page. Names repeat, so the artist is first looked for among those of the
     * song [title], where there is one.
     */
    suspend fun artistId(name: String, title: String?): String {
        val key = textKey(name)
        if (title != null) {
            catalog.search(query(title, name), SearchKind.SONGS)
                .firstNotNullOfOrNull { song -> song.artistIds.entries.firstOrNull { textKey(it.key) == key } }
                ?.let { return it.value }
        }
        val artists = catalog.searchArtists(name)
        val found = artists.firstOrNull { textKey(it.name) == key }
            ?: artists.firstOrNull { TrackMatcher.similarity(textKey(it.name), key) >= 0.5f }
        return found?.browseId ?: throw UserFacingException(R.string.artist_missing)
    }

    private suspend fun albumNamed(album: String, artist: String): String? {
        val names = TrackMatcher.artistNames(artist)
        return catalog.searchAlbums("${names.firstOrNull() ?: artist} $album").firstOrNull { found ->
            val about = textKey(found.subtitle)
            sameAlbum(found.title, album) && names.any { it in about }
        }?.browseId
    }

    companion object {
        private fun query(title: String, artist: String) = TrackMatcher.searchQuery(MatchQuery(title, artist, null, null))

        private fun sameAlbum(a: String, b: String) = TrackMatcher.coreTitle(a) == TrackMatcher.coreTitle(b)

        /** Id and name of the album of the first of [songs] that is the song, one named [album] first. */
        internal fun pickAlbum(songs: List<RemoteSong>, title: String, artist: String, album: String?): Pair<String, String>? {
            val core = TrackMatcher.coreTitle(title)
            val names = TrackMatcher.artistNames(artist)
            val found = songs
                .filter { TrackMatcher.similarity(core, TrackMatcher.coreTitle(it.title)) >= 0.6f }
                .filter { song -> song.artists.flatMap(TrackMatcher::artistNames).any { it in names } }
                .mapNotNull { song -> song.albumId?.let { id -> song.album?.let { id to it } } }
            return found.firstOrNull { album != null && sameAlbum(it.second, album) } ?: found.firstOrNull()
        }
    }
}
