package dev.stash.app.ui.quick

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: saves the clipboard in one tap. */
class SaveClipboardTileService : TileService() {
    override fun onStartListening() {
        // Active when the clipboard holds something to save. Android may not report another app's clip, so this can be a best guess.
        val cm = getSystemService(android.content.ClipboardManager::class.java)
        val hasClip = cm?.hasPrimaryClip() == true
        qsTile?.let { it.state = if (hasClip) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; it.updateTile() }
    }

    override fun onClick() {
        if (isLocked) unlockAndRun { open() } else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val intent = Intent(this, SaveClipboardActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
