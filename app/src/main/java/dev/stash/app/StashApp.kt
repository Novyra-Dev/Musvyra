package dev.stash.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.stash.app.data.ImageStore
import dev.stash.app.data.ItemRepository
import dev.stash.app.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class StashApp : Application() {
    @Inject lateinit var repo: ItemRepository
    @Inject lateinit var images: ImageStore
    @Inject @field:ApplicationScope lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        dev.stash.app.reminder.ReminderNotifier.ensureChannel(this)
        // Off the main thread so startup stays fast.
        scope.launch(Dispatchers.IO) {
            runCatching { repo.purgeOldTrash() }.onFailure { android.util.Log.w("StashApp", "Trash cleanup skipped", it) }
            runCatching { images.purgeOrphans(repo.imageNames().toSet()) }.onFailure { android.util.Log.w("StashApp", "Image cleanup skipped", it) }
            // The local-AI feature was removed: free the model files and settings it may have left behind.
            runCatching { java.io.File(filesDir, "llm").deleteRecursively() }
            runCatching { java.io.File(filesDir, "datastore/llm.preferences_pb").delete() }
        }
    }
}
