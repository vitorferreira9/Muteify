package com.muteify.app.data.repository

import com.muteify.app.core.database.entity.PlaylistTrackEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class MergeUserEntriesTest {

    private fun source(id: Long, position: Int) = PlaylistTrackEntity(7, position, id)
    private fun mine(id: Long, position: Int) = PlaylistTrackEntity(7, position, id, userAdded = true)

    private fun merge(current: List<PlaylistTrackEntity>, from: List<Long>) =
        mergeUserEntries(current, from).map { (if (it.userAdded) "u" else "s") + it.trackId }

    @Test
    fun sourceSongAtTheUsersPlaceMovesDownOne() {
        // Mine is 2nd; the source now has a new song 2nd: it goes 3rd, after mine.
        val current = listOf(source(1, 0), mine(100, 1), source(2, 2))
        assertEquals(listOf("s1", "u100", "s9", "s2"), merge(current, listOf(1, 9, 2)))
    }

    @Test
    fun userSongsKeepTheirPlacesWhenTheSourceRemovesAndReorders() {
        val current = listOf(mine(100, 0), source(1, 1), source(2, 2), mine(101, 3), source(3, 4))
        assertEquals(listOf("u100", "s3", "s1", "u101"), merge(current, listOf(3, 1)))
    }

    @Test
    fun userSongsPastTheEndGoLastInOrder() {
        val current = listOf(source(1, 0), source(2, 1), source(3, 2), mine(100, 3), mine(101, 4))
        assertEquals(listOf("s1", "u100", "u101"), merge(current, listOf(1)))
    }

    @Test
    fun sourceAddedAtTheEndFollowsTheUsersLastSong() {
        val current = listOf(source(1, 0), source(2, 1), mine(100, 2))
        assertEquals(listOf("s1", "s2", "u100", "s3"), merge(current, listOf(1, 2, 3)))
    }

    @Test
    fun withoutUserSongsTheSourceOrderIsKept() {
        assertEquals(listOf("s3", "s1", "s1"), merge(listOf(source(1, 0)), listOf(3, 1, 1)))
    }
}
