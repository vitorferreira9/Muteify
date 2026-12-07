package com.muteify.app.feature.library

import com.muteify.app.domain.model.PlaylistFolder
import com.muteify.app.domain.model.PlaylistSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryEntriesTest {
    private fun playlist(id: Long, pinned: Boolean = false, folderId: Long? = null) =
        PlaylistSummary(id, "P$id", null, "Spotify", null, 0, 0, 0, pinned = pinned, folderId = folderId)

    private fun LibraryEntry.label() = when (this) {
        is LibraryEntry.Folder -> "f${folder.id}"
        is LibraryEntry.Playlist -> "p${playlist.id}"
    }

    private val folders = listOf(PlaylistFolder(1, "Rock", 1, pinned = false), PlaylistFolder(2, "Pagode", 0, pinned = true))
    private val playlists = listOf(playlist(10), playlist(11, pinned = true), playlist(12, folderId = 1), playlist(13, folderId = 99))

    @Test
    fun topLevelPutsPinnedFirstThenFoldersThenPlaylists() {
        val labels = libraryEntries(playlists, folders, folderId = null).map { it.label() }
        // p13's folder is gone, so it shows at the top level.
        assertEquals(listOf("f2", "p11", "f1", "p10", "p13"), labels)
    }

    @Test
    fun insideAFolderOnlyItsPlaylists() {
        assertEquals(listOf("p12"), libraryEntries(playlists, folders, folderId = 1).map { it.label() })
    }
}
