package dev.stash.app.ui.boards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.stash.app.data.ItemRepository
import dev.stash.app.data.db.BoardEntity
import dev.stash.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BoardsViewModel @Inject constructor(
    private val repo: ItemRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val boards: StateFlow<List<BoardEntity>> =
        repo.boards.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Board awaiting the result of the system "create document" picker. */
    var pendingExport: BoardEntity? = null

    fun create(name: String) { if (name.isNotBlank()) viewModelScope.launch { repo.createBoard(name) } }
    fun rename(id: Long, name: String) { if (name.isNotBlank()) viewModelScope.launch { repo.renameBoard(id, name) } }
    fun delete(id: Long) {
        viewModelScope.launch {
            repo.deleteBoard(id)
            settings.clearDefaultBoardIf(id)
        }
    }
    suspend fun markdown(id: Long): String? = repo.exportBoard(id)
}
