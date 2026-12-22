package com.ggervzsss.gasta.ledger

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Creation uses the new entry ID. An edit identifies both the bill and its expected unpaid cycle. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@SerialName("bill")
data class ChangeBill(
    val name: String,
    val due: String,
    val cents: Long? = null,
    val monthly: Boolean = false,
    val category: String? = "bills",
    val note: String = "",
    val archived: Boolean = false,
    val id: String? = null,
    val expectedCycle: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val cycleAmount: Long? = null,
) : Action

/** Due is a calendar date. The linked receipt supplies actual funding, budget day and payment time. */
@Serializable
data class PaidCycle(
    val cycle: String,
    val due: String,
    val paidOn: String,
    val receipt: String,
    val name: String,
    val cents: Long,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Bill(
    val id: String,
    val name: String,
    val due: String,
    val cents: Long?,
    val monthly: Boolean,
    val category: String?,
    val note: String,
    val archived: Boolean,
    val preferredDay: Int,
    val paid: List<PaidCycle> = emptyList(),
    @EncodeDefault(EncodeDefault.Mode.NEVER) val cycleAmount: Long? = null,
) {
    val amountDue get() = cycleAmount ?: cents
    val active get() = !archived && (monthly || paid.isEmpty())
    val cycle get() = "$id:$due"

    fun edit() = ChangeBill(name, due, cents, monthly, category, note, archived, id, cycle, cycleAmount)
}

private fun parseDue(value: String): LocalDate {
    val date = try {
        LocalDate.parse(value)
    } catch (_: DateTimeException) {
        throw IllegalArgumentException("Choose a valid due date.")
    }
    require(date.toString() == value) { "Use a calendar date for this bill." }
    return date
}

private fun Posting.putBill(bill: Bill) {
    position = position.copy(bills = position.bills + (bill.id to bill))
}

internal fun Posting.bill(a: ChangeBill): Effect {
    require(a.name.isNotBlank()) { "Enter a bill name." }
    require(a.cents == null || a.cents > 0) { "Enter a positive amount or leave it blank." }
    require(a.cycleAmount == null || (a.cycleAmount > 0 && a.monthly)) { "Set a positive monthly amount." }
    require(a.category == null || a.category.isNotBlank()) { "Choose a valid category." }
    val due = parseDue(a.due)
    val id = a.id ?: entry.id
    val current = position.bills[id]
    if (a.id == null) {
        require(current == null && a.expectedCycle == null) { "This bill already exists." }
    } else {
        require(current != null && current.cycle == a.expectedCycle) {
            "The billing cycle changed. Review the due date and payment history."
        }
        if (current.paid.isNotEmpty()) {
            require(a.monthly == current.monthly) { "Archive this bill to change its recurrence." }
            if (current.monthly) {
                require(YearMonth.from(due) > YearMonth.from(parseDue(current.paid.last().due))) {
                    "Choose a month after the latest paid cycle."
                }
            } else {
                require(a.due == current.due && a.cents == current.cents) {
                    "Undo this one-time payment before changing its due date or amount."
                }
            }
        }
    }
    // A title or price edit during a short month must preserve the original day-of-month.
    val preferred = if (current != null && a.due == current.due) current.preferredDay else due.dayOfMonth
    putBill(Bill(
        id = id, name = a.name.trim(), due = a.due, cents = a.cents, monthly = a.monthly,
        category = a.category, note = a.note, archived = a.archived, preferredDay = preferred,
        paid = current?.paid.orEmpty(), cycleAmount = a.cycleAmount,
    ))
    return Effect()
}

/** A payment is one Purchase. Replay can only consume the next cycle, so undo runs newest first. */
internal fun Posting.payBill(a: Purchase) {
    val cycle = requireNotNull(a.billCycle)
    val bill = requireNotNull(position.bills[cycle.substringBeforeLast(':')]) {
        "The original bill is unavailable."
    }
    require(bill.active) { "This bill is archived or already paid." }
    require(bill.cycle == cycle) {
        "The billing cycle changed. Review the due date or undo newer payments first."
    }
    require(bill.amountDue == a.cents) {
        "Set the bill amount and pay the full amount for this cycle."
    }
    val nextDue = if (bill.monthly) {
        val month = YearMonth.from(parseDue(bill.due))
        require(month != YearMonth.of(999_999_999, 12)) { "The next billing month is out of range." }
        val next = month.plusMonths(1)
        next.atDay(minOf(bill.preferredDay, next.lengthOfMonth())).toString()
    } else bill.due
    val paidOn = Instant.ofEpochMilli(entry.at).atZone(ZoneId.of("Asia/Manila")).toLocalDate()
    val paid = PaidCycle(cycle, bill.due, paidOn.toString(), entry.id, bill.name, a.cents)
    putBill(bill.copy(due = nextDue, paid = bill.paid + paid, cycleAmount = null))
}
