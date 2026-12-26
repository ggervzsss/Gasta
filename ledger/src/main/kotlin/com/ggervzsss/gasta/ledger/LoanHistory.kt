package com.ggervzsss.gasta.ledger

import java.time.LocalDate

/** A due date can have several payments. A single receipt can cover
 * multiple dates or loans. Keep each portion keyed to its one journal ID. */
data class AppliedPrincipal(val receipt: String, val amount: Long, val date: LocalDate)

data class ScheduledPayment(
    val loan: String,
    val number: Int,
    val count: Int,
    val due: Due,
    val allocations: List<AppliedPrincipal>,
) {
    val paid get() = due.remaining == 0L
}

data class LoanHistory(
    val id: String,
    val debt: Debt,
    val origin: Posted,
    val activity: List<Posted>,
    val schedule: List<ScheduledPayment>,
) {
    val next get() = schedule.firstOrNull { !it.paid }
    val description get() = debt.purpose ?: origin.entry.note
}

fun Repay.portions(): Map<String, Long> = components.ifEmpty { mapOf(loan to principal) }

/** Changes to the schedule apply only to the balance then outstanding.
 * Refunds can reduce an advanced share by less than the amount returned
 * when a borrower has already paid some or all of it. */
private fun Debt.schedule(id: String, activity: List<Posted>): List<ScheduledPayment> {
    val plan = plan ?: return emptyList()
    val start = activity.indexOfLast { it.entry.action is LoanDates }
    val dates = plan.dates(due)
    val allocations = List(dates.size) { mutableListOf<AppliedPrincipal>() }
    var index = 0
    var left = dates.first().planned
    for (row in activity.drop(start + 1)) {
        var amount = when (val action = row.entry.action) {
            is Repay -> action.portions()[id] ?: action.offsets[id]
            is Refund -> action.others[id]
            is CloseDebt -> action.cents
            else -> null
        } ?: continue
        while (amount > 0 && index in dates.indices) {
            val applied = minOf(left, amount)
            allocations[index].add(AppliedPrincipal(row.entry.id, applied, bankDate(row.entry.at)))
            amount -= applied
            left -= applied
            if (left == 0L) {
                index++
                left = dates.getOrNull(index)?.planned ?: 0L
            }
        }
    }
    return dates.mapIndexed { i, date ->
        ScheduledPayment(id, i + 1, dates.size, date, allocations[i])
    }
}

fun Position.loanHistory(rows: List<Posted>): Map<String, LoanHistory> {
    val byId = rows.associateBy { it.entry.id }
    val activity = mutableMapOf<String, MutableList<Posted>>()
    for (row in rows.sortedWith(compareBy({ it.entry.at }, { it.sequence }))) {
        val ids = when (val action = row.entry.action) {
            is Repay -> action.portions().keys + action.offsets.keys
            is LoanDates -> listOf(action.loan)
            is CloseDebt -> listOf(action.loan)
            is Refund -> action.others.keys
            else -> continue
        }
        for (id in ids) activity.getOrPut(id) { mutableListOf() }.add(row)
    }
    return debts.mapValues { (id, debt) ->
        val events = activity[id].orEmpty()
        LoanHistory(id, debt, byId.getValue(debt.origin), events, debt.schedule(id, events))
    }
}

suspend fun LedgerStore.loanHistory(position: Position): Map<String, LoanHistory> {
    val ids = position.debts.keys + position.debts.values.map { it.origin }
    return if (ids.isEmpty()) emptyMap() else position.loanHistory(relatedActivity(ids))
}
