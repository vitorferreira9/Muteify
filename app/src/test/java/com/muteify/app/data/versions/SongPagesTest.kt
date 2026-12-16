package com.muteify.app.data.versions

import com.muteify.app.domain.catalog.RemoteSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongPagesTest {

    private fun song(title: String, artist: String, album: String) =
        RemoteSong("v", title, listOf(artist), album, null, null, isSong = true, albumId = "id-$album")

    private val songs = listOf(
        song("Samurai", "Outro", "Covers"),
        song("Samurai (Ao Vivo)", "Djavan", "Ao Vivo"),
        song("Samurai", "Djavan", "Luz"),
    )

    private fun pick(album: String?) = SongPages.pickAlbum(songs, "Samurai", "Djavan, Stevie Wonder", album)?.second

    @Test
    fun theAlbumTheSongWasSavedWithWins() = assertEquals("Luz", pick("Luz (Remastered)"))

    @Test
    fun withoutOneTheFirstOfTheArtistIsUsed() = assertEquals("Ao Vivo", pick(null))

    @Test
    fun anotherSongHasNoAlbum() = assertNull(SongPages.pickAlbum(songs, "Oceano", "Djavan", null))
}
