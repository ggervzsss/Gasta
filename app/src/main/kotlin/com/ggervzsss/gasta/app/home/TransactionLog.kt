package com.ggervzsss.gasta.app.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.AmountVisibility
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.ActivityCalendar
import com.ggervzsss.gasta.app.activity.ActivityRow
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.budget.displayDay
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*

private enum class LogSection(val label: String) {
    All("All"), Budget("Budget"), Expenses("Expenses"), Transfers("Transfers");

    fun includes(row: Posted): Boolean = when (this) {
        All -> true
        Budget -> when (val action = row.entry.action) {
            is Start, is Claim, is Hold, is Release, is Refill -> true
            is External -> action.account == CASH
            else -> false
        }
        Expenses -> row.entry.action is Purchase || row.entry.action is Refund
        Transfers -> when (val a = row.entry.action) {
            is Move -> true
            is External -> a.kind == FlowKind.OutsideTransfer
            else -> row.effect.transfer != 0L
        }
    }
}

@Composable
internal fun TransactionLog(
    model: GastaModel, home: Dashboard, masked: Boolean, busy: Boolean,
    dismiss: () -> Unit, history: (String) -> Unit,
) {
    var day by rememberSaveable { mutableStateOf(home.today) }
    var filter by rememberSaveable { mutableStateOf(LogSection.All) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var reveal by rememberSaveable { mutableStateOf(false) }
    var rows by remember(day, home.cursor.revision) { mutableStateOf<List<Posted>?>(null) }
    val list = key(day, filter) { rememberLazyListState() }
    LedgerRead(day, home.cursor.revision) {
        rows = model.store.dailyLog(day)
    }
    val visible = remember(rows, filter) { rows?.filter(filter::includes) }
    val id = selected
    if (id != null) {
        val close = { selected = null; reveal = false }
        AmountVisibility(masked, reveal, { reveal = false }, {
            model.appearance.value?.let { model.preferences(it.copy(masked = false)) }
        }) {
            ReceiptPanel(model, home, id, masked && !reveal, busy, close) { reveal = true }
        }
        return
    }
    if (choosing) {
        ActivityCalendar(model, home, day, { choosing = false }) {
            day = it
            choosing = false
        }
        return
    }
    GastaSheet("Transaction log", dismiss, details = true) {
        Choice(if (day == home.today) "Today · ${displayDay(day)}" else day.displayDate(),
            leading = { Icon(painterResource(R.drawable.ic_calendar), "Choose a day") }) { choosing = true }
        OptionStrip(LogSection.entries.map { it.label }, filter.ordinal) { filter = LogSection.entries[it] }
        when {
            visible == null -> LoadingStatus("Reading transactions")
            visible.isEmpty() -> StatusMessage(R.drawable.art_receipt, "No matching transactions",
                "Choose a different date or activity type.")
            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), state = list) {
                items(visible, key = { it.entry.id }) { row ->
                    ActivityRow(row, home.position, masked) { selected = row.entry.id }
                    HorizontalDivider(Modifier.padding(start = 50.dp), color = LocalGastaColors.current.hairline)
                }
            }
        }
        TextButton({ history(day) }, Modifier.fillMaxWidth()) { Text("Open History") }
    }
}
