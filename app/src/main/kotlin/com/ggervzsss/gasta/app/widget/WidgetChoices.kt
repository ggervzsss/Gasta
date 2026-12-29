package com.ggervzsss.gasta.app.widget

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.ledger.CASH
import com.ggervzsss.gasta.ledger.Position

@Composable
internal fun Choices(title: String, current: String, values: List<String>, change: (String) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        values.forEach { value -> FilterChip(value == current, { change(value) }, { Text(value) }) }
    }
}

@Composable
private fun Toggle(title: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(value, null)
    }
}

@Composable
private fun <T> Order(
    title: String, names: Map<T, String>, selected: List<T>, maximum: Int, fixedOrder: Boolean = false, change: (List<T>) -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    if (names.isEmpty()) Text("No available choices yet")
    val ids = if (fixedOrder) names.keys else (selected + names.keys).distinct().filter { it in names }
    ids.forEach { id ->
        val index = selected.indexOf(id)
        val chosen = index >= 0
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).heightIn(min = 48.dp).toggleable(chosen,
                enabled = chosen || selected.size < maximum, role = Role.Checkbox) {
                change(if (it) selected + id else selected - id)
            }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(chosen, null)
                Text((if (chosen) (index + 1).toString() + ". " else "") + names.getValue(id), Modifier.padding(start = 10.dp))
            }
            if (!fixedOrder && index > 0) TextButton({
                change(selected.toMutableList().apply { add(index - 1, removeAt(index)) })
            }) { Text("Move up") }
        }
    }
}

@Composable
internal fun WidgetChoices(kind: Kind, position: Position, o: WidgetOptions, change: (WidgetOptions) -> Unit) {
    val accounts = position.orderedAccounts().filterValues { !it.archived }.mapValues { it.value.name }
    if (kind != Kind.Actions) Toggle(if (kind == Kind.Presets) "Show prices" else "Show amounts", o.amounts) {
        change(o.copy(amounts = it))
    }
    when (kind) {
        Kind.Budget -> {
            Toggle("Mascot", o.bird) { change(o.copy(bird = it)) }
            Toggle("Remaining meter", o.meter) { change(o.copy(meter = it)) }
            Toggle("Shortcuts", o.buttons) { change(o.copy(buttons = it)) }
            if (o.buttons) Choices("Actions", if (o.actions.first() == Link.Transfer) "Transfer + History" else "Expense + Quick Add",
                listOf("Expense + Quick Add", "Transfer + History")) {
                change(o.copy(actions = if (it.startsWith("Expense")) shortcuts.take(2) else listOf(Link.Transfer, Link.History)))
            }
        }
        Kind.Actions -> {
            Toggle("Show labels", o.labels) { change(o.copy(labels = it)) }
            Order("Shortcuts · choose up to 8", shortcuts.associateWith { it.label }, o.actions, 8) {
                change(o.copy(actions = it))
            }
        }
        Kind.Balance -> {
            Toggle("Account shortcuts", o.buttons) { change(o.copy(buttons = it)) }
            Order("One account or up to 4 combined", accounts, o.accounts, 4, fixedOrder = true) { chosen ->
                change(o.copy(accounts = accounts.keys.filter { it in chosen }))
            }
        }
        Kind.Presets -> {
            Toggle("Include active set-asides", o.reserves) { change(o.copy(reserves = it)) }
            Toggle("Follow pinned presets", o.followPins) { change(o.copy(followPins = it)) }
            if (!o.followPins) Order("Choose up to 6 presets",
                position.catalog.presets.filterNot { position.catalog.isArchived(it.category) }.associate { it.id to it.name },
                o.presets, 6) { change(o.copy(presets = it)) }
        }
        Kind.Payments -> {
            Choices("Due", o.horizon, listOf("Due today", "Next 7 days", "This month", "Overdue")) {
                change(o.copy(horizon = it))
            }
            Toggle("Include loan installments", o.includeLoans) { change(o.copy(includeLoans = it)) }
        }
        Kind.Analytics -> {
            Choices("Measure", o.metric, listOf("Spending", "Treats", "Money in", "Money out", "Net cash flow")) {
                change(o.copy(metric = it))
            }
            Choices("Period", o.period, listOf("Today", "This week", "This month")) { change(o.copy(period = it)) }
            Choices("Display", o.chart, listOf("Total", "Trend", "Breakdown")) { change(o.copy(chart = it)) }
            Toggle("Compare with previous period", o.comparison) { change(o.copy(comparison = it)) }
        }
        Kind.Recent -> {
            Choices("Activity", o.filter, listOf("All", "Expenses", "Payments", "Loans", "Bank & wallet", "Budget changes")) {
                change(o.copy(filter = it))
            }
            Choices("Second line", o.subtitle, listOf("Source", "Note", "Hidden")) { change(o.copy(subtitle = it)) }
            Text("Source", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (mapOf(null to "All", CASH to "Daily budget") + accounts).forEach { (id, name) ->
                    FilterChip(id == o.source, { change(o.copy(source = id)) }, { Text(name) })
                }
            }
        }
        Kind.Mascot -> {
            Choices("Pose", o.pose, poses) { change(o.copy(pose = it)) }
            val taps = listOf(Link.Home, Link.Expense, Link.Quick, Link.History)
            Choices("Open on tap", o.tap.label, taps.map { it.label }) { title ->
                change(o.copy(tap = taps.first { it.label == title }))
            }
        }
    }
}
