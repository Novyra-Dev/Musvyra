package dev.stash.app.data.settings

/** Colour theme. [TERMINAL] (dark, neon green) is the default. */
enum class ThemeMode(val label: String, val description: String) {
    TERMINAL("Terminal", "Dark green-on-charcoal (default)"),
    LIGHT("Light", "Bright background, darker accent"),
    AMOLED("AMOLED black", "True black, saves battery on OLED screens"),
}

/** App-wide text size. [scale] multiplies the system font scale. */
enum class FontSize(val label: String, val scale: Float) {
    SMALL("Small", 0.9f),
    DEFAULT("Default", 1f),
    LARGE("Large", 1.15f),
    EXTRA_LARGE("Extra large", 1.3f),
}

/** What the clipboard tile does. [ONE_TAP] saves at once; [REVIEW] opens the capture sheet with the text filled in. */
enum class ClipboardMode(val label: String, val description: String) {
    ONE_TAP("One tap", "Paste and save straight away (default)"),
    REVIEW("Review first", "Open the capture sheet with the clipboard text, so you can edit before saving"),
}

/** User preferences. [defaultBoardId] is where new captures go when no board is chosen. */
data class AppSettings(
    val theme: ThemeMode = ThemeMode.TERMINAL,
    val fontSize: FontSize = FontSize.DEFAULT,
    val defaultBoardId: Long? = null,
    /** After a quick share with nothing else touched, close the sheet by itself. */
    val autoCloseShare: Boolean = true,
    val clipboardMode: ClipboardMode = ClipboardMode.ONE_TAP,
)
