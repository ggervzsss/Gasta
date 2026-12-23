package com.ggervzsss.gasta.app.design

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.*
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/** Only the logo observes the continuous clock. The dock and bird redraw during gestures. */
@Stable
internal class HomeMotion(private val routine: BirdRoutine = BirdRoutine()) {
    var phaseMillis by mutableIntStateOf(0)
        private set
    private var sweep by mutableFloatStateOf(-1f)
    val buttonLight by derivedStateOf { crest(sweep, .04f, .32f) }
    val ribbons by derivedStateOf { if (sweep in 0.16f..0.68f) sweep else -1f }
    var bird by mutableStateOf(BirdPose())
        private set

    private var time = 0.0
    private var action: BirdAction? = BirdAction.Flow
    private var start = 0.0
    private var tempo = 1f
    private var reaction: BirdAction? = null
    private var responded = 0.0

    fun react(to: BirdAction) {
        reaction = to
        responded = time
    }

    internal fun advance(millis: Double) {
        time += millis
        phaseMillis = (time % 2500).toInt()
        if (action == null && time >= start && reaction == null) {
            action = routine.next()
            start = time
            tempo = if (action == BirdAction.Flow) 1f else routine.tempo()
        }
        val current = action
        if (current == null && reaction == null) return
        val elapsed = (time - start).toFloat() * tempo
        if (current != null && elapsed >= current.millis) {
            start = time + routine.pauseAfter(current)
            action = null
        }
        sweep = if (action == BirdAction.Flow) elapsed / BirdAction.Flow.millis else -1f
        val pose = action?.pose(elapsed)
        val responseTime = (time - responded).toFloat()
        if (responseTime >= (reaction?.millis ?: 0)) reaction = null
        val response = reaction?.pose(responseTime)
        // A tap in midair must not teleport the bird back to its perch.
        bird = when {
            pose == null -> response ?: BirdPose()
            response == null -> pose
            else -> pose.copy(
                wing = maxOf(pose.wing, response.wing * (1 - pose.spread)), blink = maxOf(pose.blink, response.blink),
                chirp = maxOf(pose.chirp, response.chirp), down = maxOf(pose.down, response.down),
                tilt = pose.tilt + response.tilt * .55f, breath = maxOf(pose.breath, response.breath),
            )
        }
    }
}

@Composable
internal fun rememberHomeMotion(visible: Boolean, masked: Boolean): HomeMotion? {
    val motion = remember { HomeMotion() }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    val enabled = visible && lifecycle == Lifecycle.State.RESUMED && LocalWindowInfo.current.isWindowFocused &&
        scale > 0 && !powerSaver()
    var previousMask by remember { mutableStateOf(masked) }
    LaunchedEffect(masked) {
        if (masked != previousMask && enabled) motion.react(BirdAction.LookDown)
        previousMask = masked
    }
    LaunchedEffect(enabled, scale) {
        if (!enabled) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        // Use elapsed display time, including missed frames. Never enqueue catch-up draws.
        while (true) {
            val now = withInfiniteAnimationFrameNanos { it }
            if (now - last < 30_000_000L) continue
            motion.advance((now - last) / 1_000_000.0 / scale.coerceAtLeast(1f))
            last = now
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
