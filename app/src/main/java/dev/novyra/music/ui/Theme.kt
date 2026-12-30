package dev.novyra.music.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal val Violet = Color(0xFFC5AEFF)
internal val Ink = Color(0xFF101014)
internal val Panel = Color(0xFF1B1B21)

// Dark palette
internal val OnViolet = Color(0xFF21163D)
internal val PanelVariantDark = Color(0xFF24212F)
internal val TextPrimaryDark = Color(0xFFF4F0FF)
internal val TextSecondaryDark = Color(0xFFB7B0C7)
internal val OutlineDark = Color(0xFF393447)

// Light palette
internal val VioletLight = Color(0xFF6042A8)
internal val BackgroundLight = Color(0xFFF7F4FC)
internal val TextPrimaryLight = Color(0xFF17131F)
internal val PanelVariantLight = Color(0xFFEDE7F7)
internal val TextSecondaryLight = Color(0xFF625B70)
internal val OutlineLight = Color(0xFFD8D0E4)

// Spacing scale and the horizontal padding every screen uses
internal object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
}
internal val ScreenPadding = 18.dp

// Optional "Glass" theme: clear blue, translucent panels with a light rim.
internal val LocalGlass = staticCompositionLocalOf { false }
internal val GlassBlue = Color(0xFF8FD0FF)
internal val OnGlassBlue = Color(0xFF062541)
internal val GlassInk = Color(0xFF06182E)
internal val GlassSurface = Color(0xFF10294A)
internal val GlassSurfaceVariant = Color(0xFF17375F)
internal val GlassText = Color(0xFFF2F9FF)
internal val GlassTextSecondary = Color(0xFFB9D6F2)
internal val GlassOutline = Color(0xFF4C79A8)
internal val GlassBackground = Brush.verticalGradient(listOf(Color(0xFF1668B8), Color(0xFF0B3564), GlassInk))
internal val GlassRim = Brush.linearGradient(listOf(Color(0x80FFFFFF), Color(0x14FFFFFF), Color(0x4D8FD0FF)))
