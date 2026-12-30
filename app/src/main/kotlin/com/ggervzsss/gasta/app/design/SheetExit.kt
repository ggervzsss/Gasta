package com.ggervzsss.gasta.app.design

import androidx.compose.material3.*
import androidx.compose.runtime.*

@OptIn(ExperimentalMaterial3Api::class)
internal class SheetExit(
    val state: SheetState,
    val close: () -> Unit,
    val approved: () -> Unit,
    val onDismiss: () -> Unit,
    val closing: Boolean,
    val finishWith: (() -> Unit) -> Unit,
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
    var result by remember { mutableStateOf<(() -> Unit)?>(null) }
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
            val deliver = result ?: finish
            result = null
            deliver()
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
                result = null
                closing = false
            }
        }
    }
    return SheetExit(state, { if (!closing && permit()) hide() }, hide, ::complete, closing) { action ->
        // A deliberate choice commits this picker, even from a child step.
        // Block repeated taps and keep the outgoing content until hidden.
        if (allowed && !closing && !finished && state.targetValue != SheetValue.Hidden) {
            result = action
            hide()
        }
    }
}
