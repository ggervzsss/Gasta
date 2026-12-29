package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
internal class SheetExit(
    val state: SheetState,
    val close: () -> Unit,
    val approved: () -> Unit,
    val onDismiss: () -> Unit,
    val closing: Boolean,
)

/**
 * The platform drives swipe, scrim and Back. The handle and a confirmed
 * discard drive hide themselves. In either case remove the window only
 * after it has finished moving. Child steps veto hiding the window.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberSheetExit(
    dismiss: () -> Unit,
    canLeave: (() -> Unit) -> Boolean,
    stepBack: (() -> Unit)? = null,
    enabled: Boolean = true,
): SheetExit {
    val finish by rememberUpdatedState(dismiss)
    val allowed by rememberUpdatedState(enabled)
    val check by rememberUpdatedState(canLeave)
    val parent by rememberUpdatedState(stepBack)
    var closing by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    // A confirmed discard must not ask for approval again in hide().
    val hide = { if (allowed && !finished) closing = true }
    fun permit(): Boolean {
        if (!allowed || finished) return false
        val back = parent
        if (!check(back ?: hide)) return false
        back?.invoke()
        return back == null
    }
    val state = rememberBottomSheetState(
        initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = { it != SheetValue.Hidden || closing || permit() },
    )
    fun complete() {
        if (!finished && !state.isVisible) {
            finished = true
            finish()
        }
    }
    LaunchedEffect(state.isVisible) {
        if (state.isVisible) finished = false
    }
    LaunchedEffect(closing) {
        if (closing) {
            try {
                state.hide()
                complete()
            } finally {
                closing = false
            }
        }
    }
    return SheetExit(state, { if (!closing && permit()) hide() }, hide, ::complete, closing)
}

// A short child sheet can be dragged past its entire height before release.
// Leave its anchors alone and treat an unconsumed downward swipe as Back.
// Wait for release so the same pointer cannot also dismiss the parent.
@Composable
internal fun Modifier.stepSwipe(enabled: Boolean, back: () -> Unit): Modifier {
    if (!enabled) return this
    val latest by rememberUpdatedState(back)
    return pointerInput(Unit) {
        awaitEachGesture {
            val start = awaitFirstDown(requireUnconsumed = false)
            val threshold = maxOf(viewConfiguration.touchSlop, 40.dp.toPx())
            while (true) {
                val event = awaitPointerEvent().changes.singleOrNull() ?: return@awaitEachGesture
                if (event.id != start.id || event.isConsumed) return@awaitEachGesture
                val delta = event.position - start.position
                if (abs(delta.x) > threshold || delta.y < -viewConfiguration.touchSlop) return@awaitEachGesture
                if (!event.pressed) {
                    if (delta.y >= threshold) {
                        event.consume()
                        latest()
                    }
                    return@awaitEachGesture
                }
                if (delta.y >= threshold) event.consume()
            }
        }
    }
}
