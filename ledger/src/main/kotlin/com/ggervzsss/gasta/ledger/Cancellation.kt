package com.ggervzsss.gasta.ledger

/** Select the complete cash side of the budget and name the dependencies
 * that require a separate decision. The store still replays the full history. */
data class BudgetCancellation(
    val affected: List<Posted>,
    val independent: List<Posted>,
    val blockers: List<Posted>,
    val command: Command?,
)

fun Dashboard.cancellation(rows: List<Posted>): BudgetCancellation {
    val daily = rows.filter { it.entry.day == today }
    val affected = budgetEntries(daily, today)
    require(active && affected.any { it.entry.action is Start }) { "This budget is no longer active." }
    val ids = affected.mapTo(linkedSetOf()) { it.entry.id }
    val newDebts = position.debts.filterValues { it.origin in ids }.keys
    val linkedBills = position.bills.values.flatMap { bill ->
        val first = bill.paid.indexOfFirst { it.receipt in ids }
        if (first < 0) emptyList() else bill.paid.drop(first + 1).map { it.receipt }.filterNot(ids::contains)
    }.toSet()
    val blocking = daily.filter { row ->
        row.entry.id in linkedBills || when (val a = row.entry.action) {
            is Repay, is CloseDebt, is BundleLoans, is SetLoanGroup, is LabelLoans, is LoanDates ->
                a.references().any { it in newDebts || it in ids }
            is Refund -> a.receipt in ids
            is Settlement -> a.link in ids
            else -> false
        }
    }
    val independent = daily.filter { it.entry.id !in ids && it !in blocking }
    val command = if (blocking.isEmpty()) command(remove = ids.toList(), reason = "Cancel budget") else null
    return BudgetCancellation(affected, independent, blocking, command)
}
