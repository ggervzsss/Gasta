package com.ggervzsss.gasta.app.reminders

import com.ggervzsss.gasta.ledger.Position
import java.time.LocalDate

data class AlertRoute(val page: String, val id: String? = null, val generation: String? = null, val widget: Boolean = false) {
    /** Resolve from live records. No person, bill name or balance needs to travel in the intent. */
    internal fun resolve(position: Position, activeGeneration: String): AlertResult {
        if (generation != null && generation != activeGeneration) return AlertResult.Missing
        val tag = id ?: return AlertResult.Overview
        if (page == "Bills" && tag.startsWith("bill-")) {
            val cycle = tag.removePrefix("bill-")
            val paid = position.bills.values.asSequence().flatMap { it.paid }.find { it.cycle == cycle }
            if (paid != null) return AlertResult.Paid(paid.receipt)
            val active = position.bills.values.find { it.cycle == cycle && it.active }
            return if (active != null) AlertResult.Bill(active.cycle) else AlertResult.Missing
        }
        if (page == "Loans" && tag.startsWith("loan-")) {
            val date = runCatching { LocalDate.parse(tag.takeLast(10)) }.getOrNull() ?: return AlertResult.Missing
            val loan = position.debts.entries.find { (key, _) -> tag == "loan-$key-$date" }
                ?: return AlertResult.Missing
            val debt = loan.value
            val due = debt.plan?.dates(debt.due)?.find { it.date == date }
            if (debt.due > 0 && due == null) return AlertResult.Missing
            return AlertResult.Loan(loan.key, debt.due == 0L || due?.remaining == 0L)
        }
        return AlertResult.Overview
    }
}

internal sealed interface AlertResult {
    data object Overview : AlertResult
    data object Missing : AlertResult
    data class Paid(val receipt: String) : AlertResult
    data class Bill(val cycle: String) : AlertResult
    data class Loan(val id: String, val paid: Boolean) : AlertResult
}
