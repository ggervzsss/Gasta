package com.ggervzsss.gasta.app.loans

import com.ggervzsss.gasta.app.design.displayDate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.home.ActivityRow
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

private enum class LoanSheet { Options, Payment, Schedule, Group, Gift, Loss }

@Composable
internal fun LoanDetail(
    scope: List<LoanHistory>, all: Collection<LoanHistory>, home: Dashboard, model: GastaModel, busy: Boolean,
    today: LocalDate, back: () -> Unit, receipt: (String) -> Unit, individual: (String) -> Unit, list: () -> Unit,
) {
    var panel by rememberSaveable { mutableStateOf<LoanSheet?>(null) }
    val close = { panel = null }
    val item = scope.first()
    val debt = item.debt
    val incoming = debt.direction == Direction.OwedToMe
    val multiple = scope.size > 1
    val due = scope.map { it.debt.due }.total()
    val total = scope.map { it.debt.principal }.total()
    val next = scope.mapNotNull { it.next }.minByOrNull { it.due.date }
    val matches = !multiple && debt.bundle == null && due > 0 &&
        all.any { it.id != item.id && it.compatibleWith(item) }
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
                LoanHero(if (multiple) "${scope.size} loans" else item.loanLabel(), due, total, incoming)
                if (multiple) {
                    Text("Individual loans", style = MaterialTheme.typography.titleMedium)
                } else if (due > 0) {
                    val timing = next?.due?.date?.dueLabel(today) ?: "No due date"
                    val note = next?.let { money(it.due.remaining) + " · ${it.number} of ${it.count}" } ?: "Set a date or installments"
                    Choice("Repayment schedule", "$timing · $note") { panel = LoanSheet.Schedule }
                }
                if (matches) Choice("Combine loans?", "Another loan has this name. Check the person first.") {
                    panel = LoanSheet.Group
                }
            }
            if (multiple) items(scope, key = { "loan/" + it.id }) { loan ->
                ActionRow(purposeArt(loan.description), loan.loanLabel(),
                    loan.next?.due?.date?.dueLabel(today) ?: if (loan.debt.due == 0L) "Settled" else "No due date",
                    money(loan.debt.due)) { individual(loan.id) }
            }
            item {
                HorizontalDivider(color = LocalGastaColors.current.hairline)
                Text("Activity", Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.titleMedium)
            }
            items(activity, key = { it.entry.id }) { row ->
                ActivityRow(row, home.position, false) { receipt(row.entry.id) }
                HorizontalDivider(color = LocalGastaColors.current.hairline)
            }
        }
        if (due > 0) {
            Primary(if (incoming) "Record money received" else "Record payment", !busy) { panel = LoanSheet.Payment }
            Spacer(Modifier.height(12.dp))
        }
    }
    when (panel) {
        LoanSheet.Payment -> Repayment(scope, home, model, busy,
            if (multiple) due else next?.due?.remaining ?: due, close) { close(); receipt(it) }
        LoanSheet.Options -> Panel("Loan options", close) {
            if (!multiple) Choice("Original receipt", item.origin.entry.day.displayDate()) { close(); receipt(debt.origin) }
            if (multiple || matches) Choice(if (multiple) "Separate loans" else "Combine loans") { panel = LoanSheet.Group }
            if (!multiple && due > 0) {
                Choice("Repayment schedule") { panel = LoanSheet.Schedule }
                if (incoming) {
                    Choice("Forgive as a gift") { panel = LoanSheet.Gift }
                    Choice("Write off as a loss") { panel = LoanSheet.Loss }
                }
            }
            if (multiple) Text("Open an individual loan to change its schedule or pay just that loan.")
        }
        LoanSheet.Schedule -> ScheduleForm(item, home, model, busy, close)
        LoanSheet.Group -> GroupLoans(item, all, home, model, busy, close, list)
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
            }
        }
        null -> Unit
    }
}

@Composable
private fun LoanHero(purpose: String, due: Long, total: Long, incoming: Boolean) {
    val colors = MaterialTheme.colorScheme
    val repaid = total - due
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Illustration(purposeArt(purpose), size = 58.dp)
        Text(if (due == 0L) "Settled" else if (incoming) "Owed to me" else "I owe",
            style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Text(money(due), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center, color = LocalGastaColors.current.amount)
        Text(purpose, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        AmountProgress(repaid, total)
        Text("${money(repaid)} settled of ${money(total)}", style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
