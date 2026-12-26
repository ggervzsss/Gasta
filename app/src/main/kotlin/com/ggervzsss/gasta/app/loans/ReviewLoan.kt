package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.presets.CategoryPicker

@Composable
internal fun ReviewLoan(
    position: Position, loan: Loan, initial: Installments?, purpose: String, busy: Boolean,
    back: () -> Unit, save: (Installments?) -> Unit,
) {
    val terms = requireNotNull(loan.terms)
    var editing by rememberSaveable { mutableStateOf(false) }
    var amounts by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var costs by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var locks by rememberSaveable { mutableStateOf(intArrayOf()) }
    val plan = initial?.copy(amounts = amounts?.toList() ?: initial.amounts,
        charges = costs?.toList() ?: initial.charges, locked = locks.toList())
    val rows = plan?.dates(loan.cents).orEmpty()
    Panel(if (rows.size > 1) "Review installments" else "Review loan", back) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Illustration(loan.kind.art, size = 64.dp)
            Column {
                Text(loan.person, style = MaterialTheme.typography.titleLarge)
                Text(purpose.ifBlank { loan.kind.label })
            }
        }
        LoanBreakdown(loan, position)
        if (rows.isNotEmpty()) {
            HorizontalDivider()
            Text("Payment schedule", style = MaterialTheme.typography.titleMedium)
            if (rows.size > 1) TextButton({ editing = true }) { Text("Adjust amounts") }
            val regular = rows.size > 2 && rows.dropLast(1).all { it.planned == rows.first().planned } &&
                plan?.charges.orEmpty().dropLast(1).distinct().size <= 1
            rows.forEachIndexed { index, row ->
                if (!regular || index == 0 || index == rows.lastIndex) {
                    val label = if (regular && index == 0)
                        "First ${rows.size - 1} · from ${row.date.format(fullDate)}" else row.date.format(fullDate)
                    Line(label, money(row.planned))
                    plan?.charges?.get(index)?.let { ChargeLine(row.planned, it) }
                }
            }
        }
        Primary("Save loan", !busy) { save(plan) }
    }
    if (editing && plan != null) {
        PlanEditor(rows, plan, { editing = false }) { values, charges, fixed ->
            amounts = values.toLongArray()
            costs = charges?.toLongArray()
            locks = fixed.toIntArray()
            editing = false
        }
    }
}

@Composable
internal fun LoanBreakdown(loan: Loan, position: Position) {
    val terms = loan.terms
    if (loan.kind == LoanType.Purchase) {
        Line("Category", position.catalog.category(terms?.category)?.name ?: "General")
        Line("Purchase price", money(loan.baseAmount))
        Line("Down payment", money(terms?.down ?: 0))
    } else if (loan.kind == LoanType.Cash) {
        Line(if (loan.direction == Direction.IOwe) "Amount borrowed" else "Amount lent", money(loan.baseAmount))
    }
    loan.account?.let { Line("Account", position.accounts[it]?.name ?: "Daily budget") }
    if (loan.kind != LoanType.Record && loan.direction == Direction.IOwe) {
        Line("Total interest", money(terms?.interest ?: 0))
        Line("Fees", money(terms?.fees ?: 0))
    }
    MoneyTotal(if (loan.direction == Direction.IOwe) "Total to repay" else "Total to collect", loan.cents)
    Text(when (loan.kind) {
        LoanType.Record -> "No opening deposit or withdrawal. Principal stays outside spending."
        LoanType.Purchase -> "The down payment and each installment count as you pay. Interest and fees appear separately."
        LoanType.Cash -> if (loan.direction == Direction.IOwe) "Only paid interest and fees count toward spending."
            else "Returned principal stays outside income."
    }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
