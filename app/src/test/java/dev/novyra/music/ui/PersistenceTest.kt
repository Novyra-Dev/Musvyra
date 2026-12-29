package dev.novyra.music.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistenceTest {
    @Test fun idsSkipBrokenEntries() {
        assertEquals(listOf(1L, 2L, 3L), parseIds("1, 2,x,3"))
        assertTrue(parseIds(null).isEmpty())
        assertTrue(parseIds("").isEmpty())
    }

    @Test fun playCountsSkipBrokenEntries() {
        assertEquals(mapOf(5L to 2, 7L to 1), parseCounts("5:2,7:1,bad,9:x"))
        assertTrue(parseCounts(null).isEmpty())
    }

    @Test fun playCountsRoundTrip() {
        val counts = mapOf(5L to 2, 7L to 1)
        assertEquals("5:2,7:1", countsToString(counts))
        assertEquals(counts, parseCounts(countsToString(counts)))
    }

    @Test fun playlistsRoundTrip() {
        val lists = listOf(Playlist("Gym", listOf(1, 2, 3)), Playlist("Empty", emptyList()))
        assertEquals(lists, parsePlaylists(playlistsToString(lists)))
    }

    @Test fun damagedPlaylistDataGivesEmptyList() {
        assertTrue(parsePlaylists("garbage").isEmpty())
        assertTrue(parsePlaylists(null).isEmpty())
    }

    @Test fun playlistOrderIsKept() {
        val ordered = listOf(Playlist("Order", listOf(9, 3, 7, 1)))
        assertEquals(listOf(9L, 3L, 7L, 1L), parsePlaylists(playlistsToString(ordered)).single().ids)
    }
}
