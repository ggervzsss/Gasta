package com.ggervzsss.gasta.app.history

import androidx.compose.runtime.saveable.Saver
import com.ggervzsss.gasta.app.decimal
import com.ggervzsss.gasta.app.home.activityAmount
import com.ggervzsss.gasta.app.home.title
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class EntryKind(val label: String) {
    All("All types"), Expense("Expense"), Budget("Budget"), Transfer("Transfer"),
    LoanActivity("Loan"), RefundActivity("Refund"), AccountActivity("Account"), GroupActivity("Group");

    companion object {
        fun of(action: Action): EntryKind = when (action) {
            is Purchase -> Expense
            is Claim, is Start, is Hold, is Release, is Refill -> Budget
            is External -> when (action.kind) {
                FlowKind.Increase, FlowKind.Decrease -> Budget
                FlowKind.OutsideTransfer -> Transfer
                else -> AccountActivity
            }
            is Move -> Transfer
            is Loan, is CloseDebt, is Repay -> LoanActivity
            is Refund -> RefundActivity
            is Settlement -> GroupActivity
            else -> AccountActivity
        }
    }
}

@Serializable
internal data class HistoryFilter(
    val type: EntryKind = EntryKind.All,
    val account: String? = null, val category: String? = null,
    val from: String = "", val through: String = "",
    val receiptIds: Set<String> = emptySet(),
) {
    fun period(today: String) = Period(from.ifBlank { "0001-01-01" }, through.ifBlank { today }, account)
    fun summary(position: Position) = listOfNotNull(
        "Updated receipts".takeIf { receiptIds.isNotEmpty() },
        type.label.takeIf { type != EntryKind.All }, account?.let(position::label),
        category?.let { position.catalog.category(it)?.name ?: "Previous category" },
    ).joinToString(" · ")

    fun matches(row: Posted, p: Position, query: String, masked: Boolean): Boolean {
        if (receiptIds.isNotEmpty() && row.entry.id !in receiptIds) return false
        val action = row.entry.action
        val kind = EntryKind.of(action)
        if (type != EntryKind.All && kind != type) return false
        if (account != null && account !in row.effect.changes) return false
        if (category != null && (action as? Purchase)?.category != category) return false
        if (query.isBlank()) return true
        val terms = buildList {
            add(row.title(p))
            add(row.entry.note)
            add(row.entry.day)
            add(LocalDate.parse(row.entry.day).format(searchDate))
            add(kind.label)
            row.effect.changes.keys.forEach { add(p.label(it)) }
            when (action) {
                is Purchase -> {
                    add(action.categorySnapshot?.name ?: p.catalog.category(action.category)?.name ?: "General")
                    (action.advanced + action.borrowed + action.contributions).forEach { add(it.person) }
                    if (!masked) add(action.cents.decimal())
                }
                is Repay -> p.debts[action.loan]?.person?.let { add(it) }
                is CloseDebt -> p.debts[action.loan]?.person?.let { add(it) }
                else -> Unit
            }
            if (!masked) row.activityAmount()?.let { add(it.cents.decimal()); add(it.text()) }
        }
        return terms.any { it.contains(query.trim(), ignoreCase = true) }
    }
}

private val searchDate = DateTimeFormatter.ofPattern("EEEE MMMM d uuuu", Locale.ENGLISH)

internal val historyFilterSaver = Saver<HistoryFilter, String>(
    save = { Json.encodeToString(it) }, restore = { Json.decodeFromString(it) },
)

internal data class SearchPage(val rows: List<Posted> = emptyList(), val offset: Int = 0, val more: Boolean = true)

/** Resume after the last examined row, even for a sparse filter. */
internal suspend fun LedgerStore.searchHistory(
    position: Position, today: String, filter: HistoryFilter, query: String, masked: Boolean,
    previous: SearchPage, count: Int,
) = withContext(Dispatchers.Default) {
    val result = previous.rows.toMutableList()
    var offset = previous.offset
    val period = filter.period(today)
    var more = previous.more
    while (more && result.size < count) {
        ensureActive()
        val batch = read(period, 150, offset)
        more = batch.size == 150
        for (row in batch) {
            if (filter.matches(row, position, query, masked)) {
                if (result.size == count) {
                    more = true
                    break
                }
                result += row
            }
            offset++
        }
        if (more && result.size == count) break
    }
    SearchPage(result, offset, more)
}
