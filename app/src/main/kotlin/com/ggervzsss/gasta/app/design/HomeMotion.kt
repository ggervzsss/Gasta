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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.flow.first

// The editor and Home alternate ownership of the same visible dock.
internal val LocalEntryMotion = compositionLocalOf<HomeMotion?> { null }

@Stable
internal class HomeMotion(private val routine: BirdRoutine = BirdRoutine()) {
    val header = HeaderVisibility()
    var phaseMillis by mutableIntStateOf(0)
        private set
    private val sweep get() = phaseMillis / 2500f
    val buttonLight by derivedStateOf { crest(sweep, .04f, .32f) }
    val ribbons by derivedStateOf { if (sweep in 0.16f..0.68f) sweep else -1f }
    var entryDockVisible by mutableStateOf(false)
    var bird by mutableStateOf(BirdPose())
        private set

    private var time = 0.0
    private var action: BirdAction? = BirdAction.Flow
    private var walk: BirdWalk? = null
    val walking get() = walk != null
    private var start = 0.0
    private var tempo = 1f
    private var reaction: BirdAction? = null
    private var responded = 0.0

    private var pending: BirdAction? = null
    private var settling: BirdPose? = null

    fun requestTrip(trip: BirdAction) {
        require(trip.travel)
        // Finish an outing or hop on its feet. Keep only the latest request.
        if (action?.travel == true || action == BirdAction.Hop) {
            pending = trip
            return
        }
        pending = null
        settling = action?.pose((time - start).toFloat() * tempo)
        begin(trip, requested = true)
        if (settling != null) start += 150.0
    }

    private fun begin(next: BirdAction, requested: Boolean) {
        if (requested) routine.remember(next)
        action = next
        walk = when {
            next != BirdAction.Walk -> null
            requested -> routine.requestedWalk()
            else -> routine.nextWalk()
        }
        start = time
        tempo = if (next == BirdAction.Flow) 1f else routine.tempo()
    }

    fun react(to: BirdAction) {
        reaction = to
        responded = time
    }

    val active get() = action != null || reaction != null

    internal fun advance(millis: Double, allowNew: Boolean = true) {
        time += millis
        phaseMillis = (time % 2500).toInt()
        // A queued tap must not launch a second outing behind another screen.
        if (!allowNew) pending = null
        if (allowNew && !active && time >= start) {
            val trip = pending
            pending = null
            begin(trip ?: routine.next(), requested = trip != null)
        }
        val current = action
        if (current == null && reaction == null) return
        val elapsed = (time - start).toFloat() * tempo
        if (current != null && elapsed >= (walk?.millis ?: current.millis)) {
            start = time + if (pending == null) routine.pauseAfter(current) else 180
            action = null
            walk = null
        }
        if (time >= start || action == null) settling = null
        val pose = settling?.settle((time - start).toFloat()) ?: walk?.pose(elapsed) ?: action?.pose(elapsed)
        val responseTime = (time - responded).toFloat()
        if (responseTime >= (reaction?.millis ?: 0)) reaction = null
        val response = reaction?.pose(responseTime)
        // A tap in midair must not teleport the bird back to its perch.
        bird = when {
            pose == null -> response ?: BirdPose()
            response == null -> pose
            else -> pose.copy(
                wing = if ((pose.effects?.raised ?: 0f) > 0f) pose.wing else
                    maxOf(pose.wing, response.wing * (1 - pose.spread)),
                blink = maxOf(pose.blink, response.blink),
                chirp = maxOf(pose.chirp, response.chirp), down = maxOf(pose.down, response.down),
                tilt = pose.tilt + response.tilt * .55f, breath = maxOf(pose.breath, response.breath),
            )
        }
    }
}

// Ease out of a glance, stretch or doze before the first step or takeoff.
private fun BirdPose.settle(elapsed: Float): BirdPose {
    val weight = 1f - elapsed.ease(-150, 0)
    return BirdPose(gaze * weight, down * weight, turn * weight, tilt * weight,
        blink * weight, breath * weight, wing * weight, tail * weight,
        chirp * weight, tuck * weight, crouch = crouch * weight, spread = spread * weight)
}

@Composable
internal fun rememberHomeMotion(visible: Boolean = true, enabled: Boolean = true): HomeMotion? {
    val motion = remember { HomeMotion() }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    // A dialog takes window focus while its underlying activity remains visible.
    val running = enabled && lifecycle == Lifecycle.State.RESUMED &&
        scale > 0 && !LocalReducedMotion.current && !powerSaver()
    val homeVisible by rememberUpdatedState(visible)
    val flow by rememberUpdatedState(LocalPalette.current.flowingDock)
    LaunchedEffect(running, scale) {
        fun needsFrames() = (homeVisible && motion.header.visible) ||
            (flow && (homeVisible || motion.entryDockVisible) && motion.header.sheets.isEmpty())
        if (!running) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        // Use elapsed display time, including missed frames. Never enqueue catch-up draws.
        while (true) {
            if (!motion.active && !needsFrames()) {
                snapshotFlow { needsFrames() }.first { it }
                last = withInfiniteAnimationFrameNanos { it }
            }
            val now = withInfiniteAnimationFrameNanos { it }
            if (now - last < (if (motion.walking) 14_000_000L else 30_000_000L)) continue
            motion.advance((now - last) / 1_000_000.0 / scale.coerceAtLeast(1f),
                allowNew = homeVisible && motion.header.visible)
            last = now
        }
    }
    return if (running) motion else null
}

@Composable
internal fun powerSaver(): Boolean {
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
