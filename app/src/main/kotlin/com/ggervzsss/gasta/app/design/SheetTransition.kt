package com.ggervzsss.gasta.app.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private class StepHistory {
    var height = 0
    val path = mutableListOf<Any>()
}

/**
 * Keep one live editor and one discard guard. Animating two copies of the
 * content would register stale fields, run both effects and steal focus.
 * Only a navigation change should interpolate height. Typing, the IME and
 * balance refreshes still measure normally.
 */
@Composable
internal fun Modifier.sheetTransition(step: Any, child: Boolean): Modifier {
    if (LocalReducedMotion.current) return this
    val history = remember { StepHistory() }
    val start = remember(step) { history.height }
    val returning = remember(step) { step in history.path }
    val progress = remember(step) { Animatable(if (start == 0) 1f else 0f) }
    LaunchedEffect(step) {
        val path = history.path
        if (!child) path.clear()
        val index = path.indexOf(step)
        if (index >= 0) path.subList(index, path.size).clear()
        path.add(step)
        if (start != 0) {
            progress.animateTo(1f, tween(if (returning) GastaMotion.SheetReturn else GastaMotion.SheetForward))
        }
    }
    return layout { measurable, constraints ->
        val content = measurable.measure(constraints)
        val height = (start + (content.height - start) * progress.value).roundToInt()
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        history.height = height
        layout(content.width, height) { content.placeRelative(0, 0) }
    }.graphicsLayer {
        val remaining = 1f - progress.value
        alpha = (progress.value * 1.25f).coerceAtMost(1f)
        translationY = remaining * (if (returning) -8 else 8).dp.toPx()
    }
}
