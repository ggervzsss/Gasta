package com.ggervzsss.gasta.app.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.launch.Anchor
import com.ggervzsss.gasta.app.launch.arrival

/** Attach the editor's transition anchor to entryModifier. Leave system insets to the Home host. */
@Composable
internal fun HomeControls(
    onAccounts: () -> Unit,
    onEntry: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    entryModifier: Modifier = Modifier,
    menuModifier: Modifier = Modifier,
    expanded: Boolean = false,
    menuOpen: Boolean = false,
    collapse: Float = 0f,
    motion: HomeMotion? = null,
) {
    val palette = LocalPalette.current
    val dark = palette.night
    val editor = LocalEntryMotion.current
    val clock = if (expanded) editor else motion.takeIf { editor == null }
    val flow = clock?.takeIf { palette.flowingDock && collapse == 0f }
    if (expanded && flow != null) DisposableEffect(flow) {
        flow.entryDockVisible = true
        onDispose { flow.entryDockVisible = false }
    }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // Only the glass and side controls fade. Keep one continuous
        // silhouette from the close button to the restore handle.
        val visibility = (1f - 2f * collapse).coerceAtLeast(0f)
        if (visibility > 0f) Row(
            modifier = Modifier.guide(Tour.Start, GuideSpot.Dock).widthIn(max = GastaSize.dockWidth)
                .fillMaxWidth().height(GastaSize.dockHeight).graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    alpha = visibility
                    scaleX = 1f - .6f * collapse
                    scaleY = 1f - .85f * collapse
                }.dockGlass(dark).dockFlow(palette, flow).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingControl(R.drawable.ic_wallet, "Accounts", onAccounts)
            FloatingControl(
                if (menuOpen) R.drawable.ic_close else R.drawable.ic_grid,
                if (menuOpen) "Close App Menu" else stringResource(R.string.app_menu),
                onMenu, menuModifier,
            )
        } else Spacer(Modifier.height(GastaSize.dockHeight))
        val label = if (expanded) "Close expense entry" else stringResource(R.string.manual_expense)
        if (collapse == 0f) {
            FloatingControl(if (expanded) R.drawable.ic_close else null, label, onEntry,
                modifier = entryModifier.guide(Tour.Start, GuideSpot.Bird), primary = true, motion = flow)
        } else {
            Surface(
                modifier = Modifier.size(54.dp + 4.dp * collapse, 54.dp - 49.dp * collapse),
                shape = CircleShape,
                color = androidx.compose.ui.graphics.lerp(entryColor(), MaterialTheme.colorScheme.onSurfaceVariant, collapse),
            ) {
                if (visibility > 0f) Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_close), null, Modifier.size(GastaSize.toolbarIcon * visibility),
                        tint = Color.White.copy(alpha = visibility))
                }
            }
        }
    }
}

@Composable
private fun entryColor() = if (LocalPalette.current.blue && !LocalGastaColors.current.dark) Color(0xFF0B60CF) else LocalGastaColors.current.button

@Composable
private fun FloatingControl(
    icon: Int?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    motion: HomeMotion? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(if (LocalReducedMotion.current) 0 else GastaMotion.Press),
        label = "Home control press",
    )
    Surface(
        onClick = onClick,
        interactionSource = interactions,
        modifier = modifier
            .size(width = if (primary) 54.dp else GastaSize.touch, height = if (primary) 54.dp else GastaSize.touch)
            .semantics { role = Role.Button }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = CircleShape,
        color = if (primary) entryColor() else Color.Transparent,
        shadowElevation = if (primary && LocalPalette.current.classicGlass) 4.dp else 0.dp,
        contentColor = if (primary) Color.White else scheme.onSurface,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (icon == null) DockBird(label, motion)
            else {
                val target = if (icon == R.drawable.ic_wallet) Modifier.arrival(Anchor.Account) else Modifier
                if (icon == R.drawable.ic_close && !primary) {
                    Box(Modifier.size(40.dp).background(scheme.surfaceContainerLowest, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(icon), label, Modifier.size(GastaSize.toolbarIcon), tint = scheme.primary)
                    }
                } else Icon(painterResource(icon), label, target.size(GastaSize.toolbarIcon))
            }
        }
    }
}
