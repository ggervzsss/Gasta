package com.ggervzsss.gasta.ledger

import java.time.LocalDate
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable @SerialName("bundleLoans")
data class BundleLoans(val loans: List<String>, val separate: Boolean = false) : Action

@Serializable @SerialName("loanDates")
data class LoanDates(val loan: String, val plan: Installments?) : Action

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Installments(
    val first: String,
    val count: Int,
    val total: Long,
    val weekly: Boolean = false,
    // Older backups and Room journals validate the exact serialized bytes of each record.
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val amounts: List<Long>? = null,
    // Editing only the amounts after a short month must preserve later month ends.
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val preferredDay: Int? = null,
    // One-based payment numbers, independent of the date and frequency.
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val locked: List<Int> = emptyList(),
) {
    fun dates(remaining: Long): List<Due> {
        val start = LocalDate.parse(first)
        require(start.year in 1..9999 && count in 1..120 && total >= count && remaining in 0..total)
        require(locked.size <= count && locked.all { it in 1..count } && locked == locked.distinct().sorted())
        require(preferredDay == null || (!weekly && preferredDay in 1..31 &&
            start.dayOfMonth == minOf(preferredDay, start.lengthOfMonth())))
        var paid = total - remaining
        val schedule = amounts ?: splitEqually(total, count)
        require(schedule.size == count && schedule.all { it > 0 } && schedule.total() == total) {
            "Each installment must be positive and together they must match the outstanding balance."
        }
        return schedule.mapIndexed { index, cents ->
            val whenDue = if (weekly) start.plusWeeks(index.toLong()) else {
                val month = start.plusMonths(index.toLong())
                month.withDayOfMonth(minOf(preferredDay ?: start.dayOfMonth, month.lengthOfMonth()))
            }
            require(whenDue.year <= 9999)
            val applied = minOf(cents,paid)
            paid -= applied
            Due(whenDue,cents,cents-applied)
        }
    }
}

data class Due(val date: LocalDate, val planned: Long, val remaining: Long)

fun Position.loanComponents(id: String): Map<String,Debt> {
    val debt = debts.getValue(id)
    val bundle = debt.bundle ?: return mapOf(id to debt)
    return debts.filterValues { it.bundle == bundle }
}

/** Quote a combined repayment against the current revision. Store the exact allocation on the receipt. */
fun Map<String,Debt>.principalParts(cents: Long): Map<String,Long> {
    require(cents in 1..values.map { it.due }.total())
    var left = cents
    return buildMap {
        for ((id,debt) in this@principalParts) {
            val amount = minOf(left,debt.due)
            if (amount > 0L) put(id,amount)
            left -= amount
        }
    }
}

internal fun Posting.plan(a: LoanDates): Effect {
    val loan = position.debts.getValue(a.loan)
    if (a.plan != null) {
        require(a.plan.total == loan.due) { "Review the new outstanding balance before scheduling." }
        a.plan.dates(loan.due)
    }
    position = position.copy(debts = position.debts + (a.loan to loan.copy(plan = a.plan)))
    return Effect()
}

internal fun Posting.bundle(a: BundleLoans): Effect {
    require(a.loans.size >= 2 && a.loans.distinct().size == a.loans.size)
    val parts = a.loans.associateWith { requireNotNull(position.debts[it]) { "Review the selected loans." } }
    val first = parts.values.first()
    require(parts.values.all { it.person.trim().equals(first.person.trim(),true) && it.direction == first.direction }) {
        "Choose the same person and direction."
    }
    val existing = parts.entries.firstOrNull { it.value.bundle != null }
    val members = existing?.let { position.loanComponents(it.key) }.orEmpty()
    if (a.separate) {
        require(members.keys == parts.keys)
    } else {
        // Include settled members too. Prior payments still refer to the original bundle.
        require(parts.keys.containsAll(members.keys) && parts.size > members.size &&
            parts.all { (id, debt) -> id in members || (debt.bundle == null && debt.due > 0) }) {
            "Keep the whole group and add only separate open loans."
        }
        parts.values.map { it.due }.total()
        parts.values.map { it.principal }.total()
    }
    val bundle = if (a.separate) null else existing?.value?.bundle ?: entry.id
    position = position.copy(debts = position.debts + parts.mapValues { it.value.copy(bundle = bundle) })
    return Effect()
}
