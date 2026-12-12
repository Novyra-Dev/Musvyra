package dev.stash.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import dev.stash.app.data.settings.AppSettings
import dev.stash.app.data.settings.ThemeMode
import dev.stash.app.ui.home.CodeHighlighter
import dev.stash.app.ui.home.CodePalette

/** Softer mint than the original neon green: same identity, far less glare on a dark screen. */
val StashGreen = Color(0xFF7FD9A0)

/** Syntax colours that stay readable on the active theme's card background. */
val LocalCodePalette = staticCompositionLocalOf { CodeHighlighter.DefaultPalette }

// Dark palettes: a warm charcoal instead of near-black, and body text a little dimmer than pure white,
// so long reading sessions don't strain the eyes.
private val TerminalScheme = darkColorScheme(
    primary = StashGreen,
    onPrimary = Color(0xFF0F2A1C),
    background = Color(0xFF15191A),
    surface = Color(0xFF15191A),
    surfaceVariant = Color(0xFF1E2426),
    onSurface = Color(0xFFDCE3DF),
    onSurfaceVariant = Color(0xFFA6B4AC),
    secondaryContainer = Color(0xFF2A3F35),
    onSecondaryContainer = Color(0xFFD4E8DC),
)

private val AmoledScheme: ColorScheme = TerminalScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF101514),
)

// Light palette: an off-white paper tone instead of bright white, with a muted green accent.
private val LightScheme = lightColorScheme(
    primary = Color(0xFF2E7D5B),
    onPrimary = Color.White,
    background = Color(0xFFF7F8F5),
    surface = Color(0xFFF7F8F5),
    surfaceVariant = Color(0xFFE6ECE7),
    onSurface = Color(0xFF1A201C),
    onSurfaceVariant = Color(0xFF4B5A52),
    secondaryContainer = Color(0xFFD5EBDD),
    onSecondaryContainer = Color(0xFF0F2A1C),
)

private val LightCodePalette = CodePalette(
    keyword = Color(0xFF006B35), string = Color(0xFF7A4E00),
    number = Color(0xFF006A6A), comment = Color(0xFF55665A),
)

/** Applies the user's theme, font size and matching system-bar icon contrast. */
@Composable
fun StashTheme(settings: AppSettings = AppSettings(), content: @Composable () -> Unit) {
    val dark = settings.theme != ThemeMode.LIGHT
    val scheme = when (settings.theme) {
        ThemeMode.TERMINAL -> TerminalScheme
        ThemeMode.AMOLED -> AmoledScheme
        ThemeMode.LIGHT -> LightScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(base.density, base.fontScale * settings.fontSize.scale),
        LocalCodePalette provides if (dark) CodeHighlighter.DefaultPalette else LightCodePalette,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Renders nothing until settings have loaded, so users never see a flash of the wrong theme. */
@Composable
fun StashThemeGate(settings: AppSettings?, content: @Composable () -> Unit) {
    if (settings != null) StashTheme(settings, content)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
