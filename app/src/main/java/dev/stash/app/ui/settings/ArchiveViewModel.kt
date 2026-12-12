package dev.stash.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.stash.app.data.ItemRepository
import dev.stash.app.data.db.ItemEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ArchiveViewModel @Inject constructor(private val repo: ItemRepository) : ViewModel() {
    val items: StateFlow<List<ItemEntity>> =
        repo.archived.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun unarchive(id: Long) { viewModelScope.launch { repo.setArchived(id, false) } }
    fun delete(item: ItemEntity) { viewModelScope.launch { repo.delete(item.id) } }
    /** Undo for [delete]: the entity is still flagged archived, so it returns to this list. */
    fun restore(item: ItemEntity) { viewModelScope.launch { repo.restore(item) } }
}
