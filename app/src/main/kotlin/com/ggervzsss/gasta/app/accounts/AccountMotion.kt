package com.ggervzsss.gasta.app.accounts

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.metadata
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import com.ggervzsss.gasta.app.design.GastaSize

private const val Open = 320
private const val Back = 235
private val Settle = CubicBezierEasing(.32f, 0f, .32f, 1f)
private val Lift = CubicBezierEasing(.18f, 0f, .18f, 1f)

private fun returnToAccounts() =
    fadeIn(tween(66, delayMillis = Back - 66)) togetherWith ExitTransition.None

internal val statementTransitions = metadata {
    put(NavDisplay.TransitionKey) { EnterTransition.None togetherWith fadeOut(tween(89)) }
    put(NavDisplay.PopTransitionKey) { returnToAccounts() }
    put(NavDisplay.PredictivePopTransitionKey) { returnToAccounts() }
}

internal class AccountTransition(val scope: SharedTransitionScope) {
    val sources = mutableMapOf<String, Rect>()
}

internal val LocalAccountTransition = staticCompositionLocalOf<AccountTransition?> { null }

// Only the selected page or a real list row can supply an origin. The statement
// retains its own copy when navigation disposes the outgoing account list.
@Composable
internal fun Modifier.accountMotion(id: String?, statement: Boolean = false): Modifier {
    val transition = LocalAccountTransition.current ?: return this
    if (id == null) return this
    val page = LocalNavAnimatedContentScope.current
    val source = if (statement) this else {
        DisposableEffect(transition, id) { onDispose { transition.sources.remove(id) } }
        onGloballyPositioned { transition.sources[id] = it.boundsInRoot() }
    }
    return with(transition.scope) {
        source.sharedElement(
            rememberSharedContentState(id), page,
            boundsTransform = { _, _ ->
                if (statement) tween(280, easing = CubicBezierEasing(.32f, 0f, .16f, 1f))
                else tween(206, delayMillis = Back - 206, easing = CubicBezierEasing(.84f, 0f, .68f, 1f))
            },
        )
    }
}

@Composable
internal fun statementMotion(id: String): StatementMotion {
    val accounts = LocalAccountTransition.current ?: return remember { StatementMotion(null, null) }
    val transition = LocalNavAnimatedContentScope.current.transition
    // Drive all layers from the navigation clock so gesture cancellation, interruption
    // and Android's animation duration scale also apply to the staggered reveal.
    val time = transition.animateFloat(transitionSpec = {
        tween(if (targetState == EnterExitState.Visible) Open else Back, easing = LinearEasing)
    }, label = "Statement reveal") { if (it == EnterExitState.Visible) Open.toFloat() else 0f }
    return remember(time, id) { StatementMotion(time, accounts.sources[id]) }
}

internal class StatementMotion(private val time: State<Float>?, private val origin: Rect?) {
    private val elapsed get() = time?.value ?: Open.toFloat()
    private fun progress(start: Int, end: Int, easing: Easing = Settle) =
        easing.transform(((elapsed - start) / (end - start)).coerceIn(0f, 1f))

    val bankBar get() = elapsed >= 82
    val settled get() = elapsed >= Open
    private val lift get() = 1f - progress(80, Open, Lift)

    private fun Modifier.reveal(start: Int, end: Int, distance: Int) = graphicsLayer {
        alpha = progress(start, end)
        translationY = distance.dp.toPx() * (1f - alpha)
    }

    val title = Modifier.reveal(66, 173, 6)
    val balance = Modifier.reveal(76, 203, 11)
    val actions = Modifier.reveal(124, 243, 7)

    // Use one displacement for the tabs, rows and footer, including newly loaded rows.
    val activity = Modifier.graphicsLayer {
        translationY = 62.dp.toPx() * lift
        alpha = progress(71, 184)
    }

    @Composable
    fun Modifier.statementBackground(state: LazyListState, tint: Color, gradient: Brush): Modifier {
        val bars = WindowInsets.statusBars
        return drawBehind {
            drawRect(tint, alpha = progress(0, 62))
            val header = state.layoutInfo.visibleItemsInfo.firstOrNull() ?: return@drawBehind
            if (header.index != 0) return@drawBehind
            val bottom = bars.getTop(this) + header.offset + header.size + 62.dp.toPx() * lift
            val corner = GastaSize.sheetRadius.toPx()
            val target = Rect(0f, 0f, size.width, bottom + corner)
            val wash = progress(0, 129)
            val start = origin?.takeUnless { it.isEmpty } ?: Rect(target.center, 0f)
            val bounds = lerp(start, target, wash)
            val radius = bounds.height * .06f * (1f - wash)
            drawRoundRect(gradient, bounds.topLeft, bounds.size, CornerRadius(radius))
            // The rounded edge is opaque even while the text is fading in.
            if (!settled) drawRoundRect(tint, androidx.compose.ui.geometry.Offset(0f, bottom),
                size, CornerRadius(corner), alpha = progress(0, 62))
        }
    }
}
