package com.ggervzsss.gasta.app.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.preferences
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** The receipt list is limited, totals are always computed over the complete previous day. */
@Composable
fun DayReview(model: GastaModel, home: Dashboard, eligible: Boolean, history: () -> Unit) {
    val date = home.cursor.lastStart ?: return
    if (date >= home.today || home.active) return
    val key = remember { stringPreferencesKey("last-reviewed-day") }
    val prefs = LocalContext.current.preferences
    val marker = home.cursor.generation + "/" + date
    var show by remember(marker) { mutableStateOf(false) }
    var report by remember(date, home.cursor.revision) { mutableStateOf<Report?>(null) }
    var purchases by remember(home.cursor.revision) { mutableStateOf<List<Posted>>(emptyList()) }
    LedgerRead(marker, eligible, home.cursor.revision) {
        if (eligible && prefs.data.first()[key] != marker) {
            val period = Period(date, date)
            report = model.store.report(period)
            purchases = model.store.dailyLog(date, 4)
            show = true
        }
    }
    val totals = report ?: return
    if (!eligible || !show) return
    fun acknowledge() {
        show = false
        model.launchChecked { prefs.edit { it[key] = marker } }
    }
    val yesterday = LocalDate.parse(home.today).minusDays(1).toString()
    Dialog(onDismissRequest = ::acknowledge) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (date == yesterday) "Yesterday’s summary" else "Day summary",
                    style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(date.displayDate() + " · closed at 4 AM Manila")
                    with(totals.budget) {
                        Line("Starting budget", money(base))
                        if (carry != 0L) Line("Carried over", money(carry))
                        if (adjustment != 0L) Line("Budget adjustments", money(adjustment))
                        if (moved != 0L) Line("Net transfers", money(moved))
                        if (returned != 0L) Line("Budget credits", money(returned))
                        if (other != 0L) Line("Other cash movements", money(other))
                        Line("Paid from budget", money(-used))
                    }
                    MoneyTotal("Carry-over", home.position.pending[date] ?: 0L)
                    Text("Across all balances", style = MaterialTheme.typography.titleMedium)
                    Line("Personal spending", money(totals.net))
                    Line("Money out", money(totals.outflow))
                    Line("Transfers", money(totals.transfer))
                    if (purchases.isNotEmpty()) {
                        Text("Latest activity", style = MaterialTheme.typography.titleMedium)
                        purchases.forEach { row ->
                            com.ggervzsss.gasta.app.activity.ActivityRow(row, home.position) {
                                acknowledge()
                                history()
                            }
                        }
                        TextButton({ acknowledge(); history() }) { Text("All activity") }
                    }
                }
                Primary("Set today’s budget", click = ::acknowledge)
            }
        }
    }
}
