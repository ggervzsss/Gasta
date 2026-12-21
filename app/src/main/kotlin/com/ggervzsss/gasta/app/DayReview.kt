package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.compose.ui.platform.LocalContext
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.flow.first

/** The receipt list is limited, totals are always computed over the complete previous day. */
@Composable
fun DayReview(model: GastaModel, home: Dashboard, eligible: Boolean, setup: () -> Unit, history: () -> Unit) {
    val date = home.cursor.lastStart ?: return
    if (date >= home.today || home.active) return
    val key = remember { stringPreferencesKey("last-reviewed-day") }
    val prefs = LocalContext.current.preferences
    val marker = home.cursor.generation + "/" + date
    var show by remember(marker) { mutableStateOf(false) }
    var report by remember(home.cursor.revision) { mutableStateOf<Report?>(null) }
    var purchases by remember(home.cursor.revision) { mutableStateOf<List<Posted>>(emptyList()) }
    LedgerRead(marker, eligible, home.cursor.revision) {
        if (eligible && prefs.data.first()[key] != marker) {
            val period = Period(date, date)
            report = model.store.report(period)
            purchases = model.store.read(period, 4)
            show = true
        }
    }
    val totals = report ?: return
    if (!eligible || !show) return
    fun acknowledge() {
        show = false
        model.launchChecked { prefs.edit { it[key] = marker } }
    }
    Panel("Day summary", ::acknowledge) {
        Text(date + " · closed at 4 AM Manila")
        Line("Personal spending", money(totals.spending))
        if (totals.refund != 0L) Line("Refunds", money(totals.refund))
        Line("Money out", money(totals.outflow))
        Line("Transfers", money(totals.transfer))
        Line("Left to assign", money(home.position.pending[date] ?: 0L))
        if (purchases.isNotEmpty()) {
            Text("Latest activity", style = MaterialTheme.typography.titleMedium)
            purchases.forEach { row ->
                com.ggervzsss.gasta.app.home.ActivityRow(row, home.position, false) {
                    acknowledge()
                    history()
                }
            }
            TextButton({ acknowledge(); history() }) { Text("All activity") }
        }
        Primary(if (home.position.pending.isEmpty()) "Set today’s budget" else "Assign leftover") {
            acknowledge()
            setup()
        }
    }
}
