package com.ggervzsss.gasta.app.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*

private data class Shortcut(val label: String, val icon: Int, val route: NavKey)
private val shortcuts = listOf(
    Shortcut("History", R.drawable.art_menu_history, History),
    Shortcut("Analytics", R.drawable.art_menu_analytics, Reports),
    Shortcut("Payments", R.drawable.art_menu_payments, Bills),
    Shortcut("Loans", R.drawable.art_menu_loans, Loans),
    Shortcut("Groups", R.drawable.art_menu_groups, Groups),
    Shortcut("Money Notes", R.drawable.art_menu_money_notes, Sheets),
)

/** Kept on Home so an upward drag can continue across the newly visible menu. */
internal class MenuGesture {
    var leaving = false
    fun select(route: NavKey, choose: (NavKey) -> Unit) {
        leaving = true
        choose(route)
    }
    var origin = Offset.Zero
    // A graphics layer can keep moving after layout. Resolve the current
    // transformed bounds at pointer time and release detached coordinates.
    val items = mutableMapOf<NavKey, LayoutCoordinates>()
    var open = false
    var hovered by mutableStateOf<NavKey?>(null)
    fun at(point: Offset): NavKey? {
        if (!open) return null
        return items.entries.firstOrNull { (_, item) ->
            item.isAttached && (origin + point) in item.boundsInRoot()
        }?.key
    }
}

@Composable
internal fun Modifier.menuGesture(
    state: MenuGesture,
    show: () -> Unit,
    dismiss: () -> Unit,
    choose: (NavKey) -> Unit,
): Modifier {
    val pulse = com.ggervzsss.gasta.app.settings.interactionFeedback(com.ggervzsss.gasta.app.settings.Feedback.HoldMenu)
    val showNow by rememberUpdatedState { pulse(); show() }
    val hideNow by rememberUpdatedState(dismiss)
    val navigate by rememberUpdatedState(choose)
    return onGloballyPositioned { state.origin = it.positionInRoot() }.pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            val threshold = 20.dp.toPx()
            var pointer = down
            // A normal tap is handled by the accessible Surface beneath this modifier.
            val held = withTimeoutOrNull(305L) {
                while (pointer.pressed) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    pointer = event.changes.singleOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                    if (pointer.isConsumed || event.changes.size != 1) return@withTimeoutOrNull false
                    if (down.position.y - pointer.position.y > threshold) return@withTimeoutOrNull true
                }
                false
            } ?: true
            if (!held) return@awaitEachGesture
            showNow()
            try {
                while (pointer.pressed) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull()
                    if (change == null || change.id != down.id || change.isConsumed) {
                        hideNow()
                        return@awaitEachGesture
                    }
                    change.consume()
                    pointer = change
                    val hit = state.at(change.position)
                    // Releasing as a different icon moves under the finger must
                    // not launch a destination the user never selected.
                    state.hovered = hit.takeIf { change.pressed || it == state.hovered }
                }
                val selected = state.hovered
                if (selected != null) state.select(selected, navigate)
                else if (pointer.position.y !in 0f..size.height.toFloat() ||
                    pointer.position.x !in 0f..size.width.toFloat()) hideNow()
            } finally {
                state.hovered = null
            }
        }
    }
}

@Composable
internal fun BoxScope.AppMenu(
    open: Boolean,
    state: MenuGesture,
    dismiss: () -> Unit,
    choose: (NavKey) -> Unit,
) {
    BackHandler(open, dismiss)
    val dark = LocalGastaColors.current.dark
    val shade = remember(dark) {
        if (dark) Brush.verticalGradient(listOf(Color(0x25020812), Color(0x82030D1E)))
        else Brush.verticalGradient(listOf(Color(0x12082448), Color(0x26102E53), Color(0x44184678)))
    }
    // A destination takes the menu and its shade with the outgoing page.
    // Only a plain dismissal folds the menu back toward its button.
    SideEffect {
        state.open = open
        if (open) state.leaving = false else state.hovered = null
    }
    val leaving = !open && state.leaving
    val fade = fadeOut(tween(GastaMotion.DockOpen / 2))
    AnimatedVisibility(open, enter = EnterTransition.None, exit = if (leaving) fade else ExitTransition.None) {
        Box(Modifier.fillMaxSize().background(shade)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
                enabled = open, onClickLabel = "Close menu", onClick = dismiss))
    }
    val radius = 34.dp
    val pivot = TransformOrigin(.73f, 1f)
    AnimatedVisibility(
        visible = open,
        modifier = Modifier.align(Alignment.BottomCenter).systemBarsPadding().displayCutoutPadding()
            .padding(bottom = GastaSize.dockClearance + 12.dp, start = 26.dp, end = 26.dp),
        enter = scaleIn(tween(265), .54f, pivot) + fadeIn(tween(150)),
        exit = if (leaving) fade else scaleOut(tween(190), .54f, pivot) + fadeOut(tween(150)),
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth().semantics { paneTitle = "App menu" },
            color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(radius),
            shadowElevation = 8.dp,
        ) {
            Column(
                Modifier.glassPanel(dark, radius, floating = true).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                shortcuts.chunked(3).forEach { group ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        for (item in group) {
                            DisposableEffect(state, item.route) {
                                onDispose { state.items.remove(item.route) }
                            }
                            val active = state.hovered == item.route
                            val zoom by animateFloatAsState(if (active) 1.08f else 1f, tween(145),
                                label = "Menu selection")
                            Column(
                                Modifier.weight(1f).heightIn(min = 98.dp)
                                    .onGloballyPositioned { state.items[item.route] = it }
                                    .clip(MaterialTheme.shapes.large)
                                    .background(when {
                                        !active -> Color.Transparent
                                        dark -> Color(0x2687BCFF)
                                        else -> Color(0xB0FFFFFF)
                                    })
                                    .clickable(enabled = open, role = Role.Button) { state.select(item.route, choose) }
                                    .padding(horizontal = 2.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                            ) {
                                Illustration(item.icon, size = 57.dp, modifier = Modifier.graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationY = (1f - zoom) * 25.dp.toPx()
                                })
                                Text(item.label, style = MaterialTheme.typography.labelLarge,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.5.sp, letterSpacing = (-.28).sp, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}
