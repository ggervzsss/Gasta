package com.ggervzsss.gasta.app.entry

import androidx.compose.runtime.Composable
import com.ggervzsss.gasta.app.design.Line
import com.ggervzsss.gasta.ledger.*
import java.time.Instant

internal fun ManualDraft.earlierTime(today: String): Long? =
    (at ?: startedAt)?.takeIf { budgetDay(Instant.ofEpochMilli(it)).toString() < today }

private fun Position.accessible(id: String): Long? = if (id == CASH) {
    available.takeIf { cashDay != null }
} else accounts[id]?.takeUnless { it.archived }?.let { spendable(id) }

internal fun ManualDraft.reviewBalances(position: Position): ManualDraft {
    val sources = plan.portions.keys + listOfNotNull(plan.primary)
    return copy(balances = sources.mapNotNull { id -> position.accessible(id)?.let { id to it } }.toMap())
}

internal fun ManualDraft.changedBalances(position: Position): Map<String, Long> =
    balances.filter { (id, previous) -> position.accessible(id) != previous }

@Composable
internal fun DraftBalances(draft: ManualDraft, position: Position) {
    draft.changedBalances(position).forEach { (id, previous) ->
        val current = position.accessible(id)?.let(::money) ?: "Unavailable"
        Line(position.label(id), "${money(previous)} → $current")
    }
}

internal data class DraftReview(
    val cents: Long?, val purchase: Purchase?, val prior: String?, val hint: String, val canSubmit: Boolean,
)

internal fun evaluateAmount(expression: String): Result<Calculation> = try {
    Result.success(calculate(expression))
} catch (invalid: IllegalArgumentException) {
    Result.failure(invalid)
}

internal fun ManualDraft.review(
    home: Dashboard, cents: Long? = evaluateAmount(expression).getOrNull()?.cents,
): DraftReview {
    val position = home.position
    val purchase = cents?.takeIf { it > 0 }?.let { runCatching { plan.purchase(it, category) }.getOrNull() }
    val primary = purchase?.sources?.keys?.singleOrNull() ?: plan.primary ?: CASH
    val prior = at?.let { budgetDay(Instant.ofEpochMilli(it)).toString() }?.takeIf { it < home.today }
    val oldDay = day != home.today
    val problem = if (prior != null) null else purchase?.sources?.entries?.firstOrNull { (id, cents) ->
        when (id) {
            CASH -> !home.active || cents > position.available
            else -> position.accounts[id]?.let { it.archived || cents > position.spendable(id) } != false
        }
    }
    val held = purchase?.held
    val insufficient = prior == null && held != null && held.cents > (position.funds[held.fund]?.at(held.account) ?: 0L)
    val archived = position.catalog.isArchived(category)
    val hint = when {
        archived -> "Category archived · Change or clear it"
        oldDay -> "Review budget day · " + day
        prior != null -> "Review earlier budget · $prior"
        insufficient -> "Check the available held funds"
        problem?.key == CASH && !home.active -> "Choose an account in Payment"
        problem != null -> {
            val balance = if (problem.key == CASH) position.available else position.accessible(problem.key)
            if (balance == null) "Choose another source"
            else money(balance) + " available · Short by " + money(problem.value - balance)
        }
        cents != null && cents > 0 && purchase == null -> if (plan.recipients.isNotEmpty() &&
            runCatching { plan.paymentOnly.purchase(cents, category) }.isSuccess) "Review Paid for someone"
            else "Review payment amounts"
        purchase != null && purchase.borrowed.isNotEmpty() && purchase.sources.isEmpty() && purchase.paidByOthers.isEmpty() -> "You owe " + money(purchase.cents)
        purchase != null && (held != null || plan.people.isNotEmpty() || purchase.sources.size != 1) -> "My spending · " + money(purchase.personal)
        plan.held != null -> plan.sourceLabel(position, purchase)
        plan.fullAmount -> plan.sourceLabel(position, null)
        primary == CASH && !home.active -> "Choose an account in Payment"
        primary !in position.accounts && primary != CASH -> "Choose another source"
        else -> {
            val after = position.spendable(primary) - (purchase?.sources?.get(primary) ?: 0L)
            if (after < 0) "Short by " + money(-after)
            else (if (purchase == null) "Available · " else "After · ") + money(after)
        }
    }
    return DraftReview(cents, purchase, prior, hint, !archived && !insufficient && purchase != null && (problem == null || oldDay))
}
