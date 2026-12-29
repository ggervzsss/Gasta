package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal fun LoanHistory.availableFor(other: LoanHistory) =
    id != other.id && debt.bundle == null && debt.due > 0 && debt.sameBorrowingAs(other.debt)

internal fun LoanHistory.isDestinationFor(item: LoanHistory) =
    debt.bundle != null && debt.bundle != item.debt.bundle && debt.sameBorrowingAs(item.debt)

internal fun List<LoanHistory>.groupCaption(name: String?) =
    if (size > 1) listOfNotNull(name, "$size loans").joinToString(" · ") else first().loanLabel()

internal fun List<LoanHistory>.outstanding() = map { it.debt.due }.total()
internal fun LoanHistory.groupLabel() = loanLabel() + " · " + origin.entry.day.displayDate()

@Composable
internal fun GroupLoans(
    scope: List<LoanHistory>, all: Collection<LoanHistory>, home: Dashboard, model: GastaModel,
    busy: Boolean, close: () -> Unit, saved: (String?) -> Unit,
) {
    val current = scope.first()
    val group = current.debt.bundle
    val creating = group == null
    val members = scope.mapTo(mutableSetOf()) { it.id }
    val candidates = all.filter { it.availableFor(current) }
    val toggled = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    val selected = all.filter { if (it.id in members) it.id !in toggled else it.id in toggled && it.availableFor(current) }
    val leaving = scope.filter { it.id in toggled }
    var title by rememberSaveable { mutableStateOf(home.position.loanGroupNames[group].orEmpty()) }
    var review by rememberSaveable { mutableStateOf(false) }
    val revision by rememberSaveable { mutableLongStateOf(home.cursor.revision) }
    val dissolve = !creating && selected.size < 2
    val ready = if (dissolve) selected.all { it.id in members } else selected.size >= 2 && toggled.isNotEmpty()
    val heading = when {
        review && dissolve -> "Ungroup all loans?"
        review -> "Review loan group"
        creating -> "Create loan group"
        else -> "Manage loans"
    }
    val back = { review = false }
    GastaSheet(heading, close, stepBack = back.takeIf { review }) {
        ProtectSheetChanges(!review && (title != home.position.loanGroupNames[group].orEmpty() || toggled.isNotEmpty()))
        if (revision != home.cursor.revision) {
            Text("Loans changed. Reopen this sheet to review the new balances.")
            return@GastaSheet
        }
        if (review) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (dissolve) {
                    Text("A group needs at least two loans. All loans will appear separately.")
                    scope.forEach { Line(it.groupLabel(), money(it.debt.due)) }
                } else {
                    Text("Check that all loans are for ${current.debt.person}. Future payments go to the oldest open loan first.")
                    title.trim().takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                    selected.forEachIndexed { index, item ->
                        Line("${index + 1}. ${item.groupLabel()}", if (item.debt.due == 0L) "Settled" else money(item.debt.due))
                    }
                    if (leaving.isNotEmpty()) Text("Leaving the group", style = MaterialTheme.typography.titleMedium)
                    leaving.forEach { Line(it.groupLabel(), money(it.debt.due)) }
                }
                Text("Each loan keeps its payments and schedule.")
            }
            if (!dissolve) MoneyTotal("Outstanding", selected.outstanding())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(back, enabled = !busy) { Text("Back") }
                Box(Modifier.weight(1f)) {
                    Primary(if (dissolve) "Ungroup all" else if (creating) "Create group" else "Save changes", ready && !busy) {
                        val action = home.position.loanGroupChange(group, selected.map { it.id }, title)
                        model.submit(home.command(add = listOf(model.entry(action)))) {
                            saved(if (dissolve || creating) null else selected.first().id)
                        }
                    }
                }
            }
        } else {
            fun toggle(item: LoanHistory) {
                if (toggled.remove(item.id) == null) toggled[item.id] = item.id
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                item {
                    if (creating) {
                        GastaField("Group name (optional)", title, { title = it })
                        Line(current.groupLabel(), money(current.debt.due))
                    } else Text(title.ifBlank { "In this group" }, style = MaterialTheme.typography.titleSmall)
                }
                if (!creating) items(scope, key = { it.id }) { loan ->
                    MemberChoice(loan, loan.id !in toggled) { toggle(loan) }
                }
                if (candidates.isNotEmpty()) {
                    item { Text("Available for ${current.debt.person}", Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.titleSmall) }
                    items(candidates, key = { it.id }) { loan ->
                        MemberChoice(loan, loan.id in toggled) { toggle(loan) }
                    }
                } else item { Text("No other open loans match this person and direction.") }
            }
            if (dissolve && ready) Text("With fewer than two loans, the group will close.")
            else {
                if (dissolve) Text("Select at least two loans to keep a group.")
                MoneyTotal("Outstanding", selected.outstanding())
            }
            Primary("Review changes", ready && !busy) { review = true }
        }
    }
}

@Composable
private fun MemberChoice(item: LoanHistory, checked: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Checkbox,
        onValueChange = { toggle() }).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null)
        Column(Modifier.weight(1f)) {
            Text(item.groupLabel(), style = MaterialTheme.typography.titleSmall)
            val amount = if (item.debt.due == 0L) "Settled" else money(item.debt.due) + " left"
            Text("$amount · #${item.origin.sequence}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
