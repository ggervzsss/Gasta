package com.ggervzsss.gasta.app.design

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.accounts.AccountChoice
import com.ggervzsss.gasta.app.accounts.AccountPreview
import com.ggervzsss.gasta.ledger.CASH
import com.ggervzsss.gasta.ledger.Position
import com.ggervzsss.gasta.ledger.money

/** One closed field, with a scrollable choice sheet even for a long list of accounts. */
@Composable
internal fun BalanceField(
    label: String,
    position: Position,
    selected: String?,
    onSelect: (String?) -> Unit,
    includeCash: Boolean = false,
    nullOption: String? = null,
    except: String? = null,
    create: (() -> Unit)? = null,
    several: (() -> Unit)? = null,
    reverse: (() -> Unit)? = null,
) {
    var choosing by remember { mutableStateOf(false) }
    val account = position.accounts[selected]?.takeUnless { it.archived }
    val summary = when {
        selected == null -> nullOption ?: "Choose an account"
        selected == CASH && includeCash && position.cashDay != null -> "Daily cash · ${money(position.available)}"
        account != null -> account.name + " · " + money(account.balance)
        else -> "Account unavailable"
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            if (reverse != null) IconButton(reverse) {
                Icon(painterResource(R.drawable.ic_transfer), "Reverse direction",
                    Modifier.size(GastaSize.toolbarIcon).rotate(90f), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Surface({ choosing = true }, Modifier.fillMaxWidth().semantics {
            contentDescription = label
            stateDescription = summary
        }, shape = MaterialTheme.shapes.medium,
            color = LocalGastaColors.current.field, contentColor = MaterialTheme.colorScheme.onSurface,
            border = androidx.compose.foundation.BorderStroke(1.dp, LocalGastaColors.current.fieldEdge)) {
            Row(Modifier.heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (account != null) {
                    AccountPreview(account)
                    Spacer(Modifier.width(10.dp))
                }
                Text(summary, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(GastaSize.inlineIcon).rotate(90f))
            }
        }
    }
    if (choosing) Panel(label, { choosing = false }) {
        val finish = sheetFinish()
        fun select(id: String?) { finish { onSelect(id); choosing = false } }
        if (nullOption != null) Choice(nullOption, selected = selected == null) { select(null) }
        if (several != null) Choice("Use several accounts") { finish { choosing = false; several() } }
        BalancePicker(position, selected, { select(it) }, includeCash, except)
        if (create != null) TextButton({ finish { choosing = false; create() } }) { Text("New account") }
    }
}

@Composable
fun BalancePicker(position: Position, selected: String?, change: (String) -> Unit, includeCash: Boolean = true, except: String? = null) {
    if (includeCash && position.cashDay != null && except != CASH)
        Choice("Daily cash", money(position.available) + " available", selected == CASH) { change(CASH) }
    position.orderedAccounts().filter { !it.value.archived && it.key != except }.forEach { (id, a) ->
        AccountChoice(a, money(a.balance), selected == id) { change(id) }
    }
}
