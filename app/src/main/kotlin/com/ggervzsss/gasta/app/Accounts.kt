package com.ggervzsss.gasta.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.ggervzsss.gasta.app.home.ActivityRow
import java.time.LocalDate
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun CreateAccountPanel(
    model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit,
    created: (String) -> Unit = { dismiss() },
) {
    var name by rememberSaveable { mutableStateOf("") }
    var opening by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(AccountType.Wallet) }
    Panel("New account", dismiss) {
        Input("Account name", name, { name = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountType.entries.forEach { item -> FilterChip(kind == item, { kind = item }, { Text(item.name) }) }
        }
        Input("Opening balance (₱)", opening, { opening = it }, true)
        val cents = if (opening.isBlank()) 0L else opening.cents()
        Primary("Create account", !busy && name.isNotBlank() && cents != null) {
            val account = model.entry(OpenAccount(name.trim(), cents!!, kind))
            model.submit(home.command(add = listOf(account))) { created(account.id) }
        }
    }
}

@Composable
fun AccountsScreen(home: Dashboard, model: GastaModel, back: () -> Unit, create: () -> Unit, view: (String) -> Unit) {
    val p = home.position
    val order by model.accountOrder.collectAsStateWithLifecycle()
    val ordered = remember(order, p.accounts) {
        (order.filter { it in p.accounts } + p.accounts.keys).distinct().sortedBy { p.accounts.getValue(it).archived }
    }
    var arranging by rememberSaveable { mutableStateOf(false) }
    Page("Accounts", back, { TextButton(create) { Text("New") } }) {
        Line("Total holdings", money(p.holdings))
        if (home.active) Line("Daily cash", money(p.cash))
        if (p.pending.isNotEmpty()) Line("Unassigned", money(p.pending.values.total()))
        if (p.accounts.isEmpty()) {
            Text("Add a wallet, bank or cash balance to start tracking money outside today’s budget.")
            Primary("Create account", click = create)
        }
        if (ordered.size > 1) TextButton({ arranging = true }) { Text("Reorder accounts") }
        ordered.forEach { id ->
            val a = p.accounts.getValue(id)
            Choice(a.name, (if (a.archived) "Archived" else a.kind.name) + " · " + money(a.balance)) { view(id) }
        }
    }
    if (arranging) Panel("Reorder accounts", { arranging = false }) {
        var ids by rememberSaveable(home.cursor.revision) { mutableStateOf<List<String>>(ordered) }
        fun move(index: Int, direction: Int) {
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

@Composable
fun StatementScreen(id: String, home: Dashboard, model: GastaModel, back: () -> Unit, transfer: () -> Unit, details: (String) -> Unit) {
    val account = home.position.accounts[id] ?: return
    var dialog by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable(account.name) { mutableStateOf(account.name) }
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var count by remember(home.cursor.revision, id) { mutableIntStateOf(50) }
    val period = Period("0001-01-01", home.today, id)
    var rows by remember(home.cursor.revision, id) { mutableStateOf<List<Posted>>(emptyList()) }
    var more by remember(home.cursor.revision, id) { mutableStateOf(false) }
    LedgerRead(home.cursor.revision, count, id) {
        val next = model.store.read(period, 51, rows.size)
        rows = rows + next.take(50)
        more = next.size > 50
    }
    val running = remember(rows, account) {
        rows.runningFold(account.balance) { sum, row -> Math.subtractExact(sum, row.effect.changes[id] ?: 0L) }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
        Top(account.name, back) { TextButton({ dialog = "Account settings" }) { Text("Edit") } }
        Text(money(account.balance), style = MaterialTheme.typography.headlineLarge)
        if (!account.archived) Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
            TextButton({ dialog = "Deposit" }) { Text("Deposit") }
            TextButton({ dialog = "Withdraw" }) { Text("Withdraw") }
            TextButton(transfer) { Text("Transfer") }
        }
        if (!account.archived) {
            val plan = account.interest
            TextButton({ dialog = "Interest" }) {
                Text(when {
                    plan == null -> "Set up interest estimates"
                    !plan.enabled -> "Interest paused"
                    else -> "Review interest"
                })
            }
        }
        LazyColumn {
            items(rows.size, key = { rows[it].entry.id }) { index ->
                val row = rows[index]
                ActivityRow(row, home.position, false, account = id) { details(row.entry.id) }
                Line(row.entry.day, "Balance " + money(running[index]))
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
            }
            if (rows.size == count && more) item { TextButton({ count += 50 }) { Text("Earlier activity") } }
        }
    }
    if (dialog == "Interest") {
        InterestPanel(id, account, home, model) { dialog = "" }
    } else if (dialog.isNotEmpty()) Panel(dialog, { dialog = "" }) {
        fun apply(a: Action) {
            model.submit(home.command(add = listOf(model.entry(a, note)))) { dialog = ""; amount = ""; note = "" }
        }
        if (dialog == "Delete unused account") {
            Text("Remove this unused account from your ledger? If another record references it, Gasta will keep it.")
            Primary("Remove unused account",account.balance == 0L) {
                model.launchChecked {
                    val cmd = home.command(remove = listOf(id), reason = "Remove unused account")
                    model.store.preview(cmd)
                    model.submit(cmd,back)
                }
            }
        } else if (dialog == "Account settings") {
            Input("Name", name, { name = it })
            Primary("Save name", name.isNotBlank() && name != account.name) { apply(UpdateAccount(id, name.trim(), account.archived)) }
            if (account.balance == 0L && rows.size == 1 && rows.first().entry.id == id)
                TextButton({ dialog = "Delete unused account" }) { Text("Remove unused account") }
            Choice(if (account.archived) "Restore account" else "Archive account", "Keep the balance and history") {
                apply(UpdateAccount(id, account.name, !account.archived))
            }
        } else {
            Input("Amount (₱)", amount, { amount = it }, true)
            Input("Note", note, { note = it })
            val cents = amount.cents() ?: 0
            val incoming = dialog == "Deposit"
            val after = runCatching { Math.addExact(account.balance, if (incoming) cents else -cents) }.getOrNull()
            if (after != null) Line("Balance after", money(after))
            Primary(dialog, cents > 0 && after != null && after >= 0) {
                apply(External(id, cents, if (incoming) FlowKind.Deposit else FlowKind.Withdrawal))
            }
        }
    }
}

@Composable
fun TransferScreen(home: Dashboard, model: GastaModel, page: Funds, busy: Boolean, back: () -> Unit) {
    val pos = home.position
    var from by rememberSaveable { mutableStateOf(page.from) }
    var to by rememberSaveable { mutableStateOf(page.to) }
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var split by rememberSaveable { mutableStateOf(false) }
    var outside by rememberSaveable { mutableStateOf(false) }
    val returning = page.to == CASH && page.from != null
    var actualTime by rememberSaveable { mutableStateOf<Long?>(null) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    if (showTime) com.ggervzsss.gasta.app.entry.TimePanel(actualTime ?: model.clock.millis(),model.clock.millis(),{ showTime = false }, title = "Transfer time") {
        actualTime = it
        showTime = false
    }
    val portions = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    var confirmSetup by rememberSaveable { mutableStateOf(false) }
    var setupSave by rememberSaveable { mutableStateOf("") }
    var savings by rememberSaveable { mutableStateOf<String?>(null) }
    Page(if (returning) "Record return transfer" else "Move funds", back) {
        if (returning) {
            Text("Only record money you actually moved back. This keeps the budget active and preserves the original transfer.")
            Choice("Confirm the transfer time",actualTime?.let {
                java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
                    .format(java.time.format.DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm a"))
            } ?: "Choose a time in today's budget day") { showTime = true }
            if (actualTime != null && budgetDay(java.time.Instant.ofEpochMilli(actualTime!!)).toString() != home.today)
                Text("Choose a time in today's budget day.")
        }
        Text("From", style = MaterialTheme.typography.titleMedium)
        if (returning) Line(pos.label(requireNotNull(page.from)),money(pos.balance(requireNotNull(page.from))))
        else if (!split) BalancePicker(pos, from, { from = it; if (it == CASH) outside = false }, except = to)
        if (!returning && pos.accounts.size > 1 && page.from != CASH) {
            TextButton({ split = !split; outside = false; if (split && to != CASH) to = null }) { Text(if (split) "Use one account" else "Use several accounts") }
        }
        if (split) pos.accounts.filter { !it.value.archived && it.key != to }.forEach { (id, a) ->
            Input(a.name + " · " + money(a.balance), portions[id].orEmpty(), { portions[id] = it }, true)
        }
        Text("To", style = MaterialTheme.typography.titleMedium)
        if (page.to == null) {
            if (!home.active) Choice("Start budget", selected = to == CASH) { to = CASH; outside = false }
            BalancePicker(pos, to, {
                to = it
                outside = false
                portions.remove(it)
            }, except = if (split) null else from)
            if (from != null && from != CASH && !split) Choice("Outside Gasta", "Money leaves tracked balances without recording an expense", outside) {
                outside = true
                to = null
            }
        } else Text(pos.label(page.to))
        if (page.from == null && page.to == null && !split && !outside) TextButton({ val old = from; from = to; to = old }) { Text("Reverse direction") }
        if (!split) Input("Amount (₱)", amount, { amount = it }, true)
        Input("Note", note, { note = it })
        val sources = if (split) portions.filterValues { it.isNotBlank() }.mapValues { it.value.cents() ?: 0L }
            else from?.let { mapOf(it to (amount.cents() ?: 0L)) }.orEmpty()
        val total = runCatching { sources.values.total() }.getOrNull()
        val dest = to
        sources.forEach { (id, debit) -> Line(pos.label(id) + " after", money(pos.balance(id) - debit)) }
        if (outside && !split && from != CASH) {
            val source = from
            val debit = amount.cents() ?: 0L
            Primary("Record outgoing transfer", !busy && source != null && debit in 1..pos.balance(source)) {
                val entry = model.entry(External(requireNotNull(source),debit,FlowKind.OutsideTransfer),note)
                model.submit(home.command(add = listOf(entry)),back)
            }
            return@Page
        }
        val starting = dest == CASH && !home.active
        val leftover = pos.pending.values.total()
        if (starting && leftover > 0) {
            Line("Leftover", money(leftover))
            Input("Save (₱), enter 0 to carry all", setupSave, { setupSave = it; confirmSetup = false }, true)
            if ((setupSave.cents() ?: 0) > 0) BalancePicker(pos, savings, { savings = it; confirmSetup = false }, false)
            val save = setupSave.cents()
            if (save != null && save <= leftover)
                Choice("Carry " + money(leftover - save) + " to today", selected = confirmSetup) { confirmSetup = !confirmSetup }
        }
        val confirmed = !returning || (home.active && actualTime?.let { budgetDay(java.time.Instant.ofEpochMilli(it)).toString() } == home.today)
        val ready = confirmed && sources.isNotEmpty() && sources.all { it.value in 1..pos.balance(it.key) } && dest != null && dest !in sources && total != null &&
            (!starting || leftover == 0L || (confirmSetup && (setupSave.cents() ?: -1L) in 0..leftover &&
                (setupSave.cents() == 0L || pos.accounts[savings]?.archived == false)))
        val after = if (dest != null && total != null) runCatching {
            listOf(if (dest == CASH) pos.cash else pos.balance(dest), total, if (starting) leftover - (setupSave.cents() ?: 0) else 0L).total()
        }.getOrNull() else null
        if (after != null) {
            Line(pos.label(dest!!) + " after", money(after))
            if (dest == CASH && pos.reserved > 0) Line("Available after", money(after - pos.reserved))
        }
        Primary(if (starting) "Start budget" else "Record transfer", ready && !busy && after != null) {
            val cmd = if (starting) home.setup(model.clock.instant(), ZoneId.systemDefault(), 0, sources, savings, setupSave.cents() ?: 0,note)
                else home.command(add = listOf(model.entry(Move(sources, dest!!), note,actualTime ?: model.clock.millis())))
            model.submit(cmd, back)
        }
    }
}
