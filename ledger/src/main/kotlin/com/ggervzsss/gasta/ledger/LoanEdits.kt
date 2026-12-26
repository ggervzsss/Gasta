package com.ggervzsss.gasta.ledger

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Correct display names without reassigning a linked payment or editing a shared expense. */
@Serializable @SerialName("labelLoans")
data class LabelLoans(val loans: List<String>, val person: String? = null, val purpose: String? = null) : Action

internal fun Posting.labelLoans(a: LabelLoans): Effect {
    require(a.loans.isNotEmpty() && a.loans.distinct().size == a.loans.size)
    require(a.person != null || a.purpose != null)
    if (a.person != null) {
        require(a.person.isNotBlank() && position.loanComponents(a.loans.first()).keys == a.loans.toSet()) {
            "Change the name for the entire group."
        }
    }
    require(a.purpose == null || a.loans.size == 1)
    val updated = a.loans.associateWith { id ->
        val debt = position.debts.getValue(id)
        debt.copy(
            person = a.person ?: debt.person,
            originalPerson = debt.originalPerson ?: debt.person.takeIf { a.person != null },
            purpose = a.purpose ?: debt.purpose,
        )
    }
    position = position.copy(debts = position.debts + updated)
    return Effect()
}

/** A correction replays the original receipt, never a second deposit or withdrawal. */
fun LoanHistory.principalProblem(amount: Long): String? {
    if (amount == debt.principal) return null
    val paid = debt.principal - debt.due
    val plans = activity.mapNotNull { (it.entry.action as? LoanDates)?.plan }
    return when {
        origin.entry.action !is Loan -> "Change the amount on the original expense."
        debt.due == 0L -> "Settled principal is fixed."
        amount <= paid -> "Enter more than the ${money(paid)} already settled."
        plans.isNotEmpty() && (paid > 0 || plans.any { it.amounts != null || it.locked.isNotEmpty() }) ->
            "The payment history or custom schedule fixes this principal."
        plans.any { it.count > amount } -> "Allow at least one centavo per installment."
        else -> null
    }
}

fun LoanHistory.correctedEntries(
    amount: Long, account: String?, at: Long, purpose: String,
    terms: LoanTerms? = (origin.entry.action as? Loan)?.terms,
): List<Entry> {
    val entry = origin.entry
    val loan = entry.action as Loan
    require(principalProblem(amount) == null)
    val revised = Entry(loan.copy(cents = amount, account = account, terms = terms), at, entry.zone, entry.id, purpose)
    return buildList {
        if (revised != entry) add(revised)
        for (row in activity) {
            val dates = row.entry.action as? LoanDates ?: continue
            // The optional due date recorded at creation must travel with the original receipt.
            val time = if (row.entry.at == entry.at && row.sequence == origin.sequence + 1) at else row.entry.at
            // Preserve contractual dates and totals, then reprice only the changed charge column.
            val action = when {
                amount != loan.cents -> dates.copy(plan = dates.plan?.copy(total = amount, charges = null))
                terms?.charges != loan.terms?.charges -> dates.copy(plan = dates.plan?.copy(charges = null))
                else -> dates
            }
            if (action != dates || time != row.entry.at) {
                add(Entry(action, time, row.entry.zone, row.entry.id, row.entry.note))
            }
        }
    }
}
