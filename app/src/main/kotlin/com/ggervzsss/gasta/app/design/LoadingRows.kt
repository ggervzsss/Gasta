package com.ggervzsss.gasta.app.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Reserve the list area immediately. Short reads never paint a placeholder.
 * A finite pulse avoids continuous work if a read is interrupted or fails. */
@Composable
internal fun LoadingPlaceholder(label: String, content: @Composable ColumnScope.() -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(160); visible = true }
    if (!visible) {
        Spacer(Modifier.fillMaxWidth().height(204.dp).semantics { contentDescription = label })
        return
    }
    val alpha = remember { Animatable(.12f) }
    val motion = (rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f) > 0 && !LocalReducedMotion.current && !powerSaver()
    LaunchedEffect(motion) {
        if (motion) repeat(3) {
            alpha.animateTo(.19f, tween(650))
            alpha.animateTo(.12f, tween(650))
        }
    }
    Column(Modifier.fillMaxWidth().semantics { contentDescription = label }
        .graphicsLayer { this.alpha = alpha.value }, content = content)
}

@Composable
internal fun LoadingRows(label: String) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    LoadingPlaceholder(label) {
        repeat(3) { index ->
            Row(Modifier.fillMaxWidth().height(68.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Spacer(Modifier.size(34.dp).background(color, CircleShape))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.fillMaxWidth(if (index == 1) .56f else .76f).height(12.dp).background(color, CircleShape))
                    Spacer(Modifier.fillMaxWidth(.42f).height(9.dp).background(color, CircleShape))
                }
                Spacer(Modifier.width(60.dp).height(12.dp).background(color, CircleShape))
            }
        }
    }
}
