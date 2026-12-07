package com.muteify.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncChangeTest {

    @Test
    fun countsAddedAndRemovedTracks() {
        assertEquals(SyncChange(added = 2, removed = 1), SyncChange.between(listOf(1, 2, 3), listOf(1, 3, 4, 5)))
    }

    @Test
    fun reorderIsNeitherAddedNorRemoved() {
        assertEquals(SyncChange(0, 0), SyncChange.between(listOf(1, 2, 3), listOf(3, 1, 2)))
    }

    @Test
    fun duplicatesCountOnce() {
        assertEquals(SyncChange(added = 1, removed = 0), SyncChange.between(listOf(1, 2), listOf(1, 2, 2, 7, 7)))
    }
}
