package com.ggervzsss.gasta.app.history

import androidx.compose.runtime.saveable.Saver
import com.ggervzsss.gasta.app.activity.activityAmount
import com.ggervzsss.gasta.app.activity.categoryLabel
import com.ggervzsss.gasta.app.activity.title
import com.ggervzsss.gasta.app.design.decimal
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal enum class EntryKind(val label: String) {
    All("All types"), Expense("Expense"), Budget("Budget"), Transfer("Transfer"),
    LoanActivity("Loan"), AccountActivity("Account"), GroupActivity("Group");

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
            is Refund -> Expense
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

    fun matches(row: Posted, p: Position, query: String) = matchesTerm(row, p, query.trim())

    fun matchesTerm(row: Posted, p: Position, term: String): Boolean {
        if (receiptIds.isNotEmpty() && row.entry.id !in receiptIds) return false
        val action = row.entry.action
        val kind = EntryKind.of(action)
        if (type != EntryKind.All && kind != type) return false
        if (account != null && account !in row.effect.changes) return false
        if (category != null && (action as? Purchase)?.category != category) return false
        if (term.isEmpty()) return true
        fun String.found() = contains(term, ignoreCase = true)
        if (row.entry.note.found() || row.entry.day.found() || kind.label.found() || row.title(p).found()) return true
        if (row.effect.changes.keys.any { p.label(it).found() }) return true
        when (action) {
            is Purchase -> {
                if (action.categoryLabel(p).found() || action.cents.decimal().found()) return true
                if (action.advanced.any { it.person.found() } || action.borrowed.any { it.person.found() } ||
                    action.paidByOthers.any { it.person.found() } || action.treated.any { it.person.found() }) return true
            }
            is Repay -> if (p.debts[action.loan]?.person?.found() == true) return true
            is CloseDebt -> if (p.debts[action.loan]?.person?.found() == true) return true
            else -> Unit
        }
        row.activityAmount()?.let { if (it.cents.decimal().found() || it.text().found()) return true }
        return LocalDate.parse(row.entry.day).format(searchDate).found()
    }
}

private val searchDate = DateTimeFormatter.ofPattern("EEEE MMMM d uuuu", Locale.ENGLISH)

internal val historyFilterSaver = Saver<HistoryFilter, String>(
    save = { Json.encodeToString(it) }, restore = { Json.decodeFromString(it) },
)
