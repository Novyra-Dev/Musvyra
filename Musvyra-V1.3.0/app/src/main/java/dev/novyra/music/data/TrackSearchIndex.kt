package dev.novyra.music.data

import java.text.Normalizer
import java.util.Locale

/** Pre-normalized in-memory index. Build once per library update, query cheaply per keystroke. */
class TrackSearchIndex(tracks: List<TrackEntity>) {
    private data class Entry(
        val track: TrackEntity,
        val title: String,
        val artist: String,
        val album: String,
        val composer: String,
        val folder: String,
        val all: String
    )

    private val entries = tracks.map { track ->
        val title = normalize(track.title)
        val artist = normalize(track.artist)
        val album = normalize(track.album)
        val composer = normalize(track.composer)
        val folder = normalize(track.folderPath)
        Entry(track, title, artist, album, composer, folder,
            listOf(title, artist, album, composer, folder).filter(String::isNotBlank).joinToString(" "))
    }

    fun search(query: String, tab: String = "Songs", sortBy: String = "Title"): List<TrackEntity> {
        val tokens = normalize(query).split(' ').filter(String::isNotBlank)
        val matches = entries.asSequence()
            .filter { entry -> tokens.all { it in entry.all } }
            .map { entry -> entry.track to score(entry, tokens) }
            .sortedWith(compareByDescending<Pair<TrackEntity, Int>> { it.second }
                .thenBy { normalize(it.first.title) })
            .map { it.first }
            .toList()

        val grouped = when (tab) {
            "Albums" -> matches.distinctBy { normalize(it.album) + "|" + normalize(it.artist) }
            "Artists" -> matches.distinctBy { normalize(it.artist) }
            "Folders" -> matches.distinctBy { normalize(it.folderPath) }
            else -> matches
        }
        return when (sortBy) {
            "Artist" -> grouped.sortedBy { normalize(it.artist) }
            "Album" -> grouped.sortedWith(compareBy<TrackEntity> { normalize(it.album) }.thenBy { normalize(it.title) })
            "Recently added" -> grouped.sortedByDescending { it.dateAddedSeconds }
            else -> if (tokens.isEmpty()) grouped.sortedBy { normalize(it.title) } else grouped
        }
    }

    private fun score(entry: Entry, tokens: List<String>): Int = tokens.fold(0) { total, token ->
        total + when {
            entry.title == token -> 120
            entry.title.startsWith(token) -> 90
            entry.title.split(' ').any { it.startsWith(token) } -> 70
            token in entry.title -> 55
            entry.artist == token -> 50
            entry.artist.startsWith(token) -> 40
            token in entry.artist -> 32
            entry.album.startsWith(token) -> 25
            token in entry.album -> 20
            token in entry.composer || token in entry.folder -> 10
            else -> 0
        }
    }

    companion object {
        fun normalize(value: String): String = Normalizer.normalize(
            value.lowercase(Locale.ROOT), Normalizer.Form.NFD
        ).replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim().replace(Regex("\\s+"), " ")
    }
}
