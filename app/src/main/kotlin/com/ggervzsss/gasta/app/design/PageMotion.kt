package com.ggervzsss.gasta.app.design

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// Each page moves one viewport. Matching travel and easing keep both edges together,
// even on destinations that rely on the host background instead of painting their own.
internal fun pageSlide(direction: Int, duration: Int, predictive: Boolean = false): ContentTransform {
    if (direction == 0) return EnterTransition.None togetherWith ExitTransition.None
    val motion = tween<androidx.compose.ui.unit.IntOffset>(
        durationMillis = duration,
        easing = if (predictive) LinearEasing else FastOutSlowInEasing,
    )
    return slideInHorizontally(motion) { direction * it } togetherWith
        slideOutHorizontally(motion) { -direction * it }
}

@Composable
internal fun EntryLayer(
    visible: Boolean, origin: Rect,
    content: @Composable (Animatable<Float, AnimationVector1D>) -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val transition = updateTransition(visible, label = "Entry")
    val progress = transition.animateFloat(transitionSpec = {
        tween(if (reduced) 0 else if (targetState) GastaMotion.EntryOpen else GastaMotion.EntryClose)
    }, label = "Reveal") { if (it) 1f else 0f }
    if (visible || transition.currentState) {
        // Retain the gesture fraction through dismissal so release never resets to full screen.
        val preview = remember { Animatable(0f) }
        val reveal = remember(progress, preview) { derivedStateOf { progress.value * (1f - preview.value) } }
        val motion = if (origin.isEmpty) {
            // History opens a standalone editor without a Home FAB to return to.
            val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
            Modifier.graphicsLayer { translationX = direction * size.width * (1f - reveal.value) }
        } else Modifier.entryClip(reveal, origin)
        Box(Modifier.fillMaxSize().then(motion)) { content(preview) }
    }
}

private fun Modifier.entryClip(animation: State<Float>, origin: Rect) = drawWithContent {
    val progress = animation.value
    if (progress >= 1f) drawContent() else {
        val bounds = androidx.compose.ui.geometry.lerp(origin, Rect(0f, 0f, size.width, size.height), progress)
        val radius = 26.dp.toPx() * (1f - progress)
        val path = Path().apply { addRoundRect(RoundRect(bounds, radius, radius)) }
        clipPath(path) { this@drawWithContent.drawContent() }
    }
}
