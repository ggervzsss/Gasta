package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.Accounts
import com.ggervzsss.gasta.app.Top
import com.ggervzsss.gasta.app.design.HomeControls
import com.ggervzsss.gasta.app.design.LocalGastaColors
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
        Column(Modifier.fillMaxSize().padding(bottom = if (history) 0.dp else 74.dp)
            .then(if (menu) Modifier.clearAndSetSemantics {} else Modifier)) {
            Top("Add expense", close) { Timestamp(time, onTime) }
            if (!history) {
                Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 18.dp)) {
                    listOf("Quick Add", "Manual Entry").forEachIndexed { index, label ->
                        val selected = (index == 0) == quick
                        Column(Modifier.weight(1f).selectable(selected, role = Role.Tab) { selectPage(index) }) {
                            val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                                Text(label, style = MaterialTheme.typography.titleSmall, color = tint)
                            }
                            Spacer(Modifier.fillMaxWidth().height(2.dp).background(
                                if (selected) tint else LocalGastaColors.current.hairline))
                        }
                    }
                }
            }
            if (resume != null) TextButton(resume, Modifier.fillMaxWidth()) { Text("Resume draft") }
            content()
        }
        if (!history) {
            AppMenu(menu, gesture, dismiss, choose)
            HomeControls(
                onAccounts = { choose(Accounts) }, onEntry = close, onMenu = if (menu) dismiss else open,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                expanded = true, menuOpen = menu,
                menuModifier = Modifier.menuGesture(gesture, open, dismiss, choose),
            )
        }
    }
}
