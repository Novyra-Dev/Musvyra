package dev.stash.app.ui.home

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.stash.app.reminder.ReminderNotifier
import dev.stash.app.reminder.ReminderRouter
import dev.stash.app.ui.boards.BoardsScreen
import dev.stash.app.ui.boards.BoardsViewModel
import dev.stash.app.ui.detail.DetailScreen
import dev.stash.app.ui.detail.DetailViewModel
import dev.stash.app.ui.settings.ArchiveScreen
import dev.stash.app.ui.settings.BackupScreen
import dev.stash.app.ui.settings.BackupViewModel
import dev.stash.app.ui.settings.ArchiveViewModel
import dev.stash.app.ui.settings.SettingsScreen
import dev.stash.app.ui.settings.SettingsViewModel
import dev.stash.app.ui.settings.TrashScreen
import dev.stash.app.ui.settings.TrashViewModel
import dev.stash.app.ui.theme.SplashOverlay
import dev.stash.app.ui.theme.StashThemeGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Top-level destinations. Archive is reached from Settings, so Back from it returns there. */
enum class Screen { HOME, BOARDS, SETTINGS, ARCHIVE, TRASH, BACKUP, DETAIL }

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val home: HomeViewModel by viewModels()
    private val boardsVm: BoardsViewModel by viewModels()
    private val settingsVm: SettingsViewModel by viewModels()
    private val archiveVm: ArchiveViewModel by viewModels()
    private val trashVm: TrashViewModel by viewModels()
    private val backupVm: BackupViewModel by viewModels()
    private val detailVm: DetailViewModel by viewModels()

    /** System file picker: the user chooses where the .md goes, so no storage permission is needed. */
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val board = boardsVm.pendingExport
        if (uri == null || board == null) return@registerForActivityResult
        lifecycleScope.launch {
            val md = boardsVm.markdown(board.id) ?: return@launch
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(contentResolver.openOutputStream(uri)).use { it.write(md.toByteArray(Charsets.UTF_8)) }
                }.isSuccess
            }
            Toast.makeText(this@MainActivity, if (ok) "Exported ${board.name}" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** A notification tap carries the item id; the UI opens it once it's composed. */
    private fun handleIntent(intent: Intent?) {
        val key = ReminderNotifier.EXTRA_OPEN_ID
        val id = intent?.getLongExtra(key, -1L) ?: -1L
        // Remove it so a rotation or recreation doesn't open the same item again.
        intent?.removeExtra(key)
        if (id >= 0) ReminderRouter.request(id)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            StashThemeGate(settingsVm.settings.collectAsStateWithLifecycle().value) {
                Surface(Modifier.fillMaxSize()) {
                    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
                    var detailId by rememberSaveable { mutableStateOf<Long?>(null) }
                    var splash by rememberSaveable { mutableStateOf(true) }
                    val openRequest by ReminderRouter.open.collectAsStateWithLifecycle()
                    LaunchedEffect(openRequest) {
                        openRequest?.let { id ->
                            detailId = id
                            detailVm.open(id)
                            screen = Screen.DETAIL
                            ReminderRouter.consume()
                        }
                    }
                    BackHandler(enabled = screen != Screen.HOME) {
                        screen = when (screen) {
                            Screen.ARCHIVE, Screen.TRASH, Screen.BACKUP -> Screen.SETTINGS
                            else -> Screen.HOME
                        }
                    }
                    Box(Modifier.fillMaxSize()) {
                    when (screen) {
                        Screen.HOME -> HomeScreen(
                            vm = home,
                            onOpenBoards = { screen = Screen.BOARDS },
                            onOpenSettings = { screen = Screen.SETTINGS },
                            onOpenItem = { id -> detailId = id; detailVm.open(id); screen = Screen.DETAIL },
                        )
                        Screen.BOARDS -> BoardsScreen(
                            vm = boardsVm,
                            onBack = { screen = Screen.HOME },
                            onExport = { board ->
                                boardsVm.pendingExport = board
                                exportLauncher.launch(board.name.replace(Regex("[^A-Za-z0-9 _-]"), "_") + ".md")
                            },
                        )
                        Screen.SETTINGS -> SettingsScreen(
                            vm = settingsVm,
                            onBack = { screen = Screen.HOME },
                            onOpenArchive = { screen = Screen.ARCHIVE },
                            onOpenTrash = { screen = Screen.TRASH },
                            onOpenBackup = { screen = Screen.BACKUP },
                        )
                        Screen.ARCHIVE -> ArchiveScreen(vm = archiveVm, onBack = { screen = Screen.SETTINGS })
                        Screen.TRASH -> TrashScreen(vm = trashVm, onBack = { screen = Screen.SETTINGS })
                        Screen.BACKUP -> BackupScreen(vm = backupVm, onBack = { screen = Screen.SETTINGS })
                        Screen.DETAIL -> {
                            val id = detailId
                            // After process death or rotation the view model forgets the id; re-select it.
                            LaunchedEffect(id) { if (id == null) screen = Screen.HOME else detailVm.open(id) }
                            if (id != null) DetailScreen(vm = detailVm, itemId = id, onBack = { screen = Screen.HOME })
                        }
                    }
                    if (splash) SplashOverlay { splash = false }
                    }
                }
            }
        }
    }
}
