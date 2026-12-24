package com.ggervzsss.gasta.app.accounts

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
import com.ggervzsss.gasta.app.activity.HIDDEN
import com.ggervzsss.gasta.app.settings.Feedback
import com.ggervzsss.gasta.app.settings.interactionFeedback
import com.ggervzsss.gasta.ledger.*

@Composable
fun AccountsScreen(
    home: Dashboard, model: GastaModel, back: () -> Unit,
    view: (String) -> Unit, transfer: (String) -> Unit, details: (String) -> Unit,
) {
    val p = home.position
    val order by model.accountOrder.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val ordered = remember(order, p.accounts) {
        (order.filter { it in p.accounts } + p.accounts.keys).distinct().sortedBy { p.accounts.getValue(it).archived }
    }
    val active = ordered.filter { !p.accounts.getValue(it).archived }
    val archived = ordered - active.toSet()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val current = selected?.takeIf { it in active } ?: active.firstOrNull()
    var simple by rememberSaveable { mutableStateOf(false) }
    var masked by rememberSaveable { mutableStateOf(false) }
    var arranging by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var moneyAction by rememberSaveable { mutableStateOf<AccountAction?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var holdings by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val gutter = Modifier.padding(horizontal = GastaSize.gutter)
    val total = remember(p.accounts) { p.accounts.values.map { it.balance }.total() }
    fun amount(cents: Long) = if (masked) HIDDEN else money(cents)
    Surface(Modifier.fillMaxSize(), color = colors.surface, contentColor = colors.onSurface) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(gutter) {
                Top("Accounts", back) {
                    if (active.isNotEmpty()) IconButton({ simple = !simple }) {
                        Icon(painterResource(if (simple) R.drawable.ic_cards else R.drawable.ic_list),
                            if (simple) "Card view" else "Simple view", tint = colors.primary)
                    }
                    IconButton({ creating = true }) {
                        Icon(painterResource(R.drawable.ic_plus), "New account", tint = colors.primary)
                    }
                }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 30.dp)) {
                if (ordered.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center) {
                        TextButton({ holdings = true }) { Text("Total in accounts", color = colors.onSurfaceVariant) }
                        if (!simple) Text(amount(total), style = MaterialTheme.typography.titleMedium)
                        IconButton({ masked = !masked }) {
                            Icon(painterResource(if (masked) R.drawable.ic_eye_off else R.drawable.ic_eye),
                                if (masked) "Show balances" else "Hide balances", Modifier.size(18.dp), tint = colors.primary)
                        }
                    }
                    if (simple) Text(amount(total), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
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
                        Box(gutter) { AccountRow(account, account.kind.display, amount(account.balance), id) { view(id) } }
                    }
                } else item {
                    val account = p.accounts.getValue(current)
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        key(active) { AccountDeck(active, p.accounts, current, { selected = it }, view) }
                        Column(gutter.clickable { view(current) }.padding(vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(account.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                            Text(amount(account.balance), textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = LocalGastaColors.current.amount)
                        }
                        AccountActions({ moneyAction = it }, { transfer(current) })
                        Column(gutter) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Recent activity", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                TextButton({ view(current) }) { Text("View all") }
                            }
                            RecentStatement(current, home, model, masked, details)
                        }
                    }
                }
                if (archived.isNotEmpty()) {
                    if (current != null) item {
                        TextButton({ showArchived = !showArchived }, gutter) {
                            Text(if (showArchived) "Hide archived accounts" else "Archived accounts (${archived.size})")
                        }
                    }
                    if (current == null || showArchived) items(archived, key = { it }) { id ->
                        val account = p.accounts.getValue(id)
                        Box(gutter) { AccountRow(account, "Archived", amount(account.balance), id) { view(id) } }
                    }
                }
            }
        }
    }
    if (creating) CreateAccountPanel(model, home, busy, { creating = false }) {
        selected = it
        creating = false
    }
    if (current != null) moneyAction?.let { AccountMovement(current, it, model, home) { moneyAction = null } }
    if (holdings) Panel("Total holdings", { holdings = false }, details = true) {
        Line("Accounts", amount(total))
        if (archived.isNotEmpty()) Text("Includes archived account balances.")
        Line("Daily cash", amount(p.cash))
        Line("Carry-over", amount(p.pending.values.total()))
        Line("Total holdings", amount(p.holdings))
    }
    if (arranging) Panel("Reorder accounts", { arranging = false }) {
        var ids by rememberSaveable(home.cursor.revision) { mutableStateOf<List<String>>(ordered) }
        val feedback = interactionFeedback(Feedback.Reorder)
        fun move(index: Int, direction: Int) {
            feedback()
            ids = ArrayList(ids).apply { add(index + direction, removeAt(index)) }
        }
        ids.forEachIndexed { index, id ->
            val a = p.accounts[id] ?: return@forEachIndexed
            fun canMove(direction: Int) = ids.getOrNull(index + direction)?.let { p.accounts[it]?.archived } == a.archived
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(a.name, Modifier.weight(1f))
                TextButton({ move(index,-1) }, enabled = canMove(-1)) { Text("Up") }
                TextButton({ move(index,1) }, enabled = canMove(1)) { Text("Down") }
            }
        }
        Primary("Save order", ids.toSet() == p.accounts.keys) {
            model.orderAccounts(ids.toList())
            arranging = false
        }
    }
}
