package dev.stash.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

internal object SettingsKeys {
    val THEME = stringPreferencesKey("theme")
    val FONT_SIZE = stringPreferencesKey("font_size")
    val DEFAULT_BOARD = longPreferencesKey("default_board")
    val AUTO_CLOSE_SHARE = booleanPreferencesKey("auto_close_share")
    val CLIPBOARD_MODE = stringPreferencesKey("clipboard_mode")
}

/** Pure mapping from stored preferences to [AppSettings]; unknown or missing values fall back to defaults. */
internal fun decodeSettings(p: Preferences): AppSettings = AppSettings(
    theme = ThemeMode.entries.firstOrNull { it.name == p[SettingsKeys.THEME] } ?: ThemeMode.TERMINAL,
    fontSize = FontSize.entries.firstOrNull { it.name == p[SettingsKeys.FONT_SIZE] } ?: FontSize.DEFAULT,
    defaultBoardId = p[SettingsKeys.DEFAULT_BOARD],
    autoCloseShare = p[SettingsKeys.AUTO_CLOSE_SHARE] ?: true,
    clipboardMode = ClipboardMode.entries.firstOrNull { it.name == p[SettingsKeys.CLIPBOARD_MODE] } ?: ClipboardMode.ONE_TAP,
)

/** DataStore-backed settings. All writes are atomic; reads never throw on I/O errors. */
@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.applicationContext.settingsStore

    val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(::decodeSettings)

    suspend fun setTheme(mode: ThemeMode) { store.edit { it[SettingsKeys.THEME] = mode.name } }
    suspend fun setFontSize(size: FontSize) { store.edit { it[SettingsKeys.FONT_SIZE] = size.name } }
    suspend fun setAutoCloseShare(on: Boolean) { store.edit { it[SettingsKeys.AUTO_CLOSE_SHARE] = on } }
    suspend fun setClipboardMode(mode: ClipboardMode) { store.edit { it[SettingsKeys.CLIPBOARD_MODE] = mode.name } }

    suspend fun setDefaultBoard(id: Long?) {
        store.edit { if (id == null) it.remove(SettingsKeys.DEFAULT_BOARD) else it[SettingsKeys.DEFAULT_BOARD] = id }
    }

    /** Called when a board is deleted so captures don't point at a board that no longer exists. */
    suspend fun clearDefaultBoardIf(id: Long) {
        store.edit { if (it[SettingsKeys.DEFAULT_BOARD] == id) it.remove(SettingsKeys.DEFAULT_BOARD) }
    }
}
