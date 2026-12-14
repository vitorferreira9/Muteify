package com.muteify.app.data.importer

import com.muteify.app.data.importer.shared.SharedPlaylistImporter
import com.muteify.app.data.importer.spotify.SpotifyImporter
import com.muteify.app.data.importer.youtube.YouTubeImporter

/** Sends a parsed link to the importer of its provider. */
class LinkImporter(
    private val spotify: SpotifyImporter,
    private val youtube: YouTubeImporter,
    private val shared: SharedPlaylistImporter,
) {
    /**
     * [knownCovers] lists Spotify track ids that already have a cover in the library; a
     * resync passes them so it does not ask Spotify for a hundred covers it has.
     */
    suspend fun import(link: ImportLink, knownCovers: Set<String> = emptySet()): ImportedPlaylist = when (link) {
        is ImportLink.Spotify -> spotify.import(link, knownCovers)
        is ImportLink.YouTube -> youtube.import(link)
        is ImportLink.Shared -> shared.import(link)
    }
}
