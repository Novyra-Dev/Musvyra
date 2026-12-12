package dev.stash.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.stash.app.data.backup.BackupException
import dev.stash.app.data.backup.BackupRepository
import dev.stash.app.data.backup.ImportMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BackupViewModel @Inject constructor(private val repo: BackupRepository) : ViewModel() {
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** One-shot result messages for the snackbar. */
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /** The password array is wiped once the operation ends, whatever its outcome. */
    fun exportBackup(target: Uri, password: CharArray) = runOp(password) {
        val s = repo.export(target, password)
        "Backup saved: ${s.items} items, ${s.boards} boards"
    }

    fun importBackup(source: Uri, password: CharArray, mode: ImportMode) = runOp(password) {
        val s = repo.import(source, password, mode)
        "Restored ${s.items} items and ${s.boards} boards"
    }

    private fun runOp(password: CharArray, block: suspend () -> String) {
        viewModelScope.launch {
            _busy.value = true
            val message = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                e.message ?: "Backup failed"
            } catch (e: Exception) {
                "Backup failed (${e.javaClass.simpleName})"
            } finally {
                password.fill('\u0000')
                _busy.value = false
            }
            _messages.send(message)
        }
    }
}
