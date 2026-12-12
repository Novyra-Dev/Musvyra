package dev.stash.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.stash.app.data.ItemRepository
import dev.stash.app.data.db.BoardEntity
import dev.stash.app.data.db.ItemEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Item detail. Activity-scoped like the other view models, so the shown item is chosen with [open]. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DetailViewModel @Inject constructor(private val repo: ItemRepository) : ViewModel() {
    private val currentId = MutableStateFlow<Long?>(null)

    /** One-shot user-visible failures. */
    val errors = MutableSharedFlow<String>(extraBufferCapacity = 4)

    val item: StateFlow<ItemEntity?> = currentId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repo.observe(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val boards: StateFlow<List<BoardEntity>> =
        repo.boards.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun open(id: Long) { currentId.value = id }

    fun saveNote(id: Long, note: String) = run("Couldn't save the note") { repo.setNote(id, note) }
    fun saveTags(id: Long, tags: String) = run("Couldn't save the tags") { repo.setTags(id, tags) }
    fun setBoard(id: Long, boardId: Long?) = run("Couldn't change the board") { repo.setBoard(id, boardId) }
    fun setReminder(id: Long, at: Long) = run("Couldn't set the reminder") { repo.setReminder(id, at) }
    fun clearReminder(id: Long) = run("Couldn't remove the reminder") { repo.clearReminder(id) }

    private fun run(error: String, block: suspend () -> Unit) {
        viewModelScope.launch { runCatching { block() }.onFailure { errors.tryEmit(error) } }
    }
}
