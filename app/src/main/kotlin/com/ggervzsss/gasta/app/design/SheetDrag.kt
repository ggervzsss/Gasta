package com.ggervzsss.gasta.app.design

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A child borrows the parent's window. Move that surface without ever moving
 * the window's Hidden anchor. In particular, even a pull longer than the
 * whole sheet can only go up one level, and only after the finger lifts.
 */
internal class StepDrag(
    private val scope: CoroutineScope,
    private val threshold: Float,
    private val back: () -> Unit,
) : NestedScrollConnection {
    private var settling: Job? = null
    private var distance by mutableFloatStateOf(0f)
    val offset: Int get() = distance.roundToInt()

    var touching = false
    private var pulled = false

    fun move(delta: Float): Float {
        if (!touching) return 0f
        pulled = true
        if (distance == 0f && delta <= 0f) return 0f
        settling?.cancel()
        val previous = distance
        distance = (previous + delta).coerceAtLeast(0f)
        return distance - previous
    }

    fun release(cancelled: Boolean) {
        touching = false
        if (!pulled) return
        pulled = false
        if (distance == 0f) return
        val goBack = !cancelled && distance >= threshold
        settling = scope.launch {
            animate(distance, 0f, animationSpec = spring(dampingRatio = 1f, stiffness = 500f)) { value, _ ->
                distance = value
            }
        }
        if (goBack) back()
    }

    // A list must get the first chance to scroll back to the top. Only
    // finger travel left over at its boundary belongs to this sheet.
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && available.y > 0f)
            Offset(0f, move(available.y)) else Offset.Zero

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && available.y < 0f && distance > 0f)
            Offset(0f, move(available.y)) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity =
        if (settling?.isActive == true) Velocity(0f, available.y) else Velocity.Zero
}

@Composable
internal fun rememberStepDrag(back: () -> Unit): StepDrag {
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { 40.dp.toPx() }
    val latest by rememberUpdatedState(back)
    return remember(threshold, scope) { StepDrag(scope, threshold) { latest() } }
}

internal fun Modifier.stepOffset(drag: StepDrag) = offset { IntOffset(0, drag.offset) }

// Material positions its surface inside the supplied modifier. On short
// sheets, only the content's bounds actually contain the finger.
internal fun Modifier.stepInput(drag: StepDrag, enabled: Boolean): Modifier {
    if (!enabled) return this
    return nestedScroll(drag).pointerInput(drag) {
        // Observe the entire touch, including release over a scrolling body.
        // Accessibility scrolls and focus changes must never drag the sheet.
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var dragging = false
            var cancelled = true
            drag.touching = true
            try {
                while (true) {
                    val pointer = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                    if (pointer.id != down.id) break
                    if (!pointer.pressed) {
                        cancelled = pointer.isConsumed
                        break
                    }
                    // The scrollable child consumes moves first. Handle only
                    // unclaimed motion here, e.g. from the title or grip.
                    val move = awaitPointerEvent().changes.single()
                    if (move.isConsumed) continue
                    val delta = move.position - down.position
                    if (!dragging) {
                        if (abs(delta.x) > viewConfiguration.touchSlop && abs(delta.x) > abs(delta.y)) break
                        if (delta.y <= viewConfiguration.touchSlop) continue
                        dragging = true
                        drag.move(delta.y - viewConfiguration.touchSlop)
                    } else {
                        drag.move(move.position.y - move.previousPosition.y)
                    }
                    move.consume()
                }
            } finally {
                drag.release(cancelled)
            }
        }
    }
}
