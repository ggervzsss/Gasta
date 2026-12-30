package com.ggervzsss.gasta.app.history

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.accounts.display
import com.ggervzsss.gasta.app.accounts.AccountChoice
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

@Composable
internal fun HistoryFilters(home: Dashboard, date: LocalDate?, initial: HistoryFilter, close: () -> Unit, apply: (HistoryFilter) -> Unit) {
    val p = home.position
    val today = LocalDate.parse(home.today)
    var value by rememberSaveable(stateSaver = historyFilterSaver) { mutableStateOf(initial) }
    var choosing by rememberSaveable { mutableStateOf("") }
    val dismiss = { choosing = "" }
    Panel("Filter history", close) {
        val finish = sheetFinish()
        Text(date?.caption(today) ?: "Search across dates", style = MaterialTheme.typography.titleMedium)
        if (date == null) {
            CalendarField("From · YYYY-MM-DD", value.from, { value = value.copy(from = it) })
            CalendarField("Through · YYYY-MM-DD", value.through, { value = value.copy(through = it) })
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton({ value = value.copy(from = today.minusDays(6).toString(), through = home.today) }) { Text("Last 7 days") }
                TextButton({ value = value.copy(from = today.withDayOfMonth(1).toString(), through = home.today) }) { Text("This month") }
                TextButton({ value = value.copy(from = "", through = "") }) { Text("All dates") }
            }
        }
        if (value.receiptIds.isNotEmpty()) TextButton({ value = value.copy(receiptIds = emptySet()) }) {
            Text("Include other receipts")
        }
        Choice("Entry type", value.type.label) { choosing = "Entry type" }
        Choice("Account or budget", value.account?.let(p::label) ?: "All sources") { choosing = "Source" }
        Choice("Expense category", p.catalog.category(value.category)?.name ?: "All categories") { choosing = "Category" }
        if (value.category != null) TextButton({ value = value.copy(category = null) }) { Text("Clear category filter") }
        val valid = runCatching {
            val range = value.period(home.today)
            LocalDate.parse(range.from) <= LocalDate.parse(range.through) && range.through <= home.today &&
                range.from.length == 10 && range.through.length == 10 && range.from >= "0001-01-01"
        }.getOrDefault(false)
        if (!valid) Text("Choose a valid range ending today or earlier.", color = MaterialTheme.colorScheme.error)
        Primary("Show activity", valid) { finish { apply(value) } }
        TextButton({ value = HistoryFilter() }, Modifier.fillMaxWidth()) { Text("Reset filters") }
    }
    when (choosing) {
        "Entry type" -> Panel("Entry type", dismiss) {
            val finish = sheetFinish()
            EntryKind.entries.forEach { kind ->
                Choice(kind.label, selected = value.type == kind) { finish { value = value.copy(type = kind); dismiss() } }
            }
        }
        "Source" -> Panel("Account or budget", dismiss) {
            val finish = sheetFinish()
            fun pick(id: String?) { finish { value = value.copy(account = id); dismiss() } }
            Choice("All sources", selected = value.account == null) { pick(null) }
            Choice("Daily cash", selected = value.account == CASH) { pick(CASH) }
            p.orderedAccounts().forEach { (id, a) ->
                AccountChoice(a, if (a.archived) "Archived" else a.kind.display, selected = value.account == id) { pick(id) }
            }
        }
        "Category" -> CategoryPicker(p.catalog, emptyList(), value.category, { value = value.copy(category = it); dismiss() }, dismiss, includeArchived = true)
    }
}
