package com.ggervzsss.gasta.app.design

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay

internal enum class PageOrigin { Parent, Dock, Shortcut, DirectStatement, SheetParent }

// A dock launch rises only a little. The outgoing text clears early so the two
// sets of figures don't read as a single amount in the middle of the fade.
internal fun PageOrigin.motion(
    depth: Int, direction: Int, lift: Int, back: Boolean = false, predictive: Boolean = false,
): ContentTransform {
    if (depth != 1 || this == PageOrigin.Parent) {
        return pageSlide(if (back) -direction else direction,
            if (back) GastaMotion.PageBack else GastaMotion.PageOpen, predictive)
    }
    // The shortcut's sheet supplies the entrance. Back from its parent
    // still fades to Home like any other external destination.
    if (this == PageOrigin.SheetParent && !back) return EnterTransition.None togetherWith ExitTransition.None
    val ease = if (predictive) LinearEasing else LinearOutSlowInEasing
    val duration = if (this != PageOrigin.Dock) GastaMotion.Fade
        else if (back) GastaMotion.DockBack else GastaMotion.DockOpen
    val delay = duration / 4
    val enter = fadeIn(tween(duration - delay, delay, LinearOutSlowInEasing))
    val exit = fadeOut(tween(duration / 3, easing = LinearEasing))
    if (this != PageOrigin.Dock) return enter togetherWith exit
    return if (back) enter togetherWith (exit + slideOutVertically(tween(duration / 2, easing = ease)) { lift })
    else (enter + slideInVertically(tween(duration - delay, delay, ease)) { lift }) togetherWith exit
}

// Keep the feature's existing saved selection as the single source of truth.
// Rendering the entry key (including outgoing keys) keeps both pages distinct
// during an interrupted transition or a cancelled predictive Back.
@Composable
internal fun <T : Any> NestedPages(path: List<T>, back: () -> Unit, page: @Composable (T) -> Unit) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    NavDisplay(
        backStack = path,
        modifier = Modifier.fillMaxSize(),
        onBack = back,
        transitionSpec = { pageSlide(direction, GastaMotion.PageOpen) },
        popTransitionSpec = { pageSlide(-direction, GastaMotion.PageBack) },
        predictivePopTransitionSpec = { pageSlide(-direction, GastaMotion.PageBack, predictive = true) },
        entryProvider = { key -> NavEntry(key) { page(it) } },
    )
}

// Archive and item pages keep the identity of the row they came from. A loan
// bundle can add a second detail, so Back first reveals the bundle again.
internal sealed interface RecordPage {
    data object Active : RecordPage
    data object Archive : RecordPage
    data class Detail(val id: String, val component: Boolean = false) : RecordPage
}

internal fun recordPath(archived: Boolean, selected: String?, component: String? = null) = buildList {
    add(RecordPage.Active)
    if (archived) add(RecordPage.Archive)
    if (selected != null) {
        add(RecordPage.Detail(selected))
        if (component != null) add(RecordPage.Detail(component, component = true))
    }
}
