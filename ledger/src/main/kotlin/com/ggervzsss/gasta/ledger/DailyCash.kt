package com.ggervzsss.gasta.ledger

/** Cash movement is separate from personal spending. A purchase funded by a
 * bank and a budget only lowers the daily balance by its cash portion. */
data class DailyCash(
    val opening: Entry?,
    val startingFunds: Long,
    val carried: Long,
    val adjustments: Long,
    val expenses: Long,
    val closingCash: Long,
)

fun dailyCash(day: String, rows: List<Posted>): DailyCash {
    var opening: Entry? = null
    var startingFunds = 0L
    var carried = 0L
    var adjustments = 0L
    var expenses = 0L
    var closing = 0L
    for (row in rows) {
        if (row.entry.day != day) continue
        val change = row.effect.changes[CASH] ?: 0L
        when (row.entry.action) {
            is Start -> {
                opening = row.entry
                startingFunds = change
            }
            is Claim -> carried = Math.addExact(carried, change)
            is Purchase -> expenses = Math.subtractExact(expenses, change)
            else -> adjustments = Math.addExact(adjustments, change)
        }
        closing = Math.addExact(closing, change)
    }
    return DailyCash(opening, startingFunds, carried, adjustments, expenses, closing)
}
