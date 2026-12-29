package com.ggervzsss.gasta.app.loans

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun LoanMembership(
    item: LoanHistory, all: Collection<LoanHistory>, chooseDestination: Boolean, ungroup: Boolean,
    home: Dashboard, model: GastaModel, busy: Boolean, close: () -> Unit, saved: (String?) -> Unit,
) {
    val revision by rememberSaveable { mutableLongStateOf(home.cursor.revision) }
    val source = item.debt.bundle
    val members = all.filter { source != null && it.debt.bundle == source }
    val remaining = members.filter { it.id != item.id }
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    val action = when {
        ungroup -> "Ungroup all"
        !chooseDestination -> "Remove from group"
        source == null -> "Add to group"
        else -> "Move to another group"
    }
    Panel(action, close) {
        ProtectSheetChanges(target != null)
        if (revision != home.cursor.revision) {
            Text("Loans changed. Reopen this sheet to review the new balances.")
            return@Panel
        }
        if (ungroup) {
            Text("All loans in this group will appear separately.")
            members.forEach { Line(it.groupLabel(), money(it.debt.due)) }
        } else {
            Line(item.groupLabel(), money(item.debt.due))
            if (source != null) {
                if (remaining.size < 2) Text("This leaves one loan. The group will close and the other loan will appear separately.")
                else Line("Left in group · ${remaining.size} loans", money(remaining.outstanding()))
            }
            if (chooseDestination) {
                Text("Choose a group for ${item.debt.person}", style = MaterialTheme.typography.titleSmall)
                val groups = all.filter { it.isDestinationFor(item) }.groupBy { requireNotNull(it.debt.bundle) }
                groups.forEach { (id, loans) ->
                    val title = home.position.loanGroupNames[id] ?: "Group #${loans.first().origin.sequence}"
                    val detail = loans.joinToString(limit = 3) { it.loanLabel() }
                    Choice(title, "${money(loans.outstanding())} · $detail", target == id) { target = id }
                }
                groups[target]?.let { loans ->
                    MoneyTotal("New outstanding", (loans + item).outstanding())
                    Text("Future payments go to the oldest open loan first.")
                }
            } else Text("This loan will appear separately.")
        }
        Text("Each loan keeps its payments and schedule.")
        Primary(if (chooseDestination) "Confirm group" else action, !busy && (!chooseDestination || target != null)) {
            val updates = if (ungroup) listOf(home.position.loanGroupChange(source, emptyList()))
                else home.position.moveLoan(item.id, target)
            val at = model.clock.millis()
            model.submit(home.command(add = updates.map { model.entry(it, at = at) })) {
                saved(when {
                    ungroup -> null
                    target != null -> item.id
                    remaining.size >= 2 -> remaining.first().id
                    else -> null
                })
            }
        }
        if (!chooseDestination) TextButton(close) { Text("Cancel") }
    }
}
