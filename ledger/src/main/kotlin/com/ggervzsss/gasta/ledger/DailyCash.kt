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

data class AvailableChange(val before: Long, val after: Long, val reservedBefore: Long = 0)

/** Reconstruct the free balance on the receipt's day, including holds which
 * leave the owner's tracked cash unchanged. A release may omit its amount. */
fun Posted.availableChange(rows: List<Posted>): AvailableChange? {
    val reserves = mutableMapOf<String, Long>()
    var available = 0L
    val ordered = rows.filter { it.entry.day == entry.day }.sortedWith(compareBy({ it.entry.at }, { it.sequence }))
    for (row in ordered) {
        val before = available
        val cash = row.effect.changes[CASH]
        val prior = (row.entry.action as? Purchase)?.reserve?.let { reserves[it] } ?: 0L
        val held = when (val action = row.entry.action) {
            is Hold -> action.cents.also { reserves[row.entry.id] = it }
            is Refill -> action.cents.also { reserves[action.reserve] = Math.addExact(reserves.getValue(action.reserve), it) }
            is Release -> {
                val amount = action.cents ?: reserves.getValue(action.reserve)
                reserves[action.reserve] = reserves.getValue(action.reserve) - amount
                -amount
            }
            is Purchase -> {
                action.reserve?.let { reserves[it] = reserves.getValue(it) - action.reservedCents }
                -action.reservedCents
            }
            else -> 0L
        }
        available = Math.addExact(before, Math.subtractExact(cash ?: 0L, held))
        if (row.entry.id == entry.id) return if (cash != null || held != 0L) AvailableChange(before, available, prior) else null
    }
    return null
}
