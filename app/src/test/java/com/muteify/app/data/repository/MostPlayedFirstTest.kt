package com.muteify.app.data.repository

import com.muteify.app.domain.model.PlaylistSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class MostPlayedFirstTest {
    private fun playlist(id: Long) = PlaylistSummary(id, "P$id", null, "Spotify", null, 0, 0, updatedAt = 100 - id)

    private val all = (1L..10L).map(::playlist)

    @Test
    fun mostPlayedComeFirstThenLatest() {
        val result = mostPlayedFirst(listOf(7, 3), all, 8).map { it.id }
        assertEquals(listOf(7L, 3L, 1L, 2L, 4L, 5L, 6L, 8L), result)
    }

    @Test
    fun deletedPlaylistsInHistoryAreSkipped() {
        val result = mostPlayedFirst(listOf(42, 2), all, 3).map { it.id }
        assertEquals(listOf(2L, 1L, 3L), result)
    }

    @Test
    fun fewerPlaylistsThanCount() {
        assertEquals(2, mostPlayedFirst(emptyList(), all.take(2), 8).size)
    }
}
