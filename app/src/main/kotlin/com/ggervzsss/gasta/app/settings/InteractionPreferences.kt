package com.ggervzsss.gasta.app.settings

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal val LocalPreferences = compositionLocalOf { Appearance() }

@Composable
internal fun ApplyPreferences(style: Appearance, content: @Composable () -> Unit) {
    val device = LocalDensity.current
    val adjusted = remember(device, style.textSize) {
        if (style.textSize == TextSize.Default) device else Density(device.density, device.fontScale * style.textSize.scale)
    }
    CompositionLocalProvider(LocalDensity provides adjusted, LocalPreferences provides style, content = content)
}

@Composable
internal fun interactionFeedback(kind: Feedback): () -> Unit {
    val enabled = LocalPreferences.current.allows(kind)
    val feedback = LocalHapticFeedback.current
    return remember(enabled, feedback, kind) {
        {
            if (enabled) feedback.performHapticFeedback(when (kind) {
                Feedback.HoldMenu -> HapticFeedbackType.LongPress
                Feedback.Keypad -> HapticFeedbackType.KeyboardTap
                else -> HapticFeedbackType.SegmentTick
            })
        }
    }
}

/** Observe one deliberate, parallel drag. Leave one-finger scrolling and system gestures alone. */
@Composable
internal fun Modifier.themeSwipe(enabled: Boolean, toggle: () -> Unit): Modifier {
    val change by rememberUpdatedState(toggle)
    if (!enabled) return this
    return pointerInput(Unit) {
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val threshold = 78.dp.toPx()
            var origins = emptyMap<androidx.compose.ui.input.pointer.PointerId, androidx.compose.ui.geometry.Offset>()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.filter { it.pressed }
                if (fingers.isEmpty() || fingers.size > 2) break
                if (origins.isEmpty()) {
                    if (fingers.first().uptimeMillis - first.uptimeMillis > 260) break
                    if (fingers.size == 2) origins = fingers.associate { it.id to it.position }
                    continue
                }
                if (fingers.size != 2 || fingers.any { it.id !in origins }) break
                val motion = fingers.map { it.position - origins.getValue(it.id) }
                if (motion.any { abs(it.x) > threshold * .6f || it.y < -threshold * .2f }) break
                if (motion.all { it.y > threshold }) {
                    fingers.forEach { it.consume() }
                    change()
                    break
                }
            }
        }
    }
}
