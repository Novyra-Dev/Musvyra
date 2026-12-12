package dev.stash.app.ui.share

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.stash.app.data.ImageCaptureService
import dev.stash.app.data.ItemRepository
import dev.stash.app.data.db.BoardEntity
import dev.stash.app.data.settings.AppSettings
import dev.stash.app.data.settings.SettingsRepository
import dev.stash.app.domain.SecretDetector
import dev.stash.app.domain.SharedText
import dev.stash.app.ui.secret.BiometricGate
import dev.stash.app.ui.theme.StashThemeGate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ShareViewModel @Inject constructor(
    private val repo: ItemRepository,
    private val imageService: ImageCaptureService,
    settingsRepo: SettingsRepository,
) : ViewModel() {
    /** Loaded eagerly so the theme and default board are known before the first save. */
    val settings: StateFlow<AppSettings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val _secret = MutableStateFlow(false)
    /** Whether the saved item is (or is being) stored encrypted. */
    val secret: StateFlow<Boolean> = _secret
    /** True when the text looked like a credential and was therefore encrypted from the first write. */
    var autoDetected = false
        private set
    private val _board = MutableStateFlow<Long?>(null)
    /** True once the user changes the board or secret state; a touched sheet stays open. */
    private val _touched = MutableStateFlow(false)
    val touched: StateFlow<Boolean> = _touched
    val board: StateFlow<Long?> = _board

    /** The first saved item (the text item if there is text). The note and the secret switch act on it. */
    private val _savedId = MutableStateFlow<Long?>(null)
    val savedId: StateFlow<Long?> = _savedId
    private val _count = MutableStateFlow(0)
    /** How many items this share created: one for the text plus one per image. */
    val count: StateFlow<Int> = _count
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed
    val boards: StateFlow<List<BoardEntity>> =
        repo.boards.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private var started = false
    private var textId: Long? = null
    private var allIds: List<Long> = emptyList()

    /**
     * Saves everything one share carries: the text (with its link) as one item and every image as its own item.
     * Each image gets the post's link or first line as its note, so a post's pieces can be found together.
     * Guarded so rotation doesn't create duplicates.
     */
    fun save(text: String?, uris: List<Uri>) {
        if (started) return
        started = true
        viewModelScope.launch {
            val b = (settings.value ?: settings.filterNotNull().first()).defaultBoardId
            _board.value = b
            val ids = mutableListOf<Long>()
            if (text != null) {
                autoDetected = SecretDetector.looksSensitive(text)
                _secret.value = autoDetected
                runCatching { repo.capture(text, boardId = b, secret = autoDetected) }
                    .onSuccess { ids += it; textId = it }
            }
            // A credential's text must never leak into the notes of its images.
            val ref = if (text != null && !autoDetected) SharedText.reference(text) else ""
            for (uri in uris) {
                val id = runCatching { imageService.capture(uri, b) }.getOrNull() ?: continue
                ids += id
                if (ref.isNotEmpty()) runCatching { repo.setNote(id, ref) }
            }
            allIds = ids
            _count.value = ids.size
            if (ids.isEmpty()) _failed.value = true else _savedId.value = ids.first()
        }
    }

    /** Converts the just-saved item to/from encrypted form. Only offered for text items. */
    fun setSecret(on: Boolean) {
        _touched.value = true
        val id = textId ?: return
        if (_secret.value == on) return
        _secret.value = on
        viewModelScope.launch { runCatching { if (on) repo.makeSecret(id) else repo.removeSecret(id) } }
    }

    fun saveNote(note: String) {
        val id = _savedId.value ?: return
        viewModelScope.launch { repo.setNote(id, note) }
    }

    fun setBoard(boardId: Long?) {
        _touched.value = true
        _board.value = boardId
        if (allIds.isEmpty()) return
        viewModelScope.launch { allIds.forEach { repo.setBoard(it, boardId) } }
    }
}

@AndroidEntryPoint
class ShareActivity : ComponentActivity() {
    private val vm: ShareViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = sharedText()
        val uris = sharedImages()
        if (text == null && uris.isEmpty()) { finish(); return }
        vm.save(text, uris)
        val hasImages = uris.isNotEmpty()
        val hasText = text != null
        setContent {
            StashThemeGate(vm.settings.collectAsStateWithLifecycle().value) {
                val id by vm.savedId.collectAsStateWithLifecycle()
                val failed by vm.failed.collectAsStateWithLifecycle()
                val count by vm.count.collectAsStateWithLifecycle()
                val clipboard = LocalClipboardManager.current
                val boards by vm.boards.collectAsStateWithLifecycle()
                var note by remember { mutableStateOf("") }
                val board by vm.board.collectAsStateWithLifecycle()
                val touched by vm.touched.collectAsStateWithLifecycle()
                val appSettings by vm.settings.collectAsStateWithLifecycle()
                var showAllBoards by remember { mutableStateOf(false) }
                val visibleBoards = if (showAllBoards) boards else boards.take(4)

                // Closes by itself only for a plain text save the user didn't touch, and only if the setting is on.
                // Any change (note, board, secret) restarts this effect with touched/note set, which cancels the timer.
                LaunchedEffect(id, failed, touched, note, appSettings?.autoCloseShare) {
                    if (id != null && !failed && !touched && note.isBlank() && !hasImages && appSettings?.autoCloseShare == true) {
                        delay(1_500)
                        finish()
                    }
                }
                Box(Modifier.fillMaxSize().clickable { finish() }, contentAlignment = Alignment.BottomCenter) {
                    Column(
                        Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .clickable(enabled = false) {}
                            .padding(20.dp).navigationBarsPadding().imePadding(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            when {
                                failed -> "Couldn't save that"
                                id != null -> if (count > 1) "✓ Saved $count items to Stash" else "✓ Saved to Stash"
                                else -> "Saving…"
                            },
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (hasImages && id != null) Text(
                            "Text in the image is being indexed on this device.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                        )
                        if (boards.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(visibleBoards, key = { it.id }) { b ->
                                    FilterChip(
                                        selected = board == b.id,
                                        enabled = id != null,
                                        onClick = { vm.setBoard(if (board == b.id) null else b.id) },
                                        label = { Text(b.name) },
                                    )
                                }
                                if (boards.size > 4) item {
                                    FilterChip(
                                        selected = false,
                                        enabled = true,
                                        onClick = { showAllBoards = !showAllBoards },
                                        label = { Text(if (showAllBoards) "Less" else "+${boards.size - 4}") },
                                    )
                                }
                            }
                        }
                        if (hasText) {
                            val secret by vm.secret.collectAsStateWithLifecycle()
                            val canSecret = remember { BiometricGate.isAvailable(this@ShareActivity) }
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                                    value = secret, enabled = id != null && (canSecret || secret),
                                    role = Role.Switch, onValueChange = vm::setSecret,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Secret (encrypted)", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        when {
                                            vm.autoDetected -> "Looks like a credential, so it was saved encrypted."
                                            !canSecret -> "Set a screen lock to use secrets."
                                            else -> "Hidden behind your fingerprint or screen lock."
                                        },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Switch(checked = secret, onCheckedChange = null)
                            }
                        }
                        OutlinedTextField(
                            note, { note = it }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 6,
                            label = { Text("Add a note (optional)") },
                        )
                        // Facebook and similar apps often share only a link: paste the post's copied text here.
                        TextButton(
                            onClick = { clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let { note = it } },
                            enabled = id != null,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Paste copied post text") }
                        Button(
                            onClick = { if (note.isNotBlank()) vm.saveNote(note); finish() },
                            enabled = id != null || failed,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(if (note.isBlank() || failed) "Done" else "Save note") }
                    }
                }
            }
        }
    }

    /** Everything textual the sending app provided: body, subject/title and, as a fallback, ClipData text. */
    private fun sharedText(): String? {
        val i = intent ?: return null
        val clip = i.clipData?.let { cd ->
            (0 until cd.itemCount).firstNotNullOfOrNull { cd.getItemAt(it).text?.toString()?.takeIf { t -> t.isNotBlank() } }
        }
        return SharedText.combine(
            body = i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            subject = i.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString() ?: i.getCharSequenceExtra(Intent.EXTRA_TITLE)?.toString(),
            clip = clip,
        )
    }

    /** One image or several, from EXTRA_STREAM, kept only if they are images. Capped so a huge share can't hang the sheet. */
    private fun sharedImages(): List<Uri> {
        val i = intent ?: return emptyList()
        val all = if (i.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java))
        }
        return all.distinct().filter { u ->
            val type = runCatching { contentResolver.getType(u) }.getOrNull() ?: i.type.orEmpty()
            type.startsWith("image/")
        }.take(MAX_IMAGES)
    }

    private companion object { const val MAX_IMAGES = 20 }
}
