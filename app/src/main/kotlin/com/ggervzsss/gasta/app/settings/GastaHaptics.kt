package com.ggervzsss.gasta.app.settings

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Short, fixed pulses also work on motors without amplitude control or composition primitives. */
internal class GastaHaptics(context: Context) {
    private val motor = try {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.takeIf { it.hasVibrator() }
    } catch (_: RuntimeException) {
        null
    }

    val available get() = motor != null

    fun interaction(kind: Feedback) {
        val duration = when (kind) {
            Feedback.Keypad -> 18L
            Feedback.Reorder -> 22L
            Feedback.Entry -> 32L
            Feedback.HoldMenu -> 38L
            else -> return
        }
        pulse(duration, VibrationAttributes.USAGE_TOUCH)
    }

    // The asynchronous transaction notice has its own alert. Never use
    // notification vibration as a fallback for suppressed touch feedback.
    fun saveNotice() = pulse(45L, VibrationAttributes.USAGE_NOTIFICATION)

    private fun pulse(duration: Long, usage: Int) {
        val vibrator = motor ?: return
        try {
            vibrator.vibrate(
                VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE),
                VibrationAttributes.createForUsage(usage),
            )
        } catch (_: RuntimeException) {
            // A denied request or unavailable service must never interrupt entry or Undo.
        }
    }
}

@Composable
internal fun rememberHaptics(): GastaHaptics {
    val context = LocalContext.current.applicationContext
    return remember(context) { GastaHaptics(context) }
}
