package com.muteify.app.data.importer

import com.muteify.app.data.repository.LibraryRepository

/**
 * Opens a public playlist link (a Spotify or YouTube Music chart, say) as a library playlist:
 * the copy saved the first time, or a new import. The saved copy then syncs like any import.
 */
class PlaylistLinkOpener(
    private val importer: LinkImporter,
    private val library: LibraryRepository,
) {
    /** Library id of [url]'s playlist. Throws on network errors. */
    suspend fun open(url: String, name: String, description: String, artworkUrl: String? = null): Long {
        library.playlistIdBySource(url)?.let { return it }
        val playlist = importer.import(ImportLinkParser.parse(url))
        return library.saveImportedPlaylist(
            name = name,
            provider = playlist.provider,
            sourceUrl = playlist.sourceUrl,
            items = playlist.tracks,
            description = description,
            artworkUrl = artworkUrl ?: playlist.artworkUrl,
        )
    }
}
