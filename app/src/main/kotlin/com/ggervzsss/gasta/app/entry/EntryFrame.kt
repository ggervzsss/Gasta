package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.GastaSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.ggervzsss.gasta.app.design.LocalFeedbackHost
import androidx.compose.ui.semantics.clearAndSetSemantics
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
    resume: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val gesture = remember { MenuGesture() }
    var menu by remember { mutableStateOf(false) }
    val dismiss = { menu = false }
    val open = { menu = true }
    val choose: (NavKey) -> Unit = { menu = false; navigate(it) }
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding().padding(bottom = if (history || floating) 0.dp else GastaSize.dockClearance)
            .then(if (menu) Modifier.clearAndSetSemantics {} else Modifier)) {
            Row(Modifier.fillMaxWidth().padding(start = GastaSize.gutter, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                // The notice temporarily occupies the title space without moving the keypad.
                val feedback = LocalFeedbackHost.current
                Text("Add expense", Modifier.weight(1f).semantics { heading() }.graphicsLayer {
                    alpha = if (feedback?.state?.currentSnackbarData == null || feedback.windows.isNotEmpty()) 1f else 0f
                }, style = MaterialTheme.typography.titleLarge)
                Timestamp(time, onTime)
                // The historical editor has no dock, so it needs its own close control.
                if (history || floating) IconButton(onClick = close) {
                    Icon(painterResource(R.drawable.ic_close), "Close expense entry")
                }
            }
            if (!history) {
                Box(Modifier.padding(horizontal = GastaSize.gutter).guide(Tour.Entry)) {
                    UnderlinedTabs(listOf("Quick Add", "Manual Entry"), if (quick) 0 else 1,
                        icons = listOf(R.drawable.ic_quick, R.drawable.ic_edit), change = selectPage)
                }
            }
            if (resume != null) TextButton(resume, Modifier.fillMaxWidth()) { Text("Resume draft") }
            content()
        }
        if (!history && !floating) {
            AppMenu(menu, gesture, dismiss, choose)
            HomeControls(
                onAccounts = { choose(Accounts) }, onEntry = close, onMenu = if (menu) dismiss else open,
                modifier = Modifier.align(Alignment.BottomCenter).systemBarsPadding().displayCutoutPadding().padding(bottom = GastaSize.dockInset),
                expanded = true, menuOpen = menu,
                menuModifier = Modifier.menuGesture(gesture, open, dismiss, choose),
            )
        }
    }
}
