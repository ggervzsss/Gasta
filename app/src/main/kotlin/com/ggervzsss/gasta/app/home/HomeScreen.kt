package com.ggervzsss.gasta.app.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.TextLayoutResult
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.Primary
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.launch.Anchor
import com.ggervzsss.gasta.app.launch.arrival
import com.ggervzsss.gasta.app.launch.flightInProgress
import com.ggervzsss.gasta.ledger.Dashboard
import com.ggervzsss.gasta.ledger.CASH
import com.ggervzsss.gasta.ledger.Start
import com.ggervzsss.gasta.ledger.Purchase
import com.ggervzsss.gasta.ledger.money
import com.ggervzsss.gasta.ledger.total
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    home: Dashboard,
    masked: Boolean,
    onMask: () -> Unit,
    onSettings: () -> Unit,
    onSetup: () -> Unit,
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
    onRestore: () -> Unit = onSettings,
    onLog: () -> Unit = onHistory,
    onReserves: () -> Unit = onBudget,
    menuOpen: Boolean = false,
    unobscured: Boolean = true,
    onDismissMenu: () -> Unit = {},
    onDestination: (NavKey) -> Unit = {},
) {
    val gesture = remember { MenuGesture() }
    val list = rememberLazyListState()
    val headerVisible by remember(list) {
        derivedStateOf { list.firstVisibleItemIndex == 0 }
    }
    val motion = rememberHomeMotion(unobscured && !menuOpen && !flightInProgress && headerVisible, masked)
    val position = home.position
    val hasAccount = position.accounts.values.any { !it.archived }
    val details = LocalGastaColors.current
    Surface(modifier.fillMaxSize()) {
        Box(Modifier.systemBarsPadding().displayCutoutPadding(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 640.dp).fillMaxSize()
                    .then(if (menuOpen) Modifier.clearAndSetSemantics {} else Modifier),
                state = list,
                contentPadding = PaddingValues(start = GastaSize.gutter, end = GastaSize.gutter,
                    top = 0.dp, bottom = 118.dp),
            ) {
                item(key = "header") { HomeHeader(onSettings, motion) }
                item(key = "budget") {
                    BudgetCard(Modifier.arrival(Anchor.Card)) {
                        if (home.active || position.pending.isNotEmpty()) {
                            DailyBalance(home, masked, onMask, onBudget, onReserves, onRollover)
                            if (home.active) {
                                BudgetActions(onAdd, onDecrease, onTransfer, canDecrease = position.available > 0,
                                    canTransfer = position.available > 0 || hasAccount)
                            } else {
                                TextButton(onRollover, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                                    Text("Review leftover")
                                    Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp))
                                }
                            }
                        } else StartDay(home.today, onSetup)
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
                    EmptyLog(!hasAccount && home.cursor.revision == 0L, onRestore)
                }
                itemsIndexed(home.recent, key = { _, row -> "tx-" + row.entry.id }) { i, row ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 51.dp, end = 4.dp), color = details.hairline)
                    Box(Modifier.arrival(Anchor.Activity)) { ActivityRow(row, position, masked) { onReceipt(row.entry.id) } }
                }
            }
            AppMenu(menuOpen, gesture, onDismissMenu, onDestination)
            HomeControls(
                onAccounts, onEntry, if (menuOpen) onDismissMenu else onMenu,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = GastaSize.dockInset).arrival(Anchor.Dock),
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
            HeaderBird(Modifier.arrival(Anchor.Mascot), motion, (maxWidth - 48.dp).coerceIn(0.dp, 96.dp))
        }
        IconButton(onClick = onSettings, modifier = Modifier.arrival(Anchor.Settings)) {
            Icon(painterResource(R.drawable.ic_settings), "Settings", Modifier.size(GastaSize.toolbarIcon))
        }
    }
}

private val shortDate = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)

@Composable
private fun StartDay(day: String, onSetup: () -> Unit) {
    Column(Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
        Text(LocalDate.parse(day).format(shortDate), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Start today’s budget", Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.headlineMedium)
        Text("Choose how much you want to spend today.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        Primary("Set budget", click = onSetup)
    }
}

@Composable
private fun DailyBalance(
    home: Dashboard, masked: Boolean, onMask: () -> Unit, onBudget: () -> Unit,
    onReserves: () -> Unit, onRollover: () -> Unit,
) {
    val position = home.position
    val amount = if (home.active) position.available else position.pending.values.total()
    val yesterday = LocalDate.parse(home.today).minusDays(1).toString()
    val label = when {
        home.active -> "Available today"
        position.pending.keys.singleOrNull() == yesterday -> "Left from yesterday"
        else -> "Earlier budgets"
    }
    val action = if (home.active) stringResource(R.string.budget_options) else "Review leftover"
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button,
            onClick = if (home.active) onBudget else onRollover)
            .semantics { contentDescription = action }
            .padding(top = 10.dp, bottom = 10.dp)) {
            Row(Modifier.padding(start = 7.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
            }
            BudgetAmount(if (masked) HIDDEN else money(amount), Modifier.padding(top = 4.dp, bottom = 8.dp))
        }
        IconButton(onClick = onMask, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(painterResource(if (masked) R.drawable.ic_eye_off else R.drawable.ic_eye),
                if (masked) "Show amounts" else "Hide amounts", Modifier.size(21.dp), tint = LocalGastaColors.current.amount)
        }
    }
    if (home.active && !masked) {
        if (position.reserved > 0) {
            TextButton(onReserves, contentPadding = PaddingValues(horizontal = 7.dp)) {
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
            Text(message, Modifier.padding(start = 7.dp, bottom = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun EmptyLog(allowRestore: Boolean, onRestore: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 31.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(if (LocalGastaColors.current.dark) R.drawable.art_wallet_dark
            else R.drawable.art_wallet_light), null, Modifier.arrival(Anchor.Illustration).size(141.dp, 99.dp), contentScale = ContentScale.Fit)
        Text("No transactions yet", Modifier.arrival(Anchor.Activity).padding(top = 14.dp), style = MaterialTheme.typography.titleMedium,
            fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Text("Tap the bird below to add an expense.", Modifier.arrival(Anchor.Activity).padding(top = 6.dp).widthIn(max = 282.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center)
        if (allowRestore) TextButton(onClick = onRestore, modifier = Modifier.arrival(Anchor.Activity).padding(top = 14.dp)) {
            Icon(painterResource(R.drawable.ic_restore), null, Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text("Restore from backup")
        }
    }
}
