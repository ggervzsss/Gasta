package com.ggervzsss.gasta.ledger

/** Isolate budget changes from transfers and refunds even when they share a cash balance. */
data class HistoryMoney(
    val cash: DailyCash,
    val spent: Long,
    val moved: Long,
    val refunded: Long,
    val adjustments: Long,
    val other: Long,
)

fun historyMoney(day: String, rows: List<Posted>): HistoryMoney {
    val cash = dailyCash(day, rows)
    var spent = 0L
    var moved = 0L
    var refunded = 0L
    var adjustments = 0L
    var other = 0L
    for (row in rows) {
        if (row.entry.day != day) continue
        spent = Math.addExact(spent, Math.subtractExact(row.effect.spending, row.effect.refund))
        val change = row.effect.changes[CASH] ?: continue
        when (row.entry.action) {
            is Start, is Purchase, is Claim -> Unit
            is Move -> moved = Math.addExact(moved, change)
            is Refund -> refunded = Math.addExact(refunded, change)
            is External -> adjustments = Math.addExact(adjustments, change)
            else -> other = Math.addExact(other, change)
        }
    }
    return HistoryMoney(cash, spent, moved, refunded, adjustments, other)
}

internal fun Action.cashDelta(): Long? = when (this) {
    is Purchase -> -(sources[CASH] ?: 0L)
    is Move -> if (destination == CASH) sources.values.total() else -(sources[CASH] ?: 0L)
    is External -> when (kind) {
        FlowKind.Increase -> cents
        FlowKind.Decrease -> -cents
        else -> 0L
    }
    is Start -> Math.addExact(fresh, sources.values.total())
    is Claim -> if (destination == CASH) cents else 0L
    is Refund -> if (destination == CASH) cents else 0L
    else -> null
}
