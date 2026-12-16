package com.muteify.app.data.versions

import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.textKey
import com.muteify.app.data.matching.TrackMatcher
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.catalog.SearchKind
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** What sets a version of a song apart from the studio recording. */
enum class VersionKind { STUDIO, VIDEO, LIVE, ACOUSTIC, REMIX, INSTRUMENTAL, COVER }

/** One recording of a song, as YouTube Music lists it. */
data class SongVersion(val song: RemoteSong, val kind: VersionKind)

/**
 * Other versions of a song: the studio recording, its video, live and acoustic takes,
 * remixes, instrumentals and covers by other artists. Songs and videos are searched by the
 * primary artist and the core title, then only recordings of the same song are kept.
 */
class SongVersions(private val catalog: MusicCatalog) {

    suspend fun find(title: String, artist: String): List<SongVersion> = coroutineScope {
        val query = "${TrackMatcher.artistNames(artist).firstOrNull() ?: artist} ${TrackMatcher.coreTitle(title)}".trim()
        val songs = async { catalog.search(query, SearchKind.SONGS) }
        // Videos only add live takes and clips: the list still shows when they fail.
        val videos = async { runCatchingCancellable { catalog.search(query, SearchKind.VIDEOS) }.getOrDefault(emptyList()) }
        pick(title, artist, songs.await() + videos.await())
    }

    /** What users uploaded for [query]: covers, live takes and songs never released officially. */
    suspend fun uploads(query: String): List<RemoteSong> = pickUploads(query, catalog.search(query, SearchKind.VIDEOS))

    companion object {
        private const val MIN_TITLE = 0.6f
        private const val MAX_VERSIONS = 30

        /** Same song, not a lyric video, no repeats: the artist's own first, then by kind, in catalog order. */
        internal fun pick(title: String, artist: String, candidates: List<RemoteSong>): List<SongVersion> {
            val core = TrackMatcher.coreTitle(title)
            val artists = TrackMatcher.artistNames(artist).toSet()
            return candidates
                .asSequence()
                .distinctBy { it.videoId }
                .filter { TrackMatcher.similarity(core, TrackMatcher.coreTitle(it.title)) >= MIN_TITLE }
                .filterNot { has(text(it), lyricWords) }
                .map { SongVersion(it, kindOf(it, artists)) }
                .sortedWith(compareBy({ byOthers(it.song, artists) }, { it.kind.ordinal }))
                .take(MAX_VERSIONS)
                .toList()
        }

        /** The uploads whose title or channel holds most words of [query] first, else in catalog order. */
        internal fun pickUploads(query: String, candidates: List<RemoteSong>): List<RemoteSong> {
            val words = textKey(query).split(' ').toSet()
            return candidates
                .filter { it.isUpload }
                .distinctBy { it.videoId }
                .sortedByDescending { song ->
                    val text = textKey("${song.title} ${song.artistLine}")
                    words.count { has(text, listOf(it)) }
                }
        }

        internal fun kindOf(song: RemoteSong, artists: Set<String>): VersionKind {
            val text = text(song)
            return when {
                has(text, remixWords) -> VersionKind.REMIX
                has(text, instrumentalWords) -> VersionKind.INSTRUMENTAL
                has(text, acousticWords) -> VersionKind.ACOUSTIC
                has(text, liveWords) -> VersionKind.LIVE
                byOthers(song, artists) -> VersionKind.COVER
                !song.isSong -> VersionKind.VIDEO
                else -> VersionKind.STUDIO
            }
        }

        /** None of [artists] is credited: someone else's recording. */
        private fun byOthers(song: RemoteSong, artists: Set<String>): Boolean {
            val found = song.artists.flatMap(TrackMatcher::artistNames)
            return artists.isNotEmpty() && found.isNotEmpty() && found.none { it in artists }
        }

        private fun text(song: RemoteSong) = textKey(song.title + " " + song.album.orEmpty())

        private fun has(text: String, words: List<String>) = words.any { " $text ".contains(" $it ") }

        private val lyricWords = listOf("lyric", "lyrics", "letra", "legendado", "traducao")
        private val remixWords = listOf("remix", "mix", "sped up", "slowed", "nightcore", "8d", "reverb", "mashup")
        private val instrumentalWords = listOf("instrumental", "karaoke", "playback")
        private val acousticWords = listOf("acoustic", "acustico", "unplugged", "voz e violao")
        private val liveWords = listOf("live", "ao vivo", "en vivo", "en directo")
    }
}
