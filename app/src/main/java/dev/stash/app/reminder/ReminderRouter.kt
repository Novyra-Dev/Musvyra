package dev.stash.app.reminder

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Carries "open this item" from a notification tap into the UI. */
object ReminderRouter {
    private val _open = MutableStateFlow<Long?>(null)
    val open: StateFlow<Long?> = _open.asStateFlow()

    fun request(id: Long) { _open.value = id }
    fun consume() { _open.value = null }
}
