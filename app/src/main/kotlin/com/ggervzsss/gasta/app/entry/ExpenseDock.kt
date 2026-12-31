package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.GastaSize
import kotlin.math.abs

internal fun Modifier.collapseAction(collapse: () -> Unit) = semantics {
    customActions = listOf(CustomAccessibilityAction("Collapse dock") { collapse(); true })
}

@Composable
internal fun Modifier.expenseDock(progress: Float, enabled: Boolean, collapse: () -> Unit): Modifier {
    val moving = graphicsLayer {
        // A fading offscreen layer clips the glass shadow to a rectangle.
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        alpha = 1f - progress
        translationY = size.height * .42f * progress
        scaleX = 1f - .5f * progress
        scaleY = 1f - .64f * progress
    }
    if (progress > 0f) return moving.clearAndSetSemantics {}.pointerInput(Unit) {
        // A second tap during the transition must not close the form or hit a key beneath it.
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
    return if (enabled) moving.verticalSwipe(downOnly = true) { collapse() } else moving
}

@Composable
internal fun RestoreDock(progress: Float, restore: () -> Unit) {
    Box(
        Modifier.size(116.dp, GastaSize.touch)
            .semantics { contentDescription = "Restore dock" }
            .verticalSwipe { down -> if (!down) restore() }
            .clickable(role = Role.Button, onClick = restore),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(58.dp, 5.dp).graphicsLayer { alpha = progress }
            .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape))
    }
}

// Claim a deliberate vertical swipe before the button underneath receives its click.
// Taps, horizontal movement and the menu's upward shortcut stay with the children.
@Composable
internal fun Modifier.verticalSwipe(downOnly: Boolean = false, action: (downward: Boolean) -> Unit): Modifier {
    val currentAction by rememberUpdatedState(action)
    return pointerInput(downOnly) {
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            val distance = maxOf(viewConfiguration.touchSlop, 16.dp.toPx())
            while (true) {
                val pointer = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                    ?: return@awaitEachGesture
                if (!pointer.pressed || pointer.isConsumed || pointer.id != down.id) return@awaitEachGesture
                val delta = pointer.position - down.position
                if (abs(delta.x) >= distance) return@awaitEachGesture
                if (abs(delta.y) >= distance) {
                    if (downOnly && delta.y < 0) return@awaitEachGesture
                    pointer.consume()
                    currentAction(delta.y > 0)
                    return@awaitEachGesture
                }
            }
        }
    }
}
