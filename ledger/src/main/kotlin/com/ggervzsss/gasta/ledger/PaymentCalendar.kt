package com.ggervzsss.gasta.ledger

import java.time.LocalDate
import java.time.YearMonth

enum class PaymentKind { Once, Monthly, Loan }

data class PaymentItem(
    val id: String, val name: String, val kind: PaymentKind, val date: LocalDate,
    val remaining: Long?, val applied: Long = 0, val receipts: List<String> = emptyList(),
    val paidOn: LocalDate? = null, val installment: ScheduledPayment? = null,
    val earlierDue: LocalDate? = null,
) {
    val key get() = "$id:$date"
    val paid get() = remaining == 0L
}

data class PaymentMonth(val items: List<PaymentItem>, val earlier: List<PaymentItem>) {
    val open = items.filterNot { it.paid }
    val paid = items.filter { it.paid }
    val remaining = open.mapNotNull { it.remaining }.total()
    val applied = items.map { it.applied }.total()
    val knownTotal: Long = Math.addExact(remaining, applied)
    val pending = open.count { it.remaining == null }
    fun leftFor(kind: PaymentKind) = open.filter { it.kind == kind }.mapNotNull { it.remaining }.total()
}

fun Bill.dueIn(month: YearMonth): LocalDate? {
    val next = LocalDate.parse(due)
    if (!active || month < YearMonth.from(next)) return null
    if (month == YearMonth.from(next)) return next
    if (!monthly) return null
    return month.atDay(minOf(month.lengthOfMonth(), preferredDay))
}

/** Project future monthly bills without creating entries. A previous unpaid
 * cycle stays in its original month, even when paid early or late. */
fun Position.paymentMonth(
    loans: Collection<LoanHistory>, month: YearMonth,
    kinds: Set<PaymentKind> = PaymentKind.entries.toSet(),
): PaymentMonth {
    val items = mutableListOf<PaymentItem>()
    val earlier = mutableListOf<PaymentItem>()
    for (bill in bills.values) {
        val kind = if (bill.monthly) PaymentKind.Monthly else PaymentKind.Once
        if (kind !in kinds) continue
        for (cycle in bill.paid) {
            val due = LocalDate.parse(cycle.due)
            if (YearMonth.from(due) == month) items += PaymentItem(bill.id, cycle.name, kind, due, 0,
                cycle.cents, listOf(cycle.receipt), LocalDate.parse(cycle.paidOn))
        }
        if (!bill.active) continue
        val next = LocalDate.parse(bill.due)
        if (YearMonth.from(next) < month)
            earlier += PaymentItem(bill.id, bill.name, kind, next, bill.amountDue)
        val due = bill.dueIn(month) ?: continue
        items += PaymentItem(bill.id, bill.name, kind, due, if (next == due) bill.amountDue else bill.cents,
            earlierDue = next.takeIf { it < due })
    }
    if (PaymentKind.Loan in kinds) for (loan in loans) {
        if (loan.debt.direction != Direction.IOwe) continue
        val next = loan.next?.due?.date
        for (part in loan.schedule) {
            val date = part.due.date
            val target = YearMonth.from(date)
            if (target > month || (target < month && part.paid)) continue
            val item = PaymentItem(loan.id, loan.debt.person, PaymentKind.Loan, date,
                part.due.remaining, part.due.planned - part.due.remaining, part.allocations.map { it.receipt },
                part.allocations.lastOrNull()?.date, part, next?.takeIf { it < date })
            if (target == month) items += item else earlier += item
        }
    }
    return PaymentMonth(items.sortedBy { it.date }, earlier.sortedBy { it.date })
}
