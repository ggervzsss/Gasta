package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.GastaSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.Accounts
import com.ggervzsss.gasta.app.Top
import com.ggervzsss.gasta.app.design.HomeControls
import com.ggervzsss.gasta.app.design.UnderlinedTabs
import com.ggervzsss.gasta.app.home.AppMenu
import com.ggervzsss.gasta.app.home.MenuGesture
import com.ggervzsss.gasta.app.home.menuGesture

@Composable
internal fun EntryFrame(
    history: Boolean,
    quick: Boolean,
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
    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Column(Modifier.fillMaxSize().padding(bottom = if (history) 0.dp else GastaSize.dockClearance)
            .then(if (menu) Modifier.clearAndSetSemantics {} else Modifier)) {
            Top("Add expense", close) { Timestamp(time, onTime) }
            if (!history) {
                Box(Modifier.padding(horizontal = GastaSize.gutter)) {
                    UnderlinedTabs(listOf("Quick Add", "Manual Entry"), if (quick) 0 else 1,
                        icons = listOf(R.drawable.ic_quick, R.drawable.ic_edit), change = selectPage)
                }
            }
            if (resume != null) TextButton(resume, Modifier.fillMaxWidth()) { Text("Resume draft") }
            content()
        }
        if (!history) {
            AppMenu(menu, gesture, dismiss, choose)
            HomeControls(
                onAccounts = { choose(Accounts) }, onEntry = close, onMenu = if (menu) dismiss else open,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = GastaSize.dockInset),
                expanded = true, menuOpen = menu,
                menuModifier = Modifier.menuGesture(gesture, open, dismiss, choose),
            )
        }
    }
}
