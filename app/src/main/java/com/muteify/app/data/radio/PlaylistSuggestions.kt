package com.muteify.app.data.radio

import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.textKey
import com.muteify.app.data.importer.youtube.YouTubeImporter
import com.muteify.app.data.lyrics.cleanTitle
import com.muteify.app.data.lyrics.firstArtist
import com.muteify.app.data.matching.MatchingService
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.catalog.SearchKind
import com.muteify.app.domain.model.ImportedTrack
import com.muteify.app.domain.model.MusicProvider
import com.muteify.app.domain.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Songs to add to a playlist: a mix of the YouTube Music radios of a few of its songs, with
 * the songs it already holds left out. Each call picks other seeds, so a refresh brings
 * other songs.
 */
class PlaylistSuggestions(
    private val catalog: MusicCatalog,
    private val matching: MatchingService,
) {
    /**
     * Up to [count] songs like the ones in [tracks] and not among them nor in [skip] (song
     * keys already shown). Empty when no seed has a video on YouTube Music.
     */
    suspend fun mix(tracks: List<Track>, skip: Set<String>, count: Int = DEFAULT_COUNT): List<RemoteSong> = coroutineScope {
        val inPlaylist = tracks.mapTo(HashSet()) { songKey(it.title, it.artist) }
        val seeds = tracks.distinctBy { it.id }.shuffled().take(SEEDS)
        val radios = seeds.map { seed ->
            async {
                runCatchingCancellable {
                    val videoId = matching.videoFor(seed.id) ?: return@runCatchingCancellable emptyList()
                    catalog.radio(videoId).filter { it.videoId != videoId }.shuffled()
                }.getOrNull().orEmpty()
            }
        }.awaitAll()
        interleave(radios, inPlaylist + skip).take(count)
    }

    /** YouTube Music songs for [query], the ones already in [tracks] left out. */
    suspend fun search(query: String, tracks: List<Track>, count: Int = DEFAULT_COUNT): List<RemoteSong> {
        val inPlaylist = tracks.mapTo(HashSet()) { songKey(it.title, it.artist) }
        return catalog.search(query, SearchKind.SONGS)
            .filter { songKey(it) !in inPlaylist }
            .distinctBy { songKey(it) }
            .take(count)
    }

    companion object {
        const val DEFAULT_COUNT = 10
        /** Radios mixed per call: enough variety for ten songs without many requests. */
        private const val SEEDS = 5

        /** How the song would be saved, so it compares with the playlist's tracks. */
        fun toImported(song: RemoteSong): ImportedTrack = YouTubeImporter.toTrack(song, MusicProvider.YOUTUBE_MUSIC, song.album)

        /** "Halo (Ao Vivo)" by "Beyoncé, X" and "halo" by "Beyonce" are the same song. */
        fun songKey(title: String, artist: String): String = textKey(cleanTitle(title)) + "|" + textKey(firstArtist(artist))

        fun songKey(song: RemoteSong): String = toImported(song).let { songKey(it.title, it.artist) }

        /**
         * Takes from each radio in turn, so the mix leans on no single song; songs whose key is
         * in [exclude] and repeats are left out.
         */
        internal fun interleave(radios: List<List<RemoteSong>>, exclude: Set<String>): List<RemoteSong> {
            val seen = HashSet(exclude)
            val out = ArrayList<RemoteSong>()
            val longest = radios.maxOfOrNull { it.size } ?: 0
            for (i in 0 until longest) {
                for (radio in radios) {
                    val song = radio.getOrNull(i) ?: continue
                    if (seen.add(songKey(song))) out += song
                }
            }
            return out
        }
    }
}
