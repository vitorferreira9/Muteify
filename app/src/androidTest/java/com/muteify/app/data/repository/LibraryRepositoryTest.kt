package com.muteify.app.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.muteify.app.core.database.MuteifyDatabase
import com.muteify.app.domain.model.MusicProvider
import com.muteify.app.domain.model.ImportedTrack
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryRepositoryTest {
    private lateinit var db: MuteifyDatabase
    private lateinit var repository: LibraryRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, MuteifyDatabase::class.java).build()
        repository = LibraryRepository(db, clock = { 1_000L })
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun savesPlaylistKeepingOrderAndDuplicates() = runTest {
        val id = repository.saveImportedPlaylist(
            name = "Mix",
            provider = MusicProvider.SPOTIFY,
            sourceUrl = URL,
            items = listOf(
                ImportedTrack("One", "A", album = "First", durationMs = 1_000),
                ImportedTrack("Two", "B"),
                ImportedTrack("one", "a"),
            ),
        )
        val entries = repository.observePlaylistEntries(id).first()
        assertEquals(listOf("One", "Two", "One"), entries.map { it.track.title })
        assertEquals("Repeated title/artist reuses one track row", entries[0].track.id, entries[2].track.id)

        val summary = repository.observePlaylist(id).first()!!
        assertEquals(3, summary.trackCount)
        assertEquals(2, repository.observeArtists().first().size)
        assertEquals("First", repository.observeAlbums().first().single().title)
    }

    @Test
    fun reusesTracksAcrossPlaylistsByProviderId() = runTest {
        val track = ImportedTrack("Song", "Artist", provider = "spotify", externalId = "abc")
        repository.saveImportedPlaylist("P1", MusicProvider.SPOTIFY, URL, listOf(track))
        repository.saveImportedPlaylist("P2", MusicProvider.YOUTUBE, URL, listOf(track.copy(title = "Song (Remastered)")))
        assertEquals(1, repository.observeRecentTracks(10).first().size)
    }

    @Test
    fun exactVersionIsItsOwnTrack() = runTest {
        val studio = ImportedTrack("Oceano", "Djavan", provider = "youtube_music", externalId = "studio")
        val live = studio.copy(album = "Djavan Ao Vivo", externalId = "live")
        val studioId = repository.trackIdFor(studio)
        assertEquals("Same title and artist reuses the song", studioId, repository.trackIdFor(live))
        val liveId = repository.trackIdFor(live.copy(externalId = "live2"), exact = true)
        assertTrue("A picked version is saved apart", liveId != studioId)
        assertEquals(liveId, repository.trackIdFor(live.copy(externalId = "live2"), exact = true))
    }

    @Test
    fun resyncKeepsSongsTheUserAdded() = runTest {
        val a = ImportedTrack("A", "X", provider = "spotify", externalId = "a")
        val b = ImportedTrack("B", "X", provider = "spotify", externalId = "b")
        val c = ImportedTrack("C", "X", provider = "spotify", externalId = "c")
        val id = repository.saveImportedPlaylist("P", MusicProvider.SPOTIFY, URL, listOf(a, b))
        val mine = repository.trackIdFor(ImportedTrack("Mine", "Me"))
        repository.addTrackToPlaylist(id, mine)
        repository.moveInPlaylist(id, from = 2, to = 1)
        assertNull("The user's song alone is no change at the source", repository.previewResync(id, listOf(a, b)))

        assertEquals(SyncChange(added = 1, removed = 0), repository.previewResync(id, listOf(a, c, b)))
        assertEquals("A preview saves nothing", listOf("A", "Mine", "B"), repository.observePlaylistEntries(id).first().map { it.track.title })

        repository.resyncPlaylist(id, listOf(a, c, b), artworkUrl = null)
        val entries = repository.observePlaylistEntries(id).first()
        assertEquals(listOf("A", "Mine", "C", "B"), entries.map { it.track.title })
        assertEquals(listOf(false, true, false, false), entries.map { it.userAdded })
    }

    @Test
    fun favoritesAndDeletion() = runTest {
        val id = repository.saveImportedPlaylist("P", MusicProvider.SPOTIFY, URL, listOf(ImportedTrack("T", "A")))
        val trackId = repository.observePlaylistEntries(id).first().single().track.id

        repository.setFavorite(trackId, true)
        assertTrue(repository.observeFavorites().first().single().isFavorite)

        repository.renamePlaylist(id, "  Renamed ")
        assertEquals("Renamed", repository.observePlaylist(id).first()!!.name)

        repository.deletePlaylist(id)
        assertNull(repository.observePlaylist(id).first())
        assertEquals("Tracks stay in the library", 1, repository.observeFavorites().first().size)
    }

    @Test
    fun sameProviderIdReusesTrackEvenWhenTitleDiffers() = runTest {
        val first = ImportedTrack("Song", "A", provider = "spotify", externalId = "abc")
        repository.saveImportedPlaylist("P1", MusicProvider.SPOTIFY, URL, listOf(first))
        repository.saveImportedPlaylist("P2", MusicProvider.SPOTIFY, URL, listOf(first.copy(title = "Song - Live")))
        assertEquals(1, repository.observeRecentTracks(10).first().size)
    }

    @Test
    fun ownCoverOutlivesASyncAndGivesTheCurrentCoverBack() = runTest {
        val song = ImportedTrack("A", "X", provider = "spotify", externalId = "a")
        val id = repository.saveImportedPlaylist("P", MusicProvider.SPOTIFY, URL, listOf(song))
        repository.setOwnCover(id, "file:///mine.jpg")
        repository.resyncPlaylist(id, listOf(song), artworkUrl = "https://new")
        assertEquals("file:///mine.jpg", repository.observePlaylist(id).first()?.artworkUrl)
        assertEquals(listOf("file:///mine.jpg"), repository.ownCovers())

        repository.setOwnCover(id, null)
        assertEquals("https://new", repository.observePlaylist(id).first()?.artworkUrl)
    }

    private companion object {
        const val URL = "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"
    }
}
