package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal val LoanHistory.type get() = (origin.entry.action as? Loan)?.kind
internal val LoanHistory.art get() = type?.art ?: purposeArt(loanLabel())
internal val LoanHistory.subtitle get() = type?.label ?: if (debt.direction == Direction.IOwe)
    "Borrowed share" else "Your advance"

@Composable
internal fun LoanHero(scope: List<LoanHistory>, purpose: String, due: Long, total: Long, incoming: Boolean) {
    val repaid = total - due
    val first = scope.first()
    val plan = first.debt.plan
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)
        .clip(MaterialTheme.shapes.extraLarge)
        .glassPanel(LocalGastaColors.current.dark, GastaSize.cardRadius).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (due == 0L) "Settled" else if (incoming) "Owed to me" else "Left to repay",
                    style = MaterialTheme.typography.labelLarge)
                Text(money(due), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold,
                    color = LocalGastaColors.current.amount)
                if (scope.size > 1 || first.description.isNotBlank()) {
                    Text(purpose, style = MaterialTheme.typography.titleSmall)
                }
                if (scope.size == 1) {
                    val timing = if (plan == null || plan.count <= 1) "" else
                        " · ${plan.count} " + if (plan.weekly) "weeks" else "months"
                    Text(first.subtitle + timing, style = MaterialTheme.typography.bodySmall)
                }
            }
            Illustration(if (scope.size > 1) R.drawable.art_menu_groups else first.art, size = 78.dp)
        }
        AmountProgress(repaid, total)
        Text("${money(repaid)} settled of ${money(total)}", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun DueRow(item: LoanHistory, row: ScheduledPayment, receipt: (String) -> Unit) {
    val next = row == item.next
    var open by rememberSaveable(row.loan, row.number) { mutableStateOf(next) }
    val due = row.due
    val cost = item.debt.plan?.charges?.get(row.number - 1) ?: 0L
    val status = when {
        row.paid -> "Paid " + row.allocations.lastOrNull()?.date?.format(shortDate).orEmpty()
        due.remaining < due.planned -> "Partial · ${money(due.remaining)} left"
        next -> "Next payment"
        else -> "Upcoming"
    }
    val colors = MaterialTheme.colorScheme
    Surface({ open = !open }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = if (open) LocalGastaColors.current.field else colors.surface) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = androidx.compose.foundation.shape.CircleShape,
                    color = if (next) colors.primary else colors.secondaryContainer) {
                    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                        Text(if (row.paid) "✓" else row.number.toString(), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(due.date.format(fullDate), style = MaterialTheme.typography.titleSmall)
                    Text(status, style = MaterialTheme.typography.bodySmall, color = if (next) colors.primary else colors.onSurfaceVariant)
                }
                Text(money(due.planned), style = MaterialTheme.typography.titleSmall)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp).rotate(if (open) -90f else 90f))
            }
            if (open) {
                HorizontalDivider()
                Line("Principal", money(due.planned - cost))
                if (cost > 0L) Line("Interest & fees", money(cost))
                if (item.debt.direction == Direction.IOwe) {
                    Line("Spending when fully paid", money(if (item.type == LoanType.Purchase) due.planned else cost))
                }
                row.allocations.forEach { part ->
                    Choice(part.date.format(fullDate), money(part.amount)) { receipt(part.receipt) }
                }
            }
        }
    }
}

@Composable
internal fun LoanOverview(item: LoanHistory, position: Position, edit: () -> Unit) {
    val loan = item.origin.entry.action as? Loan ?: return
    Column(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Loan breakdown", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(edit) { Text("Edit") }
        }
        if (loan.kind == LoanType.Record) {
            Line("Recorded", item.origin.entry.day.displayDate())
            Line("Due date", item.next?.due?.date?.format(fullDate) ?: "None")
            Text("No opening deposit or withdrawal. Principal stays outside spending.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else LoanBreakdown(loan, position)
        val charges = item.debt.chargesPaid
        if (charges > 0L) Line("Interest & fees paid", money(charges))
        if (loan.kind == LoanType.Purchase) Line("Purchase spending so far",
            money(loan.baseAmount - (item.debt.due - item.debt.chargesLeft)))
    }
}
