package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.ActivityRow
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

private enum class LoanSheet { Options, Offset, Payment, Schedule, Group, Separate, Remove, Move, Edit, Gift, Loss }

@Composable
internal fun LoanDetail(
    scope: List<LoanHistory>, all: Collection<LoanHistory>, home: Dashboard, model: GastaModel, busy: Boolean,
    today: LocalDate, back: () -> Unit, receipt: (String) -> Unit, individual: (String) -> Unit, showGroup: (String?) -> Unit,
) {
    var panel by rememberSaveable { mutableStateOf<LoanSheet?>(null) }
    val close = { panel = null }
    val item = scope.first()
    val debt = item.debt
    val incoming = debt.direction == Direction.OwedToMe
    val multiple = scope.size > 1
    var expanded by rememberSaveable(debt.bundle) { mutableStateOf(false) }
    var tab by rememberSaveable(item.id, multiple) { mutableIntStateOf(0) }
    val due = scope.outstanding()
    val total = scope.map { it.debt.principal }.total()
    val next = scope.mapNotNull { it.next }.minByOrNull { it.due.date }
    val opposite = remember(scope, all) {
        all.filter { it.debt.due > 0 && debt.canOffset(it.debt) }
    }
    val matches = !multiple && debt.bundle == null && due > 0 && all.any { it.availableFor(item) }
    val canMove = !multiple && due > 0 && all.any { it.isDestinationFor(item) }
    val groupName = home.position.loanGroupNames[debt.bundle]
    val saved: (String?) -> Unit = { close(); showGroup(it) }
    val activity = remember(scope) {
        scope.flatMap { loan -> loan.activity.filterNot { it.entry.action is LoanDates } + loan.origin }
            .distinctBy { it.entry.id }.sortedWith(compareByDescending<Posted> { it.entry.at }.thenByDescending { it.sequence })
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        Top(debt.person, back) {
            IconButton({ panel = LoanSheet.Options }) { Icon(painterResource(R.drawable.ic_more), "Loan options") }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
            item {
                LoanHero(scope, scope.groupCaption(groupName), due, total, incoming)
                if (!multiple) UnderlinedTabs(listOf("Overview", "Installments", "Activity"), tab) { tab = it }
                if (tab == 0 && due > 0 && opposite.isNotEmpty()) {
                    val amount = minOf(due, opposite.outstanding())
                    ActionRow(R.drawable.art_offset, "Offset ${money(amount)}", "You both owe each other money.") {
                        panel = LoanSheet.Offset
                    }
                }
                if (multiple) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f).heightIn(min = GastaSize.touch)
                                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                                .clickable(role = Role.Button) { expanded = !expanded },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Individual loans", Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.titleMedium)
                            Icon(painterResource(R.drawable.ic_chevron), null,
                                Modifier.size(GastaSize.inlineIcon).rotate(if (expanded) -90f else 90f),
                                tint = MaterialTheme.colorScheme.primary)
                        }
                        TextButton({ panel = LoanSheet.Group }) { Text("Manage") }
                    }
                } else if (due > 0 && tab == 0) {
                    val timing = next?.due?.date?.dueLabel(today) ?: "No due date"
                    val note = next?.let { money(it.due.remaining) + " · ${it.number} of ${it.count}" } ?: "Set a date or installments"
                    ActionRow(R.drawable.art_receipt, "Repayment schedule", "$timing · $note") {
                        panel = LoanSheet.Schedule
                    }
                }
                if (tab == 0 && matches) Choice("Create loan group", "Group open loans for the same person.") {
                    panel = LoanSheet.Group
                }
                if (tab == 0 && canMove && debt.bundle == null) Choice("Add to group", "Choose an existing loan group.") {
                    panel = LoanSheet.Move
                }
            }
            if (multiple && expanded) items(scope, key = { "loan/" + it.id }) { loan ->
                LoanMember(loan, today) { individual(loan.id) }
            }
            if (!multiple && tab == 0) item {
                LoanOverview(scope.first(), home.position) { panel = LoanSheet.Edit }
            }
            if (!multiple && tab == 1) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val rows = scope.first().schedule
                        Text(if (rows.isEmpty()) "No schedule" else "${rows.count { it.paid }} of ${rows.size} paid",
                            Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        if (due > 0L) TextButton({ panel = LoanSheet.Schedule }) {
                            Text(if (rows.isEmpty()) "Set dates" else "Edit plan")
                        }
                    }
                }
                items(scope.first().schedule, key = { "due/" + it.number }) { row ->
                    DueRow(scope.first(), row, receipt)
                }
            }
            if (multiple || tab == 2) {
                if (multiple) item {
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                    Text("Activity", Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.titleMedium)
                }
                items(activity, key = { it.entry.id }) { row ->
                    ActivityRow(row, home.position) { receipt(row.entry.id) }
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                }
            }
        }
        if (due > 0) {
            Primary(if (incoming) "Record money received" else "Record payment", !busy) { panel = LoanSheet.Payment }
            Spacer(Modifier.height(12.dp))
        }
    }
    when (panel) {
        LoanSheet.Offset -> OffsetSheet(scope, opposite, home, model, busy, close, receipt)
        LoanSheet.Payment -> repaymentStep(scope, home, model, busy,
            if (multiple) due else next?.due?.remaining ?: due, close) { close(); receipt(it) }.Show(close)
        LoanSheet.Options -> Panel("Loan options", close) {
            if (!multiple) Choice("Original receipt", item.origin.entry.day.displayDate()) { close(); receipt(debt.origin) }
            Choice(if (multiple) "Edit group" else "Edit loan") { panel = LoanSheet.Edit }
            if (multiple || matches) Choice(if (multiple) "Manage loans" else "Create loan group") { panel = LoanSheet.Group }
            if (multiple) Choice("Ungroup all") { panel = LoanSheet.Separate }
            if (canMove) Choice(if (debt.bundle == null) "Add to group" else "Move to another group") { panel = LoanSheet.Move }
            if (!multiple && debt.bundle != null) Choice("Remove from group") { panel = LoanSheet.Remove }
            if (!multiple && due > 0) {
                Choice("Repayment schedule") { panel = LoanSheet.Schedule }
                if (incoming) {
                    Choice("Forgive as a gift") { panel = LoanSheet.Gift }
                    Choice("Write off as a loss") { panel = LoanSheet.Loss }
                }
            }
            if (multiple) Text("Open an individual loan to edit its details, change its schedule or pay it separately.")
        }
        LoanSheet.Schedule -> ScheduleForm(item, home, model, busy, close)
        LoanSheet.Edit -> EditLoan(scope, home, model, busy, close)
        LoanSheet.Group -> GroupLoans(scope, all, home, model, busy, close, saved)
        LoanSheet.Separate, LoanSheet.Remove, LoanSheet.Move -> LoanMembership(item, all,
            panel == LoanSheet.Move, panel == LoanSheet.Separate, home, model, busy, close, saved)
        LoanSheet.Gift, LoanSheet.Loss -> {
            val gift = panel == LoanSheet.Gift
            Panel(if (gift) "Forgive as a gift?" else "Write off as a loss?", close) {
                Line(debt.person, money(due))
                Text(if (gift) "Count the outstanding principal as spending on Gifts. No cash moves."
                    else "Record a loss outside personal spending. No cash moves.")
                Primary("Close loan", !busy && due > 0) {
                    val row = model.entry(CloseDebt(item.id, due, gift))
                    model.submit(home.command(add = listOf(row))) { close(); receipt(row.id) }
                }
                TextButton(close) { Text("Cancel") }
            }
        }
        null -> Unit
    }
}

@Composable
private fun LoanMember(loan: LoanHistory, today: LocalDate, open: () -> Unit) {
    val debt = loan.debt
    val timing = if (debt.due == 0L) "Settled" else loan.next?.due?.date?.dueLabel(today) ?: "No due date"
    Surface(
        open, Modifier.fillMaxWidth().padding(bottom = 10.dp), shape = MaterialTheme.shapes.medium,
        color = LocalGastaColors.current.field, contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, LocalGastaColors.current.hairline),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Illustration(loan.art, size = 38.dp)
                Text(loan.loanLabel(), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(GastaSize.inlineIcon),
                    tint = MaterialTheme.colorScheme.primary)
            }
            Text("${money(debt.due)} left of ${money(debt.principal)}", style = MaterialTheme.typography.bodyMedium,
                color = LocalGastaColors.current.amount)
            AmountProgress(debt.principal - debt.due, debt.principal)
            Text("${loan.subtitle} · ${loan.origin.entry.day.displayDate()} · $timing", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
