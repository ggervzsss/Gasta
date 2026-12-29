package com.ggervzsss.gasta.app.shared

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.accounts.AccountChoice
import com.ggervzsss.gasta.app.accounts.AccountPreview
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun DetailField(label: String, value: String, account: Account? = null, select: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    Surface(select, color = androidx.compose.ui.graphics.Color.Transparent) {
        Row(Modifier.fillMaxWidth().heightIn(min = GastaSize.touch).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (account != null) AccountPreview(account)
            Text(value, Modifier.widthIn(max = 176.dp), color, textAlign = TextAlign.End,
                style = MaterialTheme.typography.titleSmall)
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp), tint = color)
        }
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}

internal val Plan.selected get() = primary != null || portions.isNotEmpty()

internal fun Plan.payment(amount: Long, category: String?) =
    if (selected) runCatching { purchase(amount, category) }.getOrNull() else null

internal fun Plan.singleId() = if (portions.isEmpty()) primary else null

@Composable
internal fun PersonalPayment(
    position: Position, amount: Long, initial: Plan, only: String, close: () -> Unit,
    incoming: Boolean = false, link: (() -> Unit)? = null, change: (Plan) -> Unit,
) {
    var split by rememberSaveable { mutableStateOf(false) }
    if (split) {
        PlanPanel(position, amount, initial, { split = false }, balancesOnly = true, apply = change)
        return
    }
    Panel(if (incoming) "Received in" else "Payment", close) {
        Choice(only, "Leave balances and Analytics unchanged", !initial.selected,
            leading = { Illustration(if (only == "Group only") R.drawable.art_menu_groups else R.drawable.art_menu_money_notes) }) {
            change(Plan(null))
        }
        Text("Record in Gasta", style = MaterialTheme.typography.titleMedium)
        if (position.cashDay != null) Choice("Daily budget", money(position.available), initial.singleId() == CASH,
            leading = { Illustration(R.drawable.art_wallet) }) { change(Plan(CASH)) }
        position.orderedAccounts().filterValues { !it.archived }.forEach { (id, account) ->
            AccountChoice(account, money(account.balance), initial.singleId() == id) { change(Plan(id)) }
        }
        if (!incoming && amount > 0) Choice("Split payment", "Use multiple balances", initial.portions.isNotEmpty(),
            leading = { Illustration(R.drawable.art_stack) }) { split = true }
        if (link != null && amount > 0) Choice("Link existing", "Find " + money(amount) + " in History", onClick = link)
    }
}

@Composable
internal fun BalancePreview(position: Position, amounts: Map<String, Long>, incoming: Boolean = false) {
    for ((id, amount) in amounts) {
        val current = if (id == CASH) position.available else position.accounts[id]?.balance ?: continue
        val after = runCatching { Math.addExact(current, if (incoming) amount else -amount) }.getOrNull()
        Line(if (id == CASH) "Daily budget" else position.label(id), money(current) + " → " +
            (after?.let(::money) ?: "Check amount"))
    }
}
