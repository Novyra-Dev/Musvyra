package dev.stash.app.data

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import dev.stash.app.data.settings.AppSettings
import dev.stash.app.data.settings.ClipboardMode
import dev.stash.app.data.settings.FontSize
import dev.stash.app.data.settings.SettingsKeys
import dev.stash.app.data.settings.ThemeMode
import dev.stash.app.data.settings.decodeSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsCodecTest {
    @Test fun emptyPreferencesGiveTerminalDefaults() {
        assertEquals(AppSettings(), decodeSettings(emptyPreferences()))
        assertEquals(ThemeMode.TERMINAL, AppSettings().theme)
    }

    @Test fun storedValuesAreDecoded() {
        val s = decodeSettings(
            preferencesOf(
                SettingsKeys.THEME to "AMOLED",
                SettingsKeys.FONT_SIZE to "LARGE",
                SettingsKeys.DEFAULT_BOARD to 7L,
            )
        )
        assertEquals(AppSettings(ThemeMode.AMOLED, FontSize.LARGE, 7L), s)
    }

    @Test fun autoCloseIsOnByDefaultAndCanBeTurnedOff() {
        assertEquals(true, decodeSettings(emptyPreferences()).autoCloseShare)
        assertEquals(false, decodeSettings(preferencesOf(SettingsKeys.AUTO_CLOSE_SHARE to false)).autoCloseShare)
    }

    @Test fun unknownValuesFallBackToDefaults() {
        val s = decodeSettings(preferencesOf(SettingsKeys.THEME to "NEON_PINK", SettingsKeys.FONT_SIZE to ""))
        assertEquals(AppSettings(), s)
    }

    @Test fun clipboardModeDefaultsToOneTapAndCanBeReviewed() {
        assertEquals(ClipboardMode.ONE_TAP, decodeSettings(emptyPreferences()).clipboardMode)
        assertEquals(
            ClipboardMode.REVIEW,
            decodeSettings(preferencesOf(SettingsKeys.CLIPBOARD_MODE to "REVIEW")).clipboardMode,
        )
        assertEquals(
            ClipboardMode.ONE_TAP,
            decodeSettings(preferencesOf(SettingsKeys.CLIPBOARD_MODE to "NOPE")).clipboardMode,
        )
    }
}
