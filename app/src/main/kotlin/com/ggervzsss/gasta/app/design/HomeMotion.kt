package com.ggervzsss.gasta.app.design

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.runtime.*
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Only the small drawing layers observe these values. There is no clock running between gestures. */
@Stable
internal class HomeMotion {
    var sweep by mutableFloatStateOf(-1f)
        private set
    // The button settles before the ribbons, which finish before the lettering.
    val buttonLight by derivedStateOf { crest(sweep, .04f, .32f) }
    val ribbons by derivedStateOf { if (sweep in 0.16f..0.68f) sweep else -1f }
    var bird by mutableStateOf(BirdPose())
        private set
    var greetings by mutableIntStateOf(0)
        private set

    fun greet() { greetings++ }

    fun rest() {
        sweep = -1f
        bird = BirdPose()
    }

    suspend fun play(action: BirdAction, scale: Float) {
        val start = withFrameNanos { it }
        // Sample at about 30 fps. Keep time on the display clock so skipped
        // frames cannot stretch a gesture or cause a backlog of draw calls.
        var lastDraw = start
        while (true) {
            val now = withFrameNanos { it }
            val elapsed = (now - start) / 1_000_000f / scale
            if (elapsed >= action.millis) break
            if (now - lastDraw < 30_000_000L) continue
            lastDraw = now
            if (action == BirdAction.Flow) sweep = elapsed / action.millis
            bird = action.pose(elapsed)
        }
        rest()
    }
}

@Composable
internal fun rememberHomeMotion(visible: Boolean, masked: Boolean): HomeMotion? {
    val motion = remember { HomeMotion() }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    val enabled = visible && lifecycle == Lifecycle.State.RESUMED && LocalWindowInfo.current.isWindowFocused &&
        scale > 0 && !powerSaver()
    var arrived by remember { mutableStateOf(false) }
    var greeted by remember { mutableIntStateOf(0) }
    var hidden by remember { mutableStateOf(masked) }
    LaunchedEffect(enabled, scale, motion.greetings, masked) {
        if (!enabled) return@LaunchedEffect
        val first = when {
            !arrived -> BirdAction.Flow
            greeted != motion.greetings -> BirdAction.Greet
            hidden != masked -> BirdAction.LookDown
            else -> null
        }
        hidden = masked
        greeted = motion.greetings
        arrived = true
        try {
            val speed = scale.coerceAtLeast(1f)
            if (first != null) motion.play(first, speed)
            var count = 0
            while (true) {
                delay(Random.nextLong(3500, 5800))
                val action = when (++count % 4) {
                    0 -> BirdAction.Flow
                    2 -> if (Random.nextBoolean()) BirdAction.LookDown else BirdAction.Listen
                    else -> BirdAction.Blink
                }
                motion.play(action, speed)
            }
        } finally {
            motion.rest()
        }
    }
    return if (enabled) motion else null
}

@Composable
private fun powerSaver(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { requireNotNull(context.getSystemService(PowerManager::class.java)) }
    var saving by remember(power) { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { saving = power.isPowerSaveMode }
        }
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            Context.RECEIVER_NOT_EXPORTED)
        saving = power.isPowerSaveMode
        onDispose { context.unregisterReceiver(receiver) }
    }
    return saving
}
