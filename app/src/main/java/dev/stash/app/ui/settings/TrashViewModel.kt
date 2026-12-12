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
class TrashViewModel @Inject constructor(private val repo: ItemRepository) : ViewModel() {
    val items: StateFlow<List<ItemEntity>> =
        repo.trashed.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun restore(item: ItemEntity) { viewModelScope.launch { repo.restore(item) } }
    fun deleteForever(id: Long) { viewModelScope.launch { repo.deleteForever(id) } }
    fun emptyTrash() { viewModelScope.launch { repo.emptyTrash() } }
}
