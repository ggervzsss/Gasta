package com.ggervzsss.gasta.app.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R

/** Attach the editor's transition anchor to entryModifier. Leave system insets to the Home host. */
@Composable
fun HomeControls(
    onBudget: () -> Unit,
    onEntry: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    entryModifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier.widthIn(max = 233.dp).fillMaxWidth().height(76.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingControl(R.drawable.ic_wallet, stringResource(R.string.budget_options), onBudget)
            FloatingControl(
                R.drawable.ic_plus,
                stringResource(R.string.manual_expense),
                onEntry,
                modifier = entryModifier,
                primary = true,
            )
            FloatingControl(R.drawable.ic_grid, stringResource(R.string.app_menu), onMenu)
        }
    }
}

@Composable
private fun FloatingControl(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 850f),
        label = "Home control press",
    )
    Surface(
        onClick = onClick,
        interactionSource = interactions,
        modifier = modifier
            .size(width = if (primary) 74.dp else 50.dp, height = if (primary) 62.dp else 50.dp)
            .semantics { role = Role.Button }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = if (primary) MaterialTheme.shapes.large else CircleShape,
        color = if (primary) scheme.primaryContainer else scheme.secondaryContainer,
        contentColor = if (primary) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
        shadowElevation = if (primary) 4.dp else 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), label, Modifier.size(if (primary) 34.dp else 22.dp))
        }
    }
}
