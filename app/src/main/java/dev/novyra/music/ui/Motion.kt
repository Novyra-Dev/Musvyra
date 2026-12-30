package dev.novyra.music.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector

/** False when "motion effects" is switched off in Settings. */
internal val LocalMotion = staticCompositionLocalOf { true }

/** Media id of the current song and whether it is playing. */
internal val LocalNowPlaying = compositionLocalOf<Pair<Long?, Boolean>> { null to false }

/** Three bouncing bars that mark the current song. */
@Composable
internal fun PlayingBars(playing: Boolean, color: Color) {
    val moving = playing && LocalMotion.current
    val phase = if (moving) rememberInfiniteTransition(label = "bars")
        .animateFloat(0f, 6.2832f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "phase").value else 0f
    Canvas(Modifier.size(18.dp)) {
        val w = size.width / 5f
        repeat(3) { i ->
            val h = size.height * (0.6f + 0.35f * kotlin.math.sin(phase + i * 2.1f))
            drawRect(color, Offset(i * 2f * w, size.height - h), Size(w, h))
        }
    }
}

/** Fade and rise in; runs again whenever [key] changes. */
internal fun Modifier.appear(key: Any? = Unit, delayMs: Int = 0): Modifier = composed {
    val motion = LocalMotion.current
    var shown by rememberSaveable(key?.toString()) { mutableStateOf(false) }
    val progress = remember(key) { Animatable(if (motion && !shown) 0f else 1f) }
    LaunchedEffect(key, motion) {
        if (motion) progress.animateTo(1f, tween(380, delayMs, FastOutSlowInEasing)) else progress.snapTo(1f)
        shown = true
    }
    graphicsLayer { alpha = progress.value; translationY = (1f - progress.value) * 16.dpPx(density) }
}

private fun Int.dpPx(density: Float) = this * density

/** Spring shrink while pressed. Share [source] with the clickable or button. */
internal fun Modifier.bounce(source: MutableInteractionSource): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && LocalMotion.current) 0.9f else 1f,
        spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow), label = "bounce"
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Icon that pops when it changes, e.g. play/pause or the favorite heart. */
@Composable
internal fun PopIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color? = null) {
    val motion = LocalMotion.current
    AnimatedContent(
        icon,
        transitionSpec = {
            if (motion) (scaleIn(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium), initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut())
            else EnterTransition.None togetherWith ExitTransition.None
        }, label = "icon"
    ) {
        if (tint == null) Icon(it, label, modifier) else Icon(it, label, modifier, tint)
    }
}

/** Short fade at the top and bottom, so scrolling content does not end in a hard line. */
internal fun Modifier.softEdges(fade: Dp = 14.dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val edge = (fade.toPx() / size.height).coerceIn(0f, 0.5f)
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, edge to Color.Black,
                1f - edge to Color.Black, 1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }
