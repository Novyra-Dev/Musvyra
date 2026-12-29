package dev.novyra.music.ui

import dev.novyra.music.data.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackExtrasTest {
    private fun track(title: String = "Title", artist: String = "Artist", album: String = "Album") = TrackEntity(
        mediaId = 1, title = title, artist = artist, album = album, composer = "", genre = "",
        durationMs = 180_000, contentUri = "content://media/external/audio/media/1", albumId = 0, folderPath = "Music"
    )

    // ---------- lyrics ----------

    @Test fun parsesTimestampsWithAndWithoutFractions() {
        val lines = parseLrc("[00:12.50]Hello\n[01:05]World")
        assertEquals(listOf(LrcLine(12_500, "Hello"), LrcLine(65_000, "World")), lines)
    }

    @Test fun parsesThreeDigitAndOneDigitFractions() {
        assertEquals(250L, parseLrc("[00:01.250]A").single().timeMs - 1_000)
        assertEquals(500L, parseLrc("[00:01.5]A").single().timeMs - 1_000)
    }

    @Test fun oneLineCanCarryManyTimestamps() {
        val lines = parseLrc("[00:10.00][00:20.00]Chorus")
        assertEquals(listOf(LrcLine(10_000, "Chorus"), LrcLine(20_000, "Chorus")), lines)
    }

    @Test fun linesAreSortedByTime() {
        val lines = parseLrc("[00:30.00]Later\n[00:05.00]Earlier")
        assertEquals(listOf("Earlier", "Later"), lines.map { it.text })
    }

    @Test fun appliesOffsetTagAndClampsAtZero() {
        assertEquals(1_500L, parseLrc("[offset:+500]\n[00:01.00]A").single().timeMs)
        assertEquals(0L, parseLrc("[offset:-2000]\n[00:01.00]A").single().timeMs)
    }

    @Test fun ignoresByteOrderMarkAndTextWithoutTimestamps() {
        assertEquals(1, parseLrc("\uFEFF[00:01.00]A").size)
        assertTrue(parseLrc("[ar:Someone]\nplain text").isEmpty())
    }

    @Test fun activeLineFollowsPlaybackPosition() {
        val lines = parseLrc("[00:10.00]A\n[00:20.00]B")
        assertEquals(-1, activeLyricIndex(lines, 5_000))
        assertEquals(0, activeLyricIndex(lines, 10_000))
        assertEquals(0, activeLyricIndex(lines, 19_999))
        assertEquals(1, activeLyricIndex(lines, 60_000))
    }

    // ---------- info edits ----------

    @Test fun overrideReplacesOnlyFilledFields() {
        val edited = applyOverride(track(), TrackOverride(title = "New", artist = "", album = "  ".trim()))
        assertEquals("New", edited.title)
        assertEquals("Artist", edited.artist)
        assertEquals("Album", edited.album)
    }

    @Test fun noOverrideLeavesTrackUntouched() = assertEquals(track(), applyOverride(track(), null))

    @Test fun overridesSurviveEncodeAndParse() {
        val map = mapOf(7L to TrackOverride("T", "A", "L"), 9L to TrackOverride("", "Only artist", ""))
        assertEquals(map, parseOverrides(encodeOverrides(map)))
    }

    @Test fun brokenOverrideDataGivesEmptyMap() {
        assertTrue(parseOverrides("not json").isEmpty())
        assertTrue(parseOverrides(null).isEmpty())
    }

    @Test fun lyricLinksSurviveEncodeAndParse() {
        val map = mapOf(3L to "content://docs/a.lrc", 4L to "content://docs/b.lrc")
        assertEquals(map, parseLyricUris(encodeLyricUris(map)))
        assertTrue(parseLyricUris("{{").isEmpty())
    }
}
