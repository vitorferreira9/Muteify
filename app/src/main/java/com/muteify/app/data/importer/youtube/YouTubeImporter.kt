package com.muteify.app.data.importer.youtube

import com.muteify.app.data.importer.ImportException
import com.muteify.app.data.importer.ImportLink
import com.muteify.app.data.importer.ImportedPlaylist
import com.muteify.app.data.importer.array
import com.muteify.app.data.importer.deepFindAll
import com.muteify.app.data.importer.path
import com.muteify.app.data.importer.string
import com.muteify.app.data.youtube.YouTubeMusicClient
import com.muteify.app.data.youtube.YtMusicItem
import com.muteify.app.data.youtube.YtMusicParser
import com.muteify.app.domain.model.ImportedTrack
import com.muteify.app.domain.model.MusicProvider

/**
 * Reads public YouTube and YouTube Music playlists through YouTube Music's web client, so no
 * API key is needed. YouTube playlists are the same objects there, so one path serves both.
 */
class YouTubeImporter(private val client: YouTubeMusicClient) {

    suspend fun import(link: ImportLink.YouTube): ImportedPlaylist {
        val provider = if (link.music) MusicProvider.YOUTUBE_MUSIC else MusicProvider.YOUTUBE
        return if (link.playlistId != null) {
            importPlaylist(link.playlistId, provider)
        } else {
            importVideo(link.videoId!!, provider)
        }
    }

    private suspend fun importPlaylist(playlistId: String, provider: MusicProvider): ImportedPlaylist {
        val first = client.browse("VL$playlistId")
        val header = YtMusicParser.header(first)
            ?: throw ImportException("Playlist não encontrada. Ela pode ser privada ou ter sido removida.")
        val album = if (playlistId.startsWith("OLAK5uy_")) header.title else null

        val items = mutableListOf<YtMusicItem>()
        var rows = 0
        var page = first
        var pages = 1
        while (true) {
            val pageRows = page.deepFindAll("musicResponsiveListItemRenderer")
            rows += pageRows.size
            pageRows.mapNotNullTo(items) { YtMusicParser.item(it) }
            val token = YtMusicParser.continuation(page)
            if (token == null || pages >= MAX_PAGES) {
                return buildPlaylist(header.title, header.owner, header.thumbnailUrl, provider, playlistId, items, album)
                    .copy(skipped = rows - items.size, truncated = token != null)
            }
            page = client.browseContinuation(token)
            pages++
        }
    }

    private fun buildPlaylist(
        title: String,
        owner: String?,
        artworkUrl: String?,
        provider: MusicProvider,
        playlistId: String,
        items: List<YtMusicItem>,
        album: String?,
    ): ImportedPlaylist {
        if (items.isEmpty()) throw ImportException("Nenhuma música pública nessa playlist.")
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
        val panel = client.next(videoId).deepFindAll("playlistPanelVideoRenderer")
            .firstOrNull { it.string("videoId") == videoId }
            ?: throw ImportException("Vídeo não encontrado ou privado.")
        val byline = panel.array("longBylineText", "runs").mapNotNull { it.string("text") }
        val item = YtMusicItem(
            videoId = videoId,
            title = panel.array("title", "runs").joinToString("") { it.string("text").orEmpty() },
            artists = listOfNotNull(byline.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }),
            album = null,
            durationMs = panel.array("lengthText", "runs").firstOrNull()?.string("text")?.let(YtMusicParser::parseClock),
            thumbnailUrl = YtMusicParser.bestThumbnail(panel.path("thumbnail")),
            isSong = panel.path("navigationEndpoint")?.deepFindAll("musicVideoType")?.firstOrNull()
                ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } == "MUSIC_VIDEO_TYPE_ATV",
        )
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
        internal fun toTrack(item: YtMusicItem, provider: MusicProvider, album: String?): ImportedTrack {
            val (artist, title) = if (item.isSong) {
                item.artists.joinToString(", ").ifEmpty { "Artista desconhecido" } to item.title
            } else {
                YouTubeTitleParser.parse(item.title, item.artists.joinToString(", ")).let { it.artist to it.title }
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
