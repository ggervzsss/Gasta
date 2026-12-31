package com.ggervzsss.gasta.app.entry

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.GastaSize
import com.ggervzsss.gasta.app.design.GastaMotion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.ggervzsss.gasta.app.design.LocalFeedbackHost
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.Accounts
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import com.ggervzsss.gasta.app.design.HomeControls
import com.ggervzsss.gasta.app.design.UnderlinedTabs
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.home.AppMenu
import com.ggervzsss.gasta.app.home.MenuGesture
import com.ggervzsss.gasta.app.home.menuGesture

@Composable
internal fun EntryFrame(
    history: Boolean,
    quick: Boolean,
    floating: Boolean = false,
    time: String,
    onTime: () -> Unit,
    close: () -> Unit,
    navigate: (NavKey) -> Unit,
    selectPage: (Int) -> Unit,
    content: @Composable ColumnScope.(Dp, Modifier) -> Unit,
) {
    val gesture = remember { MenuGesture() }
    var menu by remember { mutableStateOf(false) }
    val dismiss = { menu = false }
    val open = { menu = true }
    val choose: (NavKey) -> Unit = { menu = false; navigate(it) }
    val hasDock = !history && !floating
    val manual = hasDock && !quick
    // Reset the choice on page change, keeping the same animated silhouette.
    var collapsed by remember(manual) { mutableStateOf(false) }
    val progress = animateFloatAsState(
        if (collapsed) 1f else 0f, tween(if (com.ggervzsss.gasta.app.design.LocalReducedMotion.current) 0 else if (quick) GastaMotion.PageOpen else 360), label = "Collapse expense dock",
    ).value
    val reclaimed = (GastaSize.dockClearance + KeypadBottomGap - GastaSize.touch) * progress
    val bottom = if (hasDock) GastaSize.dockClearance - reclaimed else 0.dp
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding().padding(bottom = bottom)
            .then(if (menu) Modifier.clearAndSetSemantics {} else Modifier)) {
            Row(Modifier.fillMaxWidth().padding(start = GastaSize.gutter, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                // The notice temporarily occupies the title space without moving the keypad.
                val feedback = LocalFeedbackHost.current
                val notice = !floating && feedback?.state?.currentSnackbarData != null && feedback.windows.isEmpty()
                Text("Add expense", Modifier.weight(1f).semantics { heading() }.graphicsLayer {
                    alpha = if (notice) 0f else 1f
                }, style = MaterialTheme.typography.titleLarge)
                Timestamp(time, compact = notice && hasDock, onClick = onTime)
                // The historical editor has no dock, so it needs its own close control.
                if (history) IconButton(onClick = close) {
                    Icon(painterResource(R.drawable.ic_close), "Close expense entry")
                }
            }
            if (!history) {
                Box(Modifier.padding(horizontal = GastaSize.gutter).guide(Tour.Entry)) {
                    UnderlinedTabs(listOf("Quick Add", "Manual Entry"), if (quick) 0 else 1,
                        icons = listOf(R.drawable.ic_quick, R.drawable.ic_edit), change = selectPage)
                }
            }
            val keypad = if (manual && !menu) Modifier.verticalSwipe { down -> collapsed = down }
                else Modifier
            content(reclaimed, keypad)
        }
        if (hasDock) {
            AppMenu(menu, gesture, dismiss, choose)
            Box(Modifier.align(Alignment.BottomCenter).systemBarsPadding().displayCutoutPadding(),
                contentAlignment = Alignment.BottomCenter) {
                val collapse = { collapsed = true }
                val enabled = manual && !menu && !collapsed
                HomeControls(
                    onAccounts = { choose(Accounts) }, onEntry = close, onMenu = if (menu) dismiss else open,
                    modifier = Modifier.padding(bottom = GastaSize.dockInset)
                        .widthIn(max = GastaSize.dockWidth).expenseDock(progress, enabled, collapse),
                    expanded = true, menuOpen = menu, collapse = progress,
                    entryModifier = if (enabled) Modifier.collapseAction(collapse) else Modifier,
                    menuModifier = Modifier.menuGesture(gesture, open, dismiss, choose),
                )
                if (manual && progress == 1f) RestoreDock { collapsed = false }
            }
        }
    }
}
