package dev.stash.app.ui.quick

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.stash.app.R
import dev.stash.app.data.ItemRepository
import dev.stash.app.data.settings.AppSettings
import dev.stash.app.data.settings.SettingsRepository
import dev.stash.app.ui.secret.BiometricGate
import dev.stash.app.ui.theme.StashThemeGate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class QuickCaptureViewModel @Inject constructor(
    private val repo: ItemRepository,
    settingsRepo: SettingsRepository,
) : ViewModel() {
    val settings: StateFlow<AppSettings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Waits for the saved clipboard setting (it may still be loading), then either opens the review sheet or saves at once. */
    fun routeClipboard(text: String, onReview: () -> Unit, onSaved: (Boolean) -> Unit) {
        viewModelScope.launch {
            val mode = settings.filterNotNull().first().clipboardMode
            if (mode == dev.stash.app.data.settings.ClipboardMode.REVIEW) onReview() else save(text, secret = false, onDone = onSaved)
        }
    }

    /** Saves into the default board. Calls [onDone] with true on success. Credentials are encrypted by the repository. */
    fun save(text: String, secret: Boolean, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val board = (settings.value ?: settings.filterNotNull().first()).defaultBoardId
            onDone(runCatching { repo.capture(text, boardId = board, secret = secret) }.isSuccess)
        }
    }
}

/**
 * A small bottom sheet for typing or pasting one item fast. Opened from the Quick Settings tile
 * or the launcher shortcut, so it must not need the main screen to be running.
 */
@AndroidEntryPoint
class QuickCaptureActivity : ComponentActivity() {
    private val vm: QuickCaptureViewModel by viewModels()

    companion object {
        const val EXTRA_PREFILL = "prefill_text"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StashThemeGate(vm.settings.collectAsStateWithLifecycle().value) {
                var text by rememberSaveable { mutableStateOf(intent.getStringExtra(EXTRA_PREFILL).orEmpty()) }
                var secret by rememberSaveable { mutableStateOf(false) }
                var saving by remember { mutableStateOf(false) }
                val clipboard = LocalClipboardManager.current
                val focus = remember { FocusRequester() }
                val canSecret = remember { BiometricGate.isAvailable(this@QuickCaptureActivity) }
                LaunchedEffect(Unit) { focus.requestFocus() }

                Box(Modifier.fillMaxSize().clickable { finish() }, contentAlignment = Alignment.BottomCenter) {
                    Column(
                        Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .clickable(enabled = false) {}
                            .padding(20.dp).navigationBarsPadding().imePadding(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            getString(R.string.quick_capture_title),
                            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium,
                        )
                        OutlinedTextField(
                            text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus),
                            minLines = 3, maxLines = 8,
                            placeholder = { Text(getString(R.string.quick_capture_hint)) },
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { clipboard.getText()?.text?.let { text = it } },
                                Modifier.heightIn(min = 48.dp),
                            ) { Text(getString(R.string.quick_capture_paste)) }
                            Spacer(Modifier.weight(1f))
                            Row(
                                Modifier.heightIn(min = 48.dp).toggleable(
                                    value = secret, enabled = canSecret, role = Role.Switch, onValueChange = { secret = it },
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(getString(R.string.quick_capture_secret), style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = secret, onCheckedChange = null, enabled = canSecret)
                            }
                        }
                        Button(
                            onClick = {
                                saving = true
                                vm.save(text, secret) { ok ->
                                    Toast.makeText(
                                        this@QuickCaptureActivity,
                                        getString(if (ok) R.string.quick_capture_saved else R.string.quick_capture_failed),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    if (ok) finish() else saving = false
                                }
                            },
                            enabled = text.isNotBlank() && !saving,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(getString(R.string.quick_capture_save)) }
                    }
                }
            }
        }
    }
}
