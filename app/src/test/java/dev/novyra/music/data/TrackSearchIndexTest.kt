package dev.novyra.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSearchIndexTest {
    private fun track(id: Long, title: String, artist: String, album: String = "Album", folder: String = "Music/Rock") =
        TrackEntity(id, title, artist, album, "", "", 180_000, "content://audio/$id", id, folder, id)

    @Test fun searchIsCaseAndAccentInsensitive() {
        val index = TrackSearchIndex(listOf(track(1, "Été Noir", "Novyra"), track(2, "Other", "Someone")))
        assertEquals(listOf(1L), index.search("ETE noir").map { it.mediaId })
    }

    @Test fun allQueryTokensMustMatchAcrossMetadata() {
        val index = TrackSearchIndex(listOf(track(1, "Midnight", "Artist One"), track(2, "Midnight", "Different")))
        assertEquals(listOf(1L), index.search("midnight one").map { it.mediaId })
    }

    @Test fun albumGroupingKeepsSameNamedAlbumsByDifferentArtists() {
        val index = TrackSearchIndex(listOf(track(1, "A", "Artist One", "Greatest Hits"), track(2, "B", "Artist Two", "Greatest Hits")))
        assertEquals(2, index.search("", tab = "Albums").size)
    }

    @Test fun emptySearchReturnsAllTracks() {
        val index = TrackSearchIndex(listOf(track(1, "One", "A"), track(2, "Two", "B")))
        assertTrue(index.search("   ").size == 2)
    }
}
