package dev.stash.app.data

import android.util.Log
import dev.stash.app.data.db.StashDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * After an item is converted to a secret, its old plaintext may still sit in FTS segments and the WAL.
 * Merging the FTS index and truncating the WAL (with secure_delete on, see DatabaseModule) removes it.
 * Best effort: failures are ignored because the secret itself is already encrypted.
 */
@Singleton
class DbScrubber @Inject constructor(private val db: StashDatabase) {
    suspend fun scrub() = withContext(Dispatchers.IO) {
        runCatching {
            val sdb = db.openHelper.writableDatabase
            sdb.execSQL("INSERT INTO items_fts(items_fts) VALUES('optimize')")
            sdb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        }.onFailure { Log.w("DbScrubber", "Scrub skipped; the secret itself is still encrypted", it) }
        Unit
    }
}
