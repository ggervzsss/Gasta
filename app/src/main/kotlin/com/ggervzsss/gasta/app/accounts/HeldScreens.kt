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
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.ActivityRow
import com.ggervzsss.gasta.app.activity.readSnapshot
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Ownership(position: Position, id: String, open: () -> Unit) {
    if (position.held(id) > 0) {
        HorizontalDivider(color = LocalGastaColors.current.hairline)
        FundPair("Your money", position.spendable(id), "Held funds", position.held(id), open)
        HorizontalDivider(color = LocalGastaColors.current.hairline)
    }
}

@Composable
private fun FundPair(left: String, first: Long, right: String, second: Long, click: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        listOf(left to first, right to second).forEachIndexed { index, (label, amount) ->
            if (index == 1) VerticalDivider(Modifier.padding(vertical = 6.dp), color = LocalGastaColors.current.hairline)
            val link = index == 1 && click != null
            Column(Modifier.weight(1f).then(if (link) Modifier.clickable(onClick = click) else Modifier)
                .heightIn(min = GastaSize.touch).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (link) Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Text(money(amount), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun HeldScreen(
    account: String, id: String?, model: GastaModel, home: Dashboard, busy: Boolean,
    back: () -> Unit, open: (String) -> Unit, receipt: (String) -> Unit, use: (HeldShare) -> Unit,
) {
    val p = home.position
    val bank = p.accounts[account]
    val fund = p.funds[id]
    if (bank == null || id != null && fund == null) {
        Page("Held funds", back) { Text("This fund is no longer available.") }
        return
    }
    var operation by rememberSaveable { mutableStateOf<FundKind?>(null) }
    var completed by rememberSaveable { mutableStateOf(false) }
    val local = p.funds.filterValues { account in it.balances }
    val keys = if (id == null) local.keys else setOf(id)
    val snapshot = readSnapshot<List<Posted>>(home, account to id) {
        withContext(Dispatchers.Default) {
            model.store.relatedActivity(keys).filter {
                it.entry.fundId() in keys && (id != null || account in it.effect.changes)
            }.sortedWith(compareByDescending<Posted> { it.entry.at }.thenByDescending { it.sequence })
        }
    }
    val balance = fund?.at(account) ?: p.held(account)
    val parent = fund == null
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
            Top(fund?.title ?: "Held funds", back) {
                if (fund == null) {
                    IconButton({ operation = FundKind.Deposit }, enabled = !busy) {
                        Icon(painterResource(R.drawable.ic_plus), "Add held funds", tint = MaterialTheme.colorScheme.primary)
                    }
                } else if (!fund.completed) {
                    val options = buildList {
                        if (balance > 0) {
                            add(SheetOption("Transfer funds") { operation = FundKind.Transfer })
                            add(SheetOption("Return funds") { operation = FundKind.Return })
                            add(SheetOption("Make mine") { operation = FundKind.Keep })
                        }
                        add(SheetOption("Edit details") { operation = FundKind.Mark })
                        if (fund.remaining == 0L) add(SheetOption("Complete fund") { operation = FundKind.Complete })
                    }
                    SheetOptions("Fund options", !busy, *options.toTypedArray())
                }
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Illustration(if (parent) R.drawable.art_shield else R.drawable.art_home, size = 64.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(fund?.owner ?: bank.name, style = MaterialTheme.typography.titleMedium)
                        if (fund != null) Text(bank.name, style = MaterialTheme.typography.bodySmall)
                        Text(money(balance), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold,
                            color = LocalGastaColors.current.amount, textAlign = TextAlign.Center)
                        Text(if (parent) "Total held" else "Remaining here", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (fund == null) {
                    item { OptionStrip(listOf("Active", "Completed"), if (completed) 1 else 0) { completed = it == 1 } }
                    val matches = local.filterValues { it.completed == completed }.keys.toList()
                    if (matches.isEmpty()) item {
                        Text(if (completed) "No completed funds" else "No funds held here",
                            Modifier.padding(vertical = 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(matches, key = { "fund-$it" }) { key ->
                        val f = local.getValue(key)
                        ActionRow(R.drawable.art_home, f.title, f.owner.takeUnless { it == f.title }.orEmpty(),
                            if (completed) money(f.received) + " received" else money(f.at(account))) { open(key) }
                        HorizontalDivider(color = LocalGastaColors.current.hairline)
                    }
                } else item {
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                    FundPair("Received", fund.received, "Used", fund.used)
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                    if (fund.returned > 0) Line("Returned", money(fund.returned))
                    if (fund.kept > 0) Line("Made mine", money(fund.kept))
                    if (fund.balances.size > 1) {
                        Line("Across accounts", money(fund.remaining))
                        fund.balances.forEach { (key, value) -> Line(p.label(key), money(value)) }
                    }
                    Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (fund.completed) Primary("Reopen fund", !busy) { operation = FundKind.Reopen }
                        else {
                            Box(Modifier.weight(1f)) {
                                Primary("Use funds", balance > 0 && !busy) { use(HeldShare(requireNotNull(id), account, 0)) }
                            }
                            OutlinedButton({ operation = FundKind.Deposit }, Modifier.weight(1f).heightIn(min = 52.dp),
                                shape = MaterialTheme.shapes.medium) { Text("Add funds") }
                        }
                    }
                }
                if (!parent || !completed) {
                    item {
                        Text(if (parent) "Recent activity" else "Activity", Modifier.padding(vertical = 12.dp),
                            style = MaterialTheme.typography.titleMedium)
                        snapshot.Status()
                    }
                    val list = snapshot.value.orEmpty()
                    items(if (parent) list.take(4) else list, key = { it.entry.id }) { row ->
                        ActivityRow(row, p, fundActivity = true) { receipt(row.entry.id) }
                        HorizontalDivider(color = LocalGastaColors.current.hairline)
                    }
                }
                if (parent) item {
                    OutlinedButton({ operation = FundKind.Mark }, Modifier.padding(top = 18.dp).fillMaxWidth()
                        .heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium) { Text("Mark existing money as held") }
                }
            }
        }
    }
    val close = { operation = null }
    when (val kind = operation) {
        FundKind.Deposit -> AccountMovement(account, AccountAction.Deposit, model, home, true, id, close = close)
        FundKind.Mark -> if (id == null) AccountMovement(account, AccountAction.Deposit, model, home, true, mark = true, close = close)
            else EditFund(id, model, home, busy, close)
        null -> Unit
        else -> FundActionPanel(account, requireNotNull(id), kind, model, home, busy, close)
    }
}
