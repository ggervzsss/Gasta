package com.ggervzsss.gasta.app.accounts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.ledger.*

@Composable
fun AccountsScreen(
    home: Dashboard, model: GastaModel, back: () -> Unit,
    view: (String) -> Unit, transfer: (String) -> Unit, details: (String) -> Unit, held: (String) -> Unit = {},
) {
    val p = home.position
    val busy by model.busy.collectAsStateWithLifecycle()
    val ordered = p.orderedAccounts().keys.toList()
    val active = ordered.filter { !p.accounts.getValue(it).archived }
    val archived = ordered - active.toSet()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val current = selected?.takeIf { it in active } ?: active.firstOrNull()
    var simple by rememberSaveable { mutableStateOf(false) }
    val modeAlpha = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    fun changeView() {
        // Only one account deck should ever supply the statement's shared element.
        scope.launch {
            modeAlpha.animateTo(0f, tween(GastaMotion.Fade / 2))
            simple = !simple
            modeAlpha.animateTo(1f, tween(GastaMotion.Fade / 2))
        }
    }
    var arranging by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var movementAccount by rememberSaveable { mutableStateOf<String?>(null) }
    var moneyAction by rememberSaveable { mutableStateOf<AccountAction?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var holdings by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val gutter = Modifier.padding(horizontal = GastaSize.gutter)
    val total = remember(p.accounts) { p.accounts.values.map { it.balance }.total() }
    Surface(Modifier.fillMaxSize(), color = colors.surface, contentColor = colors.onSurface) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(gutter) {
                Top("Accounts", back) {
                    if (active.isNotEmpty()) IconButton(::changeView) {
                        Icon(painterResource(if (simple) R.drawable.ic_cards else R.drawable.ic_list),
                            if (simple) "Card view" else "Simple view", tint = colors.primary)
                    }
                    IconButton({ creating = true }, Modifier.guide(Tour.Wallet)) {
                        Icon(painterResource(R.drawable.ic_plus), "New account", tint = colors.primary)
                    }
                }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f).graphicsLayer { alpha = modeAlpha.value }, contentPadding = PaddingValues(bottom = 30.dp)) {
                if (ordered.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center) {
                        TextButton({ holdings = true }) { Text("Total in accounts", color = colors.onSurfaceVariant) }
                        if (!simple) Text(money(total), style = MaterialTheme.typography.titleMedium)
                    }
                    if (simple) Text(money(total), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = LocalGastaColors.current.amount)
                    Spacer(Modifier.height(10.dp))
                }
                if (current == null) item {
                    StatusMessage(R.drawable.art_wallet,
                        if (archived.isEmpty()) "Your first account" else "All accounts archived",
                        if (archived.isEmpty()) "Keep track of the cash, bank accounts and e-wallets you use."
                        else "Open an archived statement below to restore an account.") {
                        Primary("Create account") { creating = true }
                    }
                } else if (simple) {
                    item {
                        Row(gutter.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("All accounts", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (active.size > 1) TextButton({ arranging = true }) { Text("Reorder") }
                        }
                    }
                    items(active, key = { it }) { id ->
                        val account = p.accounts.getValue(id)
                        Box(gutter) { AccountRow(account, if (p.held(id) == 0L) account.kind.display else money(p.held(id)) + " held", money(account.balance), id) { view(id) } }
                    }
                } else item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        key(active) {
                            AccountDeck(active, p.accounts, current, { selected = it }, view) { visible ->
                                val account = p.accounts.getValue(visible)
                                Column(gutter.clickable { view(visible) }.padding(vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(account.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                                    Text(money(account.balance), textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = LocalGastaColors.current.amount)
                                }
                                Column(gutter) { Ownership(p, visible) { held(visible) } }
                                AccountActions({ movementAccount = visible; moneyAction = it }, { transfer(visible) })
                                Column(gutter) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Recent activity", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                        TextButton({ view(visible) }) { Text("View all") }
                                    }
                                    RecentStatement(active, visible, home, model, details)
                                }
                            }
                        }
                    }
                }
                if (archived.isNotEmpty() && (simple || current == null)) {
                    if (current != null) item {
                        TextButton({ showArchived = !showArchived }, gutter) {
                            Text(if (showArchived) "Hide archived accounts" else "Archived accounts (${archived.size})")
                        }
                    }
                    if (current == null || showArchived) items(archived, key = { it }) { id ->
                        val account = p.accounts.getValue(id)
                        Box(gutter) { AccountRow(account, "Archived", money(account.balance), id) { view(id) } }
                    }
                }
            }
        }
    }
    if (creating) CreateAccountPanel(model, home, busy, { creating = false }) {
        selected = it
        creating = false
    }
    movementAccount?.takeIf { it in active }?.let { id ->
        moneyAction?.let { AccountMovement(id, it, model, home) { moneyAction = null } }
    }
    if (holdings) Panel("Total holdings", { holdings = false }, details = true) {
        Line("Accounts", money(total))
        if (archived.isNotEmpty()) Text("Includes archived account balances.")
        Line("Daily cash", money(p.cash))
        Line("Carry-over", money(p.pending.values.total()))
        if (p.personalHoldings != p.holdings) Line("Held for others", money(p.personalHoldings - p.holdings))
        Line("Total holdings", money(p.personalHoldings))
    }
    if (arranging) ReorderAccounts(ordered, p.accounts, { arranging = false }) {
        model.orderAccounts(it)
        arranging = false
    }
}
