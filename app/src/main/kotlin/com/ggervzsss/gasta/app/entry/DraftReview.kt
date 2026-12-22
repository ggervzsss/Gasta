package com.ggervzsss.gasta.app.entry

import androidx.compose.runtime.Composable
import com.ggervzsss.gasta.app.Line
import com.ggervzsss.gasta.ledger.*
import java.time.Instant

internal fun ManualDraft.earlierTime(today: String): Long? =
    (at ?: startedAt)?.takeIf { budgetDay(Instant.ofEpochMilli(it)).toString() < today }

private fun Position.accessible(id: String): Long? = if (id == CASH) {
    available.takeIf { cashDay != null }
} else accounts[id]?.takeUnless { it.archived }?.balance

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
