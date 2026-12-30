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
import com.ggervzsss.gasta.app.activity.LedgerRead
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
internal fun RecentStatement(id: String, home: Dashboard, model: GastaModel, details: (String) -> Unit) {
    var rows by remember(id, home.cursor.revision) { mutableStateOf<List<Posted>?>(null) }
    LedgerRead(id, home.cursor.revision, home.today) {
        rows = model.store.read(Period("0001-01-01", home.today, id), 4)
    }
    val data = rows
    if (data == null) LoadingStatus("Loading activity")
    else data.forEach { row ->
        ActivityRow(row, home.position, account = id) { details(row.entry.id) }
        HorizontalDivider(color = LocalGastaColors.current.hairline)
    }
}

@Composable
internal fun AccountMovement(id: String, action: AccountAction, model: GastaModel, home: Dashboard, close: () -> Unit) {
    val account = home.position.accounts[id] ?: return
    val busy by model.busy.collectAsStateWithLifecycle()
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val incoming = action == AccountAction.Deposit
    val cents = amount.cents() ?: 0
    val after = runCatching { Math.addExact(account.balance, if (incoming) cents else -cents) }.getOrNull()
    val history = formHistory(model, home, HistoryKind.Adjustment)
    val hints = remember(history, id, action) { history?.movements(id, null, action.kind) }
    Panel(action.label, close) {
        ProtectSheetChanges(amount.isNotEmpty() || note.isNotEmpty())
        Line(account.name, money(account.balance))
        val valid = amount.cents() != null && after != null && after >= 0 && cents > 0
        val maximum = if (incoming) Long.MAX_VALUE - account.balance else account.balance
        val problem = if (valid || amount.isBlank()) null else "Check the amount and available balance."
        MovementAmount(hints, amount, maximum, problem, "Amount (₱)") { amount = it }
        MovementNote(hints, amount, note) { note = it }
        MoneyTotal("Balance after", after.takeIf { valid })
        Primary(action.label, !busy && valid && !account.archived) {
            val change = External(id, cents, action.kind)
            model.submit(home.command(add = listOf(model.entry(change, note.trim()))), close)
        }
    }
}
