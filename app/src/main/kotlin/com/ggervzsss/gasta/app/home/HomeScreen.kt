package com.ggervzsss.gasta.app.home

import com.ggervzsss.gasta.app.activity.HIDDEN
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.ActivityRow
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.launch.Anchor
import com.ggervzsss.gasta.app.launch.arrival
import com.ggervzsss.gasta.app.launch.flightInProgress
import com.ggervzsss.gasta.ledger.CASH
import com.ggervzsss.gasta.ledger.Dashboard
import com.ggervzsss.gasta.ledger.Purchase
import com.ggervzsss.gasta.ledger.Start
import com.ggervzsss.gasta.ledger.money

@Composable
fun HomeScreen(
    home: Dashboard,
    masked: Boolean,
    onMask: () -> Unit,
    onSettings: () -> Unit,
    budgetForm: @Composable () -> Unit,
    onAccounts: () -> Unit,
    onRollover: () -> Unit,
    onAdd: () -> Unit,
    onDecrease: () -> Unit,
    onTransfer: () -> Unit,
    onHistory: () -> Unit,
    onReceipt: (String) -> Unit,
    onBudget: () -> Unit,
    onEntry: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    entryModifier: Modifier = Modifier,
    onLog: () -> Unit = onHistory,
    onReserves: () -> Unit = onBudget,
    menuOpen: Boolean = false,
    unobscured: Boolean = true,
    onDismissMenu: () -> Unit = {},
    onDestination: (NavKey) -> Unit = {},
) {
    val gesture = remember { MenuGesture() }
    val list = rememberLazyListState()
    // The dock stays on screen when the list recycles the header.
    val motion = rememberHomeMotion(unobscured && !flightInProgress, masked)
    val frost = if (!flightInProgress && list.canScrollForward)
        Modifier.frostUnderDock(MaterialTheme.colorScheme.surface) else Modifier
    val position = home.position
    val hasAccount = position.accounts.values.any { !it.archived }
    val details = LocalGastaColors.current
    Surface(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Spacer(Modifier.matchParentSize().homeSky(details.dark, list))
            LazyColumn(
                Modifier.systemBarsPadding().displayCutoutPadding().widthIn(max = 640.dp).fillMaxSize().then(frost).imePadding()
                    .then(if (menuOpen) Modifier.clearAndSetSemantics {} else Modifier),
                state = list,
                contentPadding = PaddingValues(start = GastaSize.gutter, end = GastaSize.gutter,
                    top = 0.dp, bottom = 118.dp),
            ) {
                item(key = "header") { HomeHeader(onSettings, motion) }
                item(key = "budget") {
                    BudgetCard(Modifier.arrival(Anchor.Card)) {
                        if (home.active) {
                            DailyBalance(home, masked, onMask, onBudget, onReserves)
                            BudgetActions(onAdd, onDecrease, onTransfer, canDecrease = position.available > 0,
                                canTransfer = position.available > 0 || hasAccount)
                        } else {
                            Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Start today’s budget", style = MaterialTheme.typography.titleLarge)
                                if (masked) Primary("Set budget", click = onRollover)
                                else budgetForm()
                            }
                        }
                    }
                }
                item(key = "today") {
                    Row(
                        Modifier.fillMaxWidth().arrival(Anchor.Activity).padding(top = 8.dp, start = 4.dp).heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val populated = home.recent.isNotEmpty()
                        Row(
                            Modifier.heightIn(min = GastaSize.touch)
                                .then(if (populated) Modifier.clickable(role = Role.Button, onClick = onLog) else Modifier)
                                .semantics { heading() },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Today", style = MaterialTheme.typography.titleLarge, fontSize = 20.sp)
                            if (populated) Icon(painterResource(R.drawable.ic_chevron), null,
                                Modifier.padding(start = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.weight(1f))
                        if (home.cursor.revision > 0) {
                            TextButton(onClick = onHistory, contentPadding = PaddingValues(horizontal = 2.dp)) {
                                Text("View all", style = MaterialTheme.typography.labelMedium)
                                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp))
                            }
                        }
                    }
                }
                if (home.recent.isEmpty()) item(key = "empty") {
                    EmptyLog()
                }
                itemsIndexed(home.recent, key = { _, row -> "tx-" + row.entry.id }) { i, row ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 51.dp, end = 4.dp), color = details.hairline)
                    Box(Modifier.arrival(Anchor.Activity)) { ActivityRow(row, position, masked) { onReceipt(row.entry.id) } }
                }
            }
            AppMenu(menuOpen, gesture, onDismissMenu, onDestination)
            HomeControls(
                onAccounts, onEntry, if (menuOpen) onDismissMenu else onMenu,
                modifier = Modifier.align(Alignment.BottomCenter).systemBarsPadding().displayCutoutPadding().padding(bottom = GastaSize.dockInset).arrival(Anchor.Dock),
                entryModifier = entryModifier, menuOpen = menuOpen, motion = motion,
                menuModifier = Modifier.menuGesture(gesture, onMenu, onDismissMenu, onDestination),
            )
        }
    }
}

@Composable
internal fun HomeHeader(onSettings: () -> Unit, motion: HomeMotion?) {
    val colors = LocalGastaColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 69.dp).padding(start = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        val layout = remember { mutableStateOf<TextLayoutResult?>(null) }
        Text("Gasta", Modifier.arrival(Anchor.Logo).wordmarkFlow(colors.dark, motion) { layout.value }
            .semantics { heading() }, onTextLayout = { layout.value = it },
            color = colors.brand, maxLines = 1,
            style = MaterialTheme.typography.headlineMedium, fontSize = 29.sp, letterSpacing = (-1.15).sp)
        Spacer(Modifier.width(3.dp))
        BoxWithConstraints(Modifier.weight(1f)) {
            HeaderBird(Modifier.arrival(Anchor.Mascot), motion, (maxWidth - 52.dp).coerceIn(0.dp, 216.dp))
        }
        IconButton(onClick = onSettings, modifier = Modifier.arrival(Anchor.Settings)) {
            Icon(painterResource(R.drawable.ic_settings), "Settings", Modifier.size(GastaSize.toolbarIcon))
        }
    }
}

@Composable
private fun DailyBalance(
    home: Dashboard, masked: Boolean, onMask: () -> Unit, onBudget: () -> Unit,
    onReserves: () -> Unit,
) {
    val position = home.position
    val action = stringResource(R.string.budget_options)
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button,
            onClick = onBudget)
            .semantics { contentDescription = action }
            .padding(top = 10.dp, bottom = 10.dp)) {
            Row(Modifier.padding(start = 7.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Available today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
            }
            BudgetAmount(if (masked) HIDDEN else money(position.available), Modifier.padding(top = 4.dp, bottom = 8.dp))
        }
        IconButton(onClick = onMask, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(painterResource(if (masked) R.drawable.ic_eye_off else R.drawable.ic_eye),
                if (masked) "Show amounts" else "Hide amounts", Modifier.size(21.dp), tint = LocalGastaColors.current.amount)
        }
    }
    if (!masked) {
        if (position.reserved > 0) {
            TextButton(onReserves, Modifier.padding(horizontal = 14.dp), contentPadding = PaddingValues(horizontal = 7.dp)) {
                Text(money(position.reserved) + " set aside")
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp))
            }
        } else if (position.cash == 0L) {
            val zeroOpening = home.recent.firstOrNull { it.entry.action is Start }
                ?.let { it.effect.changes[CASH] == null }
            val message = when {
                home.recent.size == 1 && zeroOpening == true -> "You started at ₱0. Add money anytime."
                home.recent.any { it.entry.action is Purchase &&
                    CASH in it.effect.changes } -> "You’ve used today’s budget."
                else -> "Add money or pay from an account."
            }
            Text(message, Modifier.padding(start = 21.dp, end = 14.dp, bottom = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun EmptyLog() {
    Column(Modifier.fillMaxWidth().padding(top = 31.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(if (LocalGastaColors.current.dark) R.drawable.art_wallet_dark
            else R.drawable.art_wallet_light), null, Modifier.arrival(Anchor.Illustration).size(141.dp, 99.dp), contentScale = ContentScale.Fit)
        Text("No transactions yet", Modifier.arrival(Anchor.Activity).padding(top = 14.dp), style = MaterialTheme.typography.titleMedium,
            fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Text("Tap the bird below to add an expense.", Modifier.arrival(Anchor.Activity).padding(top = 6.dp).widthIn(max = 282.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center)
    }
}
