package com.muteify.app.data.importer

import com.muteify.app.data.importer.spotify.SpotifyImporter
import com.muteify.app.data.importer.youtube.YouTubeImporter

/** Sends a parsed link to the importer of its provider. */
class LinkImporter(
    private val spotify: SpotifyImporter,
    private val youtube: YouTubeImporter,
) {
    suspend fun import(link: ImportLink): ImportedPlaylist = when (link) {
        is ImportLink.Spotify -> spotify.import(link)
        is ImportLink.YouTube -> youtube.import(link)
    }
}
