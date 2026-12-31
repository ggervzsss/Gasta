package com.ggervzsss.gasta.app.payments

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.loans.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

internal val monthLabel = DateTimeFormatter.ofPattern("MMMM uuuu")
private val weekday = DateTimeFormatter.ofPattern("EEE")

internal enum class Filter(val title: String, vararg val types: PaymentKind) {
    All("All payments", *PaymentKind.entries.toTypedArray()),
    Bills("Bills", PaymentKind.Once, PaymentKind.Monthly),
    Loans("Loan payments", PaymentKind.Loan),
    Once("One-time bills", PaymentKind.Once),
    Monthly("Recurring bills", PaymentKind.Monthly),
}

internal fun PaymentItem.art(position: Position, loan: LoanHistory? = null): Int {
    if (kind == PaymentKind.Loan) {
        // The widget has the outstanding debt without the full loan history.
        val debt = position.debts[id]
        return debt?.terms?.type?.art ?: debt?.purpose?.let { catalogArt[purposeIcon(it)] }
            ?: loan?.art ?: R.drawable.art_menu_loans
    }
    val category = position.bills[id]?.category
    return catalogArt[position.catalog.category(category)?.icon] ?: billArt(name)
}

internal fun PaymentItem.label() = when (kind) {
    PaymentKind.Loan -> installment?.takeIf { it.count > 1 }?.let {
        "Loan · ${it.number} of ${it.count}"
    } ?: "Loan repayment"
    PaymentKind.Once -> "One-time bill"
    PaymentKind.Monthly -> "Monthly bill"
}

@Composable
internal fun MonthBar(month: YearMonth, current: YearMonth, change: (YearMonth) -> Unit) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val shortMonth = remember(locale) { DateTimeFormatter.ofPattern("MMM", locale) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = GastaSize.touch).clickable { choosing = true },
            verticalAlignment = Alignment.CenterVertically) {
            Text(month.format(monthLabel), Modifier.weight(1f, false), style = MaterialTheme.typography.titleMedium)
            Icon(painterResource(R.drawable.ic_chevron), "Choose month", Modifier.size(GastaSize.inlineIcon).rotate(90f),
                tint = MaterialTheme.colorScheme.primary)
        }
        if (current != month) TextButton({ change(current) }) { Text("This month") }
        IconButton({ change(month.minusMonths(1)) }, enabled = month > YearMonth.of(1, 1)) {
            Icon(painterResource(R.drawable.ic_chevron), "Previous month", Modifier.size(GastaSize.inlineIcon).rotate(180f))
        }
        IconButton({ change(month.plusMonths(1)) }, enabled = month < YearMonth.of(9999, 12)) {
            Icon(painterResource(R.drawable.ic_chevron), "Next month", Modifier.size(GastaSize.inlineIcon))
        }
    }
    if (choosing) Panel("Choose month", { choosing = false }) {
        val finish = sheetFinish()
        var year by rememberSaveable { mutableIntStateOf(month.year) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ year-- }, enabled = year > 1) {
                Icon(painterResource(R.drawable.ic_chevron), "Previous year", Modifier.rotate(180f))
            }
            Text(year.toString(), Modifier.weight(1f), textAlign = TextAlign.Center)
            IconButton({ year++ }, enabled = year < 9999) {
                Icon(painterResource(R.drawable.ic_chevron), "Next year")
            }
        }
        for (row in 0..3) Row {
            for (n in 1..3) {
                val value = YearMonth.of(year, row * 3 + n)
                TextButton({ finish { change(value); choosing = false } }, Modifier.weight(1f)) {
                    Text(value.format(shortMonth))
                }
            }
        }
    }
}

@Composable
private fun PaymentLegend(left: String, right: String) {
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    if (scale > 1.25f || left.length + right.length > 40) {
        Line(left, right)
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(left, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text(right, Modifier.weight(1.4f), style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.End, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun MonthSummary(month: PaymentMonth, show: () -> Unit) {
    Surface(show, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Left to pay", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall)
                Icon(painterResource(R.drawable.ic_chevron), "View breakdown",
                    Modifier.size(GastaSize.inlineIcon), tint = MaterialTheme.colorScheme.primary)
            }
            if (month.pending > 0) Text("${month.pending} amount" + (if (month.pending > 1) "s" else "") + " pending",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Text(money(month.remaining), style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold, color = LocalGastaColors.current.amount)
            AmountProgress(month.applied, month.knownTotal)
            PaymentLegend(money(month.applied) + " paid", money(month.knownTotal) + " known total")
        }
    }
}

@Composable
internal fun PaymentHeading(label: String, filter: Filter? = null, choose: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(vertical = 9.dp), style = MaterialTheme.typography.titleMedium,
            color = when (label) {
                "Overdue" -> LocalGastaColors.current.debit
                "Today" -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            })
        if (filter != null) TextButton(choose, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Icon(painterResource(R.drawable.ic_filter), null, Modifier.size(GastaSize.inlineIcon))
            Spacer(Modifier.width(5.dp))
            Text(if (filter == Filter.All) "Filter" else filter.title)
        }
    }
}

internal fun LazyListScope.scheduleRows(
    items: List<PaymentItem>, today: LocalDate, loans: Map<String, LoanHistory>,
    position: Position, select: (PaymentItem) -> Unit,
) {
    items(items, key = { it.key }) { payment ->
        PaymentRow(payment, today, payment.art(position, loans[payment.id])) { select(payment) }
        HorizontalDivider(color = LocalGastaColors.current.hairline)
    }
}

@Composable
private fun PaymentRow(item: PaymentItem, today: LocalDate, art: Int, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dateColor = when {
        item.paid || item.date == today -> colors.primary
        item.date < today -> LocalGastaColors.current.debit
        else -> colors.onSurfaceVariant
    }
    Surface(select, Modifier.fillMaxWidth(), color = colors.surface) {
        Row(Modifier.heightIn(min = 76.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Column(Modifier.widthIn(min = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (item.paid) Icon(painterResource(R.drawable.ic_check), "Paid", tint = colors.primary)
                else {
                    Text(item.date.format(weekday), style = MaterialTheme.typography.labelSmall, color = dateColor)
                    Text(item.date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, color = dateColor)
                }
            }
            Illustration(art, size = 34.dp)
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall)
                Text(item.label(), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Column(Modifier.widthIn(max = 122.dp), horizontalAlignment = Alignment.End) {
                val amount = if (item.paid) item.applied else item.remaining
                Text(amount?.let(::money) ?: "Set amount", style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.End, color = if (amount == null) colors.primary else colors.onSurface)
                val hint = when {
                    item.paid -> item.paidOn?.let { "Paid " + it.format(shortDate) }
                    item.applied > 0 -> "Partly paid"
                    item.date == today.plusDays(1) -> "Tomorrow"
                    else -> null
                }
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
