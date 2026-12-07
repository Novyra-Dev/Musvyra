package dev.novyra.music.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val mediaId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val composer: String,
    val genre: String,
    val durationMs: Long,
    val contentUri: String,
    val albumId: Long,
    val folderPath: String,
    @ColumnInfo(defaultValue = "0") val dateAddedSeconds: Long = 0L
)
