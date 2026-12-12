package dev.stash.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.stash.app.data.ItemRepository
import dev.stash.app.data.db.BoardEntity
import dev.stash.app.data.db.ItemEntity
import dev.stash.app.data.secret.SecretPayload
import dev.stash.app.data.secret.SecretSession
import dev.stash.app.data.settings.SettingsRepository
import dev.stash.app.domain.SortOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

enum class DateFilter(val label: String) {
    ANY("Any time"), TODAY("Today"), WEEK("7 days"), MONTH("30 days");

    /** Lower bound (epoch millis) for item creation time. */
    fun since(now: Long = System.currentTimeMillis()): Long = when (this) {
        ANY -> 0L
        TODAY -> Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        WEEK -> now - 7L * 86_400_000L
        MONTH -> now - 30L * 86_400_000L
    }
}

data class Filters(val type: String? = null, val boardId: Long? = null, val date: DateFilter = DateFilter.ANY)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repo: ItemRepository,
    private val settings: SettingsRepository,
    val session: SecretSession,
) : ViewModel() {
    /** One-shot user-visible failures (e.g. the Keystore refused to encrypt). */
    val errors = MutableSharedFlow<String>(extraBufferCapacity = 4)

    val query = MutableStateFlow("")
    val filters = MutableStateFlow(Filters())

    val boards: StateFlow<List<BoardEntity>> =
        repo.boards.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** How many rows the current query may show. Grows by one page at a time, reset when the search changes. */
    private val limit = MutableStateFlow(ItemRepository.PAGE_SIZE)
    val sort = MutableStateFlow(SortOrder.NEWEST)

    val items: StateFlow<List<ItemEntity>> =
        combine(query.debounce(80), filters, limit, sort) { q, f, l, s -> Pair(Triple(q, f, l), s) }
            .flatMapLatest { (qfl, s) ->
                val (q, f, l) = qfl
                repo.search(q, f.type, f.boardId, f.date.since(), l, s)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Called when the user nears the end of the list. Only asks for more if the last page was full. */
    fun loadMore() {
        if (items.value.size >= limit.value) limit.update { it + ItemRepository.PAGE_SIZE }
    }

    private fun resetPaging() { limit.value = ItemRepository.PAGE_SIZE }

    fun cycleSort() { sort.update { it.next() }; resetPaging() }
    fun togglePin(item: ItemEntity) { viewModelScope.launch { repo.setPinned(item.id, !item.pinned) } }

    fun setQuery(q: String) { query.value = q; resetPaging() }
    fun setType(type: String?) { filters.update { it.copy(type = type) }; resetPaging() }
    fun setBoard(id: Long?) { filters.update { it.copy(boardId = id) }; resetPaging() }
    fun setDate(d: DateFilter) { filters.update { it.copy(date = d) }; resetPaging() }

    fun archive(item: ItemEntity) { viewModelScope.launch { repo.setArchived(item.id, true) } }
    fun unarchive(id: Long) { viewModelScope.launch { repo.setArchived(id, false) } }
    fun delete(item: ItemEntity) { viewModelScope.launch { repo.delete(item.id) } }
    fun restore(item: ItemEntity) { viewModelScope.launch { repo.restore(item) } }
    suspend fun reveal(item: ItemEntity): SecretPayload? = repo.reveal(item)
    fun makeSecret(id: Long) { viewModelScope.launch { runCatching { repo.makeSecret(id) }.onFailure { errors.tryEmit("Couldn't encrypt this item") } } }
    fun removeSecret(id: Long) { viewModelScope.launch { runCatching { repo.removeSecret(id) }.onFailure { errors.tryEmit("Couldn't decrypt this item") } } }

    fun capture(text: String, secret: Boolean = false) {
        if (text.isBlank()) return
        // The board filter wins (you are "inside" that board); otherwise the default board from Settings.
        viewModelScope.launch {
            val board = filters.value.boardId ?: settings.settings.first().defaultBoardId
            runCatching { repo.capture(text, boardId = board, secret = secret) }
                .onFailure { errors.tryEmit("Couldn't save this item") }
        }
    }
}
