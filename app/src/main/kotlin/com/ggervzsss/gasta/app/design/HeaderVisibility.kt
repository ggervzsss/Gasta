package com.ggervzsss.gasta.app.design

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen

// Sheets use separate windows. Compare screen coordinates, including nested sheets.
// Only the motion clock reads these values, so scrolling never recomposes the page.
internal val LocalHeaderVisibility = compositionLocalOf<HeaderVisibility?> { null }

internal class HeaderVisibility {
    var top by mutableStateOf<Float?>(null)
    val sheets = mutableStateMapOf<Any, Float>()
    val visible get() = top?.let { y -> sheets.values.none { it <= y + 1f } } == true
}

@Composable
internal fun Modifier.trackHeader(header: HeaderVisibility?): Modifier {
    if (header == null) return this
    DisposableEffect(header) { onDispose { header.top = null } }
    return onGloballyPositioned {
        header.top = if (it.boundsInRoot().isEmpty) null else it.positionOnScreen().y
    }
}

@Composable
internal fun Modifier.trackSheet(): Modifier {
    val header = LocalHeaderVisibility.current ?: return this
    val key = remember { Any() }
    DisposableEffect(header) { onDispose { header.sheets.remove(key) } }
    return onGloballyPositioned { header.sheets[key] = it.positionOnScreen().y }
}
