package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId

/** Home always opens with the whole carry-over. Account funding uses TransferRequest. */
data class OpeningPlan(val amount: Long, val carried: Long, val available: Long) {
    fun command(home: Dashboard, now: Instant, zone: ZoneId): Command {
        require(!home.active && budgetDay(now).toString() == home.today && home.openingPlan(amount) == this) {
            "The budget day or balances changed. Review the new amounts."
        }
        return home.setup(now, zone, amount)
    }
}

fun Dashboard.openingPlan(amount: Long): OpeningPlan {
    require(!active) { "A budget already exists for today." }
    require(amount >= 0) { "Review today’s amount." }
    Math.addExact(position.holdings, amount)
    val carry = position.pending.values.total()
    return OpeningPlan(amount, carry, Math.addExact(carry, amount))
}
