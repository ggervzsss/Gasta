package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.ActivityRow
import com.ggervzsss.gasta.app.activity.PendingRead
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.CancellationException
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal enum class AccountAction(val label: String, val kind: FlowKind) {
    Deposit("Deposit", FlowKind.Deposit), Withdraw("Withdraw", FlowKind.Withdrawal)
}

@Composable
internal fun AccountActions(action: (AccountAction) -> Unit, transfer: () -> Unit, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically) {
        @Composable fun tool(label: String, icon: Int, click: () -> Unit) {
            TextButton(click, Modifier.weight(1f), enabled = enabled, contentPadding = PaddingValues(horizontal = 2.dp)) {
                Icon(painterResource(icon), null, Modifier.size(GastaSize.inlineIcon))
                Spacer(Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelLarge)
            }
        }
        tool(AccountAction.Deposit.label, R.drawable.ic_plus) { action(AccountAction.Deposit) }
        tool(AccountAction.Withdraw.label, R.drawable.ic_minus) { action(AccountAction.Withdraw) }
        tool("Transfer", R.drawable.ic_transfer, transfer)
    }
}

@Composable
internal fun RecentStatement(
    ids: List<String>, id: String, home: Dashboard, model: GastaModel, details: (String) -> Unit,
) {
    val index = ids.indexOf(id)
    val neighbors = setOf(id, ids[(index + 1) % ids.size], ids[(index + ids.lastIndex) % ids.size])
    var height by remember { mutableIntStateOf(0) }
    // Keyed reads follow the card from neighbor to center. Leaving this three-card
    // window cancels unfinished work. A bounded cache survives a trip Home.
    for (candidate in neighbors) key(candidate, home.cursor.generation, home.cursor.revision, home.today) {
        var rows by remember { mutableStateOf(model.statements.cached(home, candidate)) }
        var failed by remember { mutableStateOf(false) }
        var retry by remember { mutableIntStateOf(0) }
        if (rows == null) LaunchedEffect(retry) {
            try {
                rows = model.statements.read(home, candidate)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed = true
            }
        }
        if (candidate == id) {
            val data = rows
            when {
                failed -> TextButton({ failed = false; retry++ }) { Text("Couldn’t refresh · Try again") }
                data == null -> Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) {
                    height.toDp().coerceAtLeast(2.dp)
                })) { PendingRead() }
                else -> Column(Modifier.onSizeChanged { height = it.height }) {
                    data.forEach { row ->
                        ActivityRow(row, home.position, account = id) { details(row.entry.id) }
                        HorizontalDivider(color = LocalGastaColors.current.hairline)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AccountMovement(id: String, action: AccountAction, model: GastaModel, home: Dashboard,
    initiallyHeld: Boolean = false, initialId: String? = null, mark: Boolean = false, close: () -> Unit,
) {
    val account = home.position.accounts[id] ?: return
    val busy by model.busy.collectAsStateWithLifecycle()
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val incoming = action == AccountAction.Deposit
    val p = home.position
    var held by rememberSaveable { mutableStateOf(initiallyHeld) }
    var owner by rememberSaveable { mutableStateOf("") }
    var purpose by rememberSaveable { mutableStateOf("") }
    var fund by rememberSaveable { mutableStateOf(initialId) }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    var choose by rememberSaveable { mutableStateOf(false) }
    val existing = p.funds.filterValues { !it.completed }
    val cents = amount.cents() ?: 0
    val after = runCatching { Math.addExact(account.balance, if (mark) 0L else if (incoming) cents else -cents) }.getOrNull()
    val history = formHistory(model, home, HistoryKind.Adjustment)
    val hints = remember(history, id, action) { history?.movements(id, null, action.kind) }
    Panel(if (mark) "Mark as held" else action.label, close, action = {
        if (incoming) FundTime(model, at) { at = it }
    }) {
        ProtectSheetChanges(amount.isNotEmpty() || note.isNotEmpty() || owner.isNotEmpty() || purpose.isNotEmpty() ||
            at != null || fund != initialId || held != initiallyHeld)
        Line(account.name, money(account.balance))
        if (incoming && !mark && initialId == null) OptionStrip(listOf("My money", "Held funds"), if (held) 1 else 0) {
            held = it == 1
        }
        val maximum = if (incoming && !mark) Long.MAX_VALUE - account.balance else p.spendable(id)
        val valid = cents in 1..maximum && after != null
        val problem = if (valid || amount.isBlank()) null else "Check the amount and available balance."
        if (held) {
            Input("Amount (₱)", amount, { amount = it }, true)
            if (mark) Text("This money is already in the account. No deposit will be added.")
            if (existing.isNotEmpty()) {
                Choice("Fund", existing[fund]?.let { it.title + " · " + it.owner } ?: "New fund") { choose = true }
                if (choose) Panel("Choose fund", { choose = false }) {
                    val finish = sheetFinish()
                    Choice("New fund", selected = fund == null) { finish { fund = null; choose = false } }
                    existing.forEach { (key, value) ->
                        Choice(value.title, value.owner, key == fund) { finish { fund = key; choose = false } }
                    }
                }
            }
            if (fund == null) {
                Input("From", owner, { owner = it })
                Input("Purpose (optional)", purpose, { purpose = it })
            }
            Line("Your money", money(p.spendable(id) - if (mark && valid) cents else 0L))
            Line("Held funds", money(p.held(id) + if (valid) cents else 0L))
            if (!valid && amount.isNotBlank()) Text(problem.orEmpty())
        } else {
            if (p.held(id) > 0) Line("Your money", money(p.spendable(id)))
            MovementAmount(hints, amount, maximum, problem, "Amount (₱)") { amount = it }
            MovementNote(hints, amount, note) { note = it }
        }
        MoneyTotal("Balance after", after.takeIf { valid })
        val authorized = !held || if (fund == null) owner.isNotBlank() else fund in existing
        Primary(if (mark) "Mark as held" else if (held) "Record deposit" else action.label,
            !busy && valid && authorized && !account.archived) {
            val change = if (held) FundEntry(id, if (mark) FundKind.Mark else FundKind.Deposit, cents, fund,
                if (fund == null) owner.trim() else "", if (fund == null) purpose.trim() else "")
                else External(id, cents, action.kind)
            val entry = model.entry(change, if (held) "" else note.trim(), at ?: model.clock.millis())
            model.submit(home.command(add = listOf(entry)), close)
        }
    }
}
