package dev.novyra.music.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE") fun observeAll(): Flow<List<TrackEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertAll(items: List<TrackEntity>)
    @Query("DELETE FROM tracks") suspend fun clear()
    @Query("SELECT mediaId FROM tracks") suspend fun allIds(): List<Long>
    @Query("DELETE FROM tracks WHERE mediaId IN (:ids)") suspend fun deleteByIds(ids: List<Long>)
    @Transaction
    suspend fun sync(items: List<TrackEntity>) {
        if (items.isEmpty()) {
            clear()
            return
        }
        upsertAll(items)
        val present = items.asSequence().map { it.mediaId }.toHashSet()
        allIds().filterNot { it in present }.chunked(900).forEach { stale ->
            if (stale.isNotEmpty()) deleteByIds(stale)
        }
    }
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE") suspend fun snapshot(): List<TrackEntity>
    @Query("SELECT COUNT(*) FROM tracks") suspend fun count(): Int
}
