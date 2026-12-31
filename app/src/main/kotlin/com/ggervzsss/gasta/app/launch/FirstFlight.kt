package com.ggervzsss.gasta.app.launch

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.design.GastaMotion
import com.ggervzsss.gasta.app.design.LocalGastaColors
import kotlin.math.max
import kotlin.math.min

internal enum class Anchor { Logo, Mascot, Illustration, Account, Dock, Card, Activity, Settings }

/** Coordinates come from the laid out Home, including insets, tablet gutters and larger type. */
internal class Flight(private val dock: GraphicsLayer? = null) {
    val clock = Animatable(0f)
    private val targets = mutableMapOf<Anchor, Rect>()
    fun target(key: Anchor) = targets[key]?.takeUnless { it.isEmpty }

    fun Modifier.attach(key: Anchor): Modifier {
        val measured = when (key) {
            Anchor.Logo, Anchor.Mascot, Anchor.Illustration, Anchor.Account, Anchor.Dock ->
                onGloballyPositioned { targets[key] = it.boundsInRoot() }
            else -> this
        }
        // Draw the actual dock once, above the expanding circle and behind the
        // falling wallet. Recording the small layer avoids clipping any buttons.
        if (key == Anchor.Dock && dock != null) return measured.drawWithContent {
            dock.record { this@drawWithContent.drawContent() }
        }
        if (key == Anchor.Account) return measured
        return measured.graphicsLayer {
            val t = clock.value
            alpha = when (key) {
                Anchor.Mascot -> step(t, 2.19f, 2.21f)
                Anchor.Logo -> step(t, 1.905f, 1.97f)
                Anchor.Illustration -> step(t, 1.76f, 1.93f)
                Anchor.Card -> step(t, 1.97f, 2.25f)
                Anchor.Settings -> step(t, 1.98f, 2.21f)
                else -> step(t, 1.84f, 2.13f)
            }
            translationY = density * (1 - alpha) * when (key) {
                Anchor.Card -> 15f
                Anchor.Activity -> 8f
                else -> 0f
            }
        }
    }

    fun drawDock(scope: DrawScope) {
        val layer = dock ?: return
        val bounds = target(Anchor.Dock) ?: return
        val t = clock.value
        val empty = target(Anchor.Illustration) != null
        val alpha = if (empty) step(t, 2.01f, 2.31f) else step(t, 1.21f, 1.58f)
        if (alpha == 0f) return
        layer.alpha = alpha
        val rise = (1 - alpha) * (if (empty) 22 else 28) * scope.density
        scope.translate(bounds.left, bounds.top + rise) { drawLayer(layer) }
    }
}

private val LocalFlight = staticCompositionLocalOf<Flight?> { null }
internal val flightInProgress: Boolean @Composable get() = LocalFlight.current != null

@Composable
internal fun Modifier.arrival(anchor: Anchor) = LocalFlight.current?.run { this@arrival.attach(anchor) } ?: this

@Composable
internal fun FirstFlight(
    cold: Boolean, interrupted: Boolean, content: @Composable (flying: Boolean) -> Unit,
) {
    var active by remember { mutableStateOf(cold) }
    val skip = { active = false }
    val motion = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    val flying = active && !interrupted && motion > 0f && !com.ggervzsss.gasta.app.design.LocalReducedMotion.current
    val flight = if (flying) {
        val foreground = rememberGraphicsLayer()
        remember(foreground) { Flight(foreground) }
    } else null
    LaunchedEffect(flight) {
        if (flight != null) {
            // Let the first layout reach the display before advancing the flight clock.
            withFrameNanos { }
            flight.clock.animateTo(GastaMotion.Flight / 1000f, tween(GastaMotion.Flight, easing = LinearEasing))
        }
        skip()
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalFlight provides flight) {
            Box(if (flying) Modifier.clearAndSetSemantics {} else Modifier) { content(flying) }
        }
        if (flight != null) {
            BackHandler(onBack = skip)
            FlightScene(flight, skip)
        }
    }
}

@Composable
internal fun FlightScene(flight: Flight, skip: () -> Unit) {
    val dark = LocalGastaColors.current.dark
    val sky = skyline(dark)
    val delivery = delivery(dark)
    val background = MaterialTheme.colorScheme.surface
    val brand = if (dark) Color.White else Color(0xFF0A56BA)
    val safe = WindowInsets.safeDrawing
    val signature = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, letterSpacing = .35.sp)
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.headlineMedium.copy(
        fontSize = 64.sp, lineHeight = 92.sp, letterSpacing = (-3.8).sp,
    )
    Box(Modifier.fillMaxSize().semantics { contentDescription = "Gasta" }
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClickLabel = "Skip animation", onClick = skip)
        .drawWithCache {
            val text = measurer.measure("Gasta", style, softWrap = false)
            val mark = measurer.measure("ggervzsss", signature, softWrap = false)
            val corner = Offset(size.width - safe.getRight(this, layoutDirection) - 18.dp.toPx() - mark.size.width,
                size.height - safe.getBottom(this) - 12.dp.toPx() - mark.size.height)
            val unit = min(size.width / 400, size.height / 836)
            val offset = Offset((size.width - 400 * unit) / 2, (size.height - 836 * unit) / 2)
            val gradient = if (dark) Brush.verticalGradient(
                .15f to Color(0xFF102D5A), .39f to Color(0xFF18437B),
                .60f to Color(0xFF3965AC), .77f to Color(0xFF836FA1),
            ) else Brush.verticalGradient(
                0f to Color(0xFF92CEFF), .26f to Color(0xFFDDECFF),
                .54f to Color(0xFFFBFDFF), .74f to Color(0xFFFFF0CC),
            )
            val path = Path()
            onDrawBehind {
                val t = flight.clock.value
                val billfold = flight.target(Anchor.Illustration)
                val target = billfold ?: flight.target(Anchor.Account)
                val logo = flight.target(Anchor.Logo)
                val landing = Landing(
                    target?.let { (it.center - offset) / unit } ?: Offset(125f, 766f),
                    target?.let { it.width / unit } ?: 22f,
                    billfold != null,
                    flight.target(Anchor.Mascot)?.let { (it.center - offset) / unit } ?: Offset(124f, 70f),
                )
                if (t < 2.055f) {
                    val reveal = step(t, landing.impact, 2.09f)
                    val center = landing.drop * unit + offset
                    val radius = reveal * max(size.width, size.height) * if (billfold != null) .65f else 1.06f
                    fun DrawScope.landscape() {
                        drawRect(gradient)
                        scale(size.width / 400, size.height / 836, Offset.Zero) { sky.draw(this, t) }
                        drawText(mark, Color.White, corner, alpha = .74f * (1 - step(t, 1.25f, 1.65f)))
                        if (t > 1.81f) drawRect(background, alpha = step(t, 1.81f, 2.055f))
                    }
                    if (radius <= 0f) landscape() else {
                        path.rewind()
                        path.addOval(Rect(center, radius))
                        clipPath(path, ClipOp.Difference) { landscape() }
                    }
                    val travel = step(t, 1.14f, 1.91f)
                    val end = logo?.center ?: (Offset(65f, 70f) * unit + offset)
                    val position = lerp(Offset(200f, 228f) * unit + offset, end, travel)
                    val startScale = 168 * unit / text.size.width
                    val endScale = (logo?.width ?: (76 * unit)) / text.size.width
                    val zoom = startScale + (endScale - startScale) * travel
                    withTransform({ translate(position.x, position.y); scale(zoom, zoom, Offset.Zero) }) {
                        drawText(text, brand, Offset(-text.size.width / 2f, -text.size.height / 2f),
                            alpha = (.15f + .85f * step(t, 0f, .42f)) * (1 - step(t, 1.90f, 1.97f)))
                    }
                }
                flight.drawDock(this)
                withTransform({ translate(offset.x, offset.y); scale(unit, unit, Offset.Zero) }) {
                    delivery.draw(this, t, landing)
                }
            }
        })
}
