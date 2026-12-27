package com.ggervzsss.gasta.app.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.ggervzsss.gasta.app.design.GastaSize

internal class PageGuide(val tour: Tour) {
    val bounds = mutableStateMapOf<GuideSpot, Rect>()
}

internal val LocalGuide = compositionLocalOf<PageGuide?> { null }

// Measure only pending guides. Each destination owns its coordinates during a page transition.
@Composable
internal fun Modifier.guide(tour: Tour, spot: GuideSpot = tour.hints.first().target): Modifier {
    val guide = LocalGuide.current?.takeIf { it.tour == tour } ?: return this
    DisposableEffect(guide, spot) { onDispose { guide.bounds.remove(spot) } }
    return onGloballyPositioned { guide.bounds[spot] = it.boundsInRoot() }
}

@Composable
internal fun PageGuide.Show(finish: (stopAll: Boolean) -> Unit) {
    var step by rememberSaveable(tour) { mutableIntStateOf(0) }
    val hint = tour.hints[step.coerceAtMost(tour.hints.lastIndex)]
    val bounds = this.bounds[hint.target]?.takeUnless { it.isEmpty } ?: return
    val last = step >= tour.hints.lastIndex
    val next: () -> Unit = { if (last) finish(false) else step++ }
    val density = LocalDensity.current
    Dialog(onDismissRequest = { finish(false) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect { window.setDimAmount(0f) }
        val reveal = remember { Animatable(0f) }
        LaunchedEffect(Unit) { reveal.animateTo(1f, tween(170, delayMillis = 150)) }
        CompositionLocalProvider(LocalDensity provides density) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value }) {
                Spotlight(bounds)
                GuideCard(bounds, hint, step, last, next, finish)
            }
        }
    }
}

@Composable
private fun PageGuide.GuideCard(
    bounds: Rect, hint: Hint, step: Int, last: Boolean, next: () -> Unit, finish: (Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        val density = LocalDensity.current
        val top = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
        val above = with(density) { bounds.top.toDp() } - top - 14.dp
        val below = with(density) { bounds.bottom.toDp() } - top + 14.dp
        val room = maxOf(above, maxHeight - below)
        val placement = when {
            room < 186.dp -> Modifier.align(Alignment.Center)
            above > maxHeight - below -> Modifier.align(Alignment.BottomCenter)
                .padding(bottom = (maxHeight - above).coerceAtLeast(0.dp))
            else -> Modifier.align(Alignment.TopCenter).padding(top = below.coerceAtLeast(0.dp))
        }
        key(step) {
            Surface(placement.widthIn(max = 402.dp).fillMaxWidth().padding(vertical = 6.dp),
                shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface,
                shadowElevation = 5.dp) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)
                    .semantics { paneTitle = hint.title }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GuideBird(hint.pose, 62.dp)
                        Column(Modifier.weight(1f)) {
                            if (tour.hints.size > 1) Text("Home · ${step + 1} of ${tour.hints.size}",
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(hint.title, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    Text(hint.text, style = MaterialTheme.typography.bodyLarge)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({ finish(true) }, Modifier.weight(1f)) { Text("Skip all tips") }
                        Button(next, Modifier.weight(1f).heightIn(min = GastaSize.touch),
                            shape = GastaSize.actionShape) { Text(if (last) "Got it" else "Next") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Spotlight(bounds: Rect) {
    val dim = Color(0xB3071831)
    Canvas(Modifier.fillMaxSize()) {
        val focus = bounds.inflate(4.dp.toPx())
        val corner = minOf(28.dp.toPx(), focus.height / 2)
        val outline = Path().apply { addRoundRect(RoundRect(focus, corner, corner)) }
        clipPath(outline, ClipOp.Difference) { drawRect(dim) }
        drawPath(outline, Color.White.copy(alpha = .92f), style = Stroke(2.dp.toPx()))
    }
}
