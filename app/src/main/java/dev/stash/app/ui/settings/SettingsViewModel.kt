package dev.stash.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.stash.app.data.ItemRepository
import dev.stash.app.data.db.BoardEntity
import dev.stash.app.data.settings.AppSettings
import dev.stash.app.data.settings.ClipboardMode
import dev.stash.app.data.settings.FontSize
import dev.stash.app.data.settings.SettingsRepository
import dev.stash.app.data.settings.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    items: ItemRepository,
) : ViewModel() {
    /** `null` until the first read finishes; started eagerly so it is ready by the first frame. */
    val settings: StateFlow<AppSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val boards: StateFlow<List<BoardEntity>> =
        items.boards.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { repo.setTheme(mode) } }
    fun setFontSize(size: FontSize) { viewModelScope.launch { repo.setFontSize(size) } }
    fun setDefaultBoard(id: Long?) { viewModelScope.launch { repo.setDefaultBoard(id) } }
    fun setAutoCloseShare(on: Boolean) { viewModelScope.launch { repo.setAutoCloseShare(on) } }
    fun setClipboardMode(mode: ClipboardMode) { viewModelScope.launch { repo.setClipboardMode(mode) } }
}
