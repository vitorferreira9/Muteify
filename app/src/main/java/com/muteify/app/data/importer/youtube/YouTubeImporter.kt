package com.muteify.app.data.importer.youtube

import com.muteify.app.R
import com.muteify.app.core.common.UserFacingException
import com.muteify.app.data.importer.ImportLink
import com.muteify.app.data.importer.ImportedPlaylist
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.model.ImportedTrack
import com.muteify.app.domain.model.MusicProvider

/**
 * Reads public YouTube and YouTube Music playlists through the [MusicCatalog] (YouTube Music's
 * web client), so no API key is needed. YouTube playlists are the same objects there, so one path serves both.
 */
class YouTubeImporter(private val client: MusicCatalog) {

    suspend fun import(link: ImportLink.YouTube): ImportedPlaylist {
        val provider = if (link.music) MusicProvider.YOUTUBE_MUSIC else MusicProvider.YOUTUBE
        return when (link) {
            is ImportLink.YouTube.Playlist -> importPlaylist(link.playlistId, provider)
            is ImportLink.YouTube.Video -> importVideo(link.videoId, provider)
        }
    }

    private suspend fun importPlaylist(playlistId: String, provider: MusicProvider): ImportedPlaylist {
        val playlist = client.playlist(playlistId, MAX_PAGES)
        val header = playlist.header
        val album = if (playlistId.startsWith("OLAK5uy_")) header.title else null
        return buildPlaylist(header.title, header.owner, header.thumbnailUrl, provider, playlistId, playlist.songs, album)
            .copy(skipped = playlist.skipped, truncated = playlist.truncated)
    }

    private fun buildPlaylist(
        title: String,
        owner: String?,
        artworkUrl: String?,
        provider: MusicProvider,
        playlistId: String,
        items: List<RemoteSong>,
        album: String?,
    ): ImportedPlaylist {
        if (items.isEmpty()) throw UserFacingException(R.string.error_youtube_no_public_tracks)
        return ImportedPlaylist(
            title = title,
            owner = owner,
            artworkUrl = artworkUrl ?: items.first().thumbnailUrl,
            provider = provider,
            sourceUrl = playlistUrl(playlistId, provider),
            tracks = items.map { toTrack(it, provider, album) },
        )
    }

    private suspend fun importVideo(videoId: String, provider: MusicProvider): ImportedPlaylist {
        val item = client.song(videoId)
            ?: throw UserFacingException(R.string.error_youtube_video_not_found)
        val track = toTrack(item, provider, album = null)
        return ImportedPlaylist(
            title = track.title,
            owner = track.artist,
            artworkUrl = track.artworkUrl,
            provider = provider,
            sourceUrl = videoUrl(videoId, provider),
            tracks = listOf(track),
        )
    }

    companion object {
        /** 10 pages of about 100 rows: up to ~1000 tracks. */
        const val MAX_PAGES = 10

        /** Official audio has clean fields; other videos need artist and title read from the title. */
        internal fun toTrack(item: RemoteSong, provider: MusicProvider, album: String?): ImportedTrack {
            val (artist, title) = if (item.isSong) {
                item.artistLine.ifEmpty { "Artista desconhecido" } to item.title
            } else {
                YouTubeTitleParser.parse(item.title, item.artistLine).let { it.artist to it.title }
            }
            return ImportedTrack(
                title = title,
                artist = artist,
                album = album ?: item.album,
                durationMs = item.durationMs,
                provider = provider.id,
                externalId = item.videoId,
                artworkUrl = item.thumbnailUrl,
            )
        }

        private fun playlistUrl(id: String, provider: MusicProvider) =
            if (provider == MusicProvider.YOUTUBE_MUSIC) {
                "https://music.youtube.com/playlist?list=$id"
            } else {
                "https://www.youtube.com/playlist?list=$id"
            }

        private fun videoUrl(id: String, provider: MusicProvider) =
            if (provider == MusicProvider.YOUTUBE_MUSIC) {
                "https://music.youtube.com/watch?v=$id"
            } else {
                "https://www.youtube.com/watch?v=$id"
            }
    }
}
