package com.ggervzsss.gasta.app.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.launch.Anchor
import com.ggervzsss.gasta.app.launch.arrival
import com.ggervzsss.gasta.app.launch.flightInProgress
import com.ggervzsss.gasta.app.design.*

/** Play a single gesture per cue. Only the drawing layer reads the animation clock. */
@Composable
internal fun GuideBird(pose: BirdAction, size: Dp, modifier: Modifier = Modifier, interactive: Boolean = false) {
    val bird = remember { PerchedBird() }
    val dark = LocalGastaColors.current.dark
    val savePower = flightInProgress || powerSaver()
    var taps by remember(pose) { mutableIntStateOf(0) }
    val action = when {
        taps == 0 -> pose
        taps % 2 == 1 -> BirdAction.Hop
        else -> BirdAction.Stretch
    }
    val time = remember { Animatable(0f) }
    LaunchedEffect(pose, taps, savePower) {
        time.snapTo(0f)
        if (!savePower) time.animateTo(action.millis.toFloat(), tween(action.millis, easing = LinearEasing))
    }
    val greet = if (!interactive) Modifier else Modifier
        .semantics { contentDescription = "Play with the Gasta bird" }
        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { taps++ }
    Canvas(modifier.size(size).then(greet)) {
        val frame = action.pose(time.value)
        val speaking = if (taps == 0) BirdAction.Chirrup.pose(time.value).chirp else 0f
        scale(this.size.width / 250f, this.size.height / 250f, Offset.Zero) {
            with(bird) { draw(frame.copy(chirp = maxOf(frame.chirp, speaking)), dark, 0f) }
        }
    }
}

@Composable
internal fun GuideScene(pose: BirdAction, height: Dp, prop: Int? = null) {
    val art = requireNotNull(LocalIllustrations.current)
    val drift = remember { Animatable(0f) }
    val savePower = flightInProgress || powerSaver()
    LaunchedEffect(savePower) {
        if (!savePower) drift.animateTo(1f, tween(1800))
    }
    Box(Modifier.fillMaxWidth().height(height).clipToBounds(), contentAlignment = Alignment.Center) {
        Image(art.vector(R.drawable.art_flight_sun), null,
            Modifier.align(Alignment.TopEnd).padding(end = 34.dp, top = 10.dp).size(height * .32f))
        Image(art.vector(R.drawable.art_flight_cloud), null,
            Modifier.align(Alignment.TopStart).padding(top = height * .15f).width(height * .53f)
                .graphicsLayer { translationX = (drift.value * 24 - 8).dp.toPx() })
        Image(art.vector(R.drawable.art_flight_city), null,
            Modifier.fillMaxWidth().fillMaxHeight(.61f).align(Alignment.BottomCenter)
                .graphicsLayer { alpha = .46f; compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val edge = Brush.horizontalGradient(0f to Color.Transparent, .14f to Color.White,
                        .86f to Color.White, 1f to Color.Transparent)
                    val haze = Brush.verticalGradient(listOf(Color.White, Color.Transparent))
                    onDrawWithContent {
                        drawContent()
                        drawRect(edge, blendMode = BlendMode.DstIn)
                        drawRect(haze, blendMode = BlendMode.DstIn)
                    }
                },
            contentScale = ContentScale.FillWidth, alignment = Alignment.TopCenter)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) {
            GuideBird(pose, height * .72f, Modifier.arrival(Anchor.Mascot), interactive = true)
            if (prop != null) Illustration(prop, size = height * .42f)
        }
    }
}
