// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
package app.nagisumi.music

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistOccurrenceTest {
    @Test fun movingAnIdenticalCopyDoesNotMoveTheOtherCopyOrTheQueueSnapshot() {
        val first = PlaylistOccurrence("first", 7L)
        val duplicate = PlaylistOccurrence("duplicate", 7L)
        val third = PlaylistOccurrence("third", 9L)
        val saved = listOf(first, duplicate, third)
        val queue = saved.map { it.mediaId }
        val moved = movePlaylistOccurrence(saved, "duplicate", 1)
        assertEquals(listOf(first, third, duplicate), moved)
        assertEquals(listOf(7L, 7L, 9L), queue)
        assertEquals(listOf(first, third), moved.filterNot { it.key == "duplicate" })
    }

    @Test fun staleOrOutOfRangeMovesDoNotChangeSavedOrder() {
        val saved = listOf(PlaylistOccurrence("first", 1L), PlaylistOccurrence("last", 2L))
        assertEquals(saved, movePlaylistOccurrence(saved, "missing", -1))
        assertEquals(saved, movePlaylistOccurrence(saved, "first", -1))
        assertEquals(saved, movePlaylistOccurrence(saved, "last", 1))
        assertEquals(saved, movePlaylistOccurrence(saved, "last", 10))
    }
}
