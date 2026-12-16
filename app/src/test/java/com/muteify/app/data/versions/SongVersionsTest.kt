package com.muteify.app.data.versions

import com.muteify.app.domain.catalog.RemoteSong
import org.junit.Assert.assertEquals
import org.junit.Test

class SongVersionsTest {

    private fun item(id: String, title: String, artist: String, song: Boolean = true, album: String? = null) =
        RemoteSong(id, title, listOf(artist), album, 240_000, null, song)

    @Test
    fun keepsVersionsOfTheSameSongAndLabelsThem() {
        val candidates = listOf(
            item("studio", "Oceano", "Djavan"),
            item("live", "Oceano (Ao Vivo)", "Djavan"),
            item("acoustic", "Oceano - Acústico", "Djavan", song = false),
            item("clip", "Oceano", "Djavan", song = false),
            item("cover", "Oceano", "Ana Carolina"),
            item("remix", "Oceano (Remix)", "DJ Fulano"),
            item("lyric", "Djavan - Oceano (Letra)", "Canal de Letras", song = false),
            item("other", "Se...", "Djavan"),
            item("studio", "Oceano", "Djavan"),
        )
        val versions = SongVersions.pick("Oceano", "Djavan", candidates)
        assertEquals(
            listOf(
                "studio" to VersionKind.STUDIO,
                "clip" to VersionKind.VIDEO,
                "live" to VersionKind.LIVE,
                "acoustic" to VersionKind.ACOUSTIC,
                "remix" to VersionKind.REMIX,
                "cover" to VersionKind.COVER,
            ),
            versions.map { it.song.videoId to it.kind },
        )
    }

    @Test
    fun uploadsClosestToTheQueryComeFirst() {
        fun upload(id: String, title: String) = item(id, title, "Canal", song = false).copy(isUpload = true)
        val found = SongVersions.pickUploads(
            "Rogério Som preciso desabafar",
            listOf(
                upload("other", "ROGÉRIO SOM - Saudades"),
                item("official", "Preciso Desabafar", "Rogerio Som"),
                upload("same", "Rogerio Som - Preciso Desabafar"),
                upload("same", "Rogerio Som - Preciso Desabafar"),
            ),
        )
        assertEquals(listOf("same", "other"), found.map { it.videoId })
    }

    @Test
    fun featuredArtistIsNotACover() {
        val song = RemoteSong("x", "Samurai", listOf("Djavan", "Stevie Wonder"), null, null, null, true)
        assertEquals(VersionKind.STUDIO, SongVersions.kindOf(song, setOf("djavan")))
    }
}
