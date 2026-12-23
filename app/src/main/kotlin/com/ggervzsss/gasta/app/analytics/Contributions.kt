package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.saveable.listSaver
import com.ggervzsss.gasta.app.home.ActivityRow

internal data class Selection(
    val title: String,
    val period: Period,
    val line: ReportLine,
    val category: String? = null,
) {
    fun portion(row: Posted): Long? = when {
        category != null && (row.spendingCategory() as? SpendingCategory.Custom)?.id != category -> null
        line == ReportLine.Source -> row.effect.changes[period.account]
        else -> line.contribution(row)
    }
}

internal val selectionSaver = listSaver<Selection?, String>(
    save = { item ->
        if (item == null) emptyList() else with(item) {
            listOf(title, period.from, period.through, period.account.orEmpty(), line.name, category.orEmpty())
        }
    },
    restore = { s -> if (s.isEmpty()) null else Selection(s[0], Period(s[1], s[2], s[3].ifBlank { null }),
        ReportLine.valueOf(s[4]), s[5].ifBlank { null }) },
)

@Composable
internal fun Contributions(
    model: GastaModel, home: Dashboard, selection: Selection, back: () -> Unit, details: (String) -> Unit,
) {
    val period = selection.period
    var source by remember(home.cursor.revision, selection) { mutableStateOf<SourceTotals?>(null) }
    var rows by remember(home.cursor.revision, selection) { mutableStateOf<List<Posted>?>(null) }
    var further by remember(home.cursor.revision, selection) { mutableStateOf(false) }
    var offset by remember(home.cursor.revision, selection) { mutableIntStateOf(0) }
    var request by remember(home.cursor.revision, selection) { mutableIntStateOf(0) }
    LedgerRead(home.cursor.revision, selection, request) {
        if (period.account != null && request == 0) {
            source = model.store.report(period).sources[period.account]
        }
        val matches = mutableListOf<Posted>()
        var index = request
        var page: List<Posted>
        do {
            page = model.store.read(period, 100, index)
            matches += page.filter { selection.portion(it) != null }
            index += page.size
        } while (page.size == 100 && matches.size < 50)
        rows = rows.orEmpty() + matches
        offset = index
        further = page.size == 100
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        Top(selection.title, back)
        val loaded = rows
        if (loaded == null) LoadingStatus("Finding receipts")
        else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(period.range(), style = MaterialTheme.typography.bodySmall)
                    if (source != null || !further && loaded.isNotEmpty()) {
                        val amount = source?.movement ?: loaded.mapNotNull(selection::portion).total()
                        Text(money(amount), style = MaterialTheme.typography.headlineMedium,
                            color = LocalGastaColors.current.amount)
                        Text(when (selection.line) {
                            ReportLine.Source -> "Net movement including transfers"
                            ReportLine.Movements -> "Net change excluding transfers"
                            ReportLine.Net -> "My share after refunds"
                            ReportLine.Gross, ReportLine.General -> "My share before refunds"
                            else -> selection.title + " · " + loaded.size + if (loaded.size == 1) " receipt" else " receipts"
                        }, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                }
                source?.let { s ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                        if (s.opening > 0) Line("Opening · excluded", money(s.opening))
                        Line("Purchases paid", money(s.purchasePayments))
                        Line("Transfers in", money(s.transferredIn))
                        Line("Transfers out", money(s.transferredOut))
                        Line("Money in", money(s.inflow))
                        Line("Money out", money(s.outflow))
                    }
                }
                HorizontalDivider(color = LocalGastaColors.current.hairline)
            }
            if (loaded.isEmpty()) item {
                StatusMessage(R.drawable.art_receipt, "No matching entries", "Try another period.")
            }
            items(loaded, key = { it.entry.id }) { row ->
                ActivityRow(row, home.position, false, account = period.account) { details(row.entry.id) }
                val portion = selection.portion(row)
                if (portion != null && selection.line !in setOf(ReportLine.Movements, ReportLine.Source)) {
                    val caption = when (selection.line) {
                        ReportLine.Net -> if (portion < 0) "My refund" else "My share"
                        ReportLine.Gross, ReportLine.General -> "My share"
                        else -> selection.title
                    }
                    Text(caption + " · " + money(portion), Modifier.fillMaxWidth(), textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(LocalDate.parse(row.entry.day).format(fullDate), style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(Modifier.padding(top = 9.dp), color = LocalGastaColors.current.hairline)
            }
            if (further) item {
                TextButton({ request = offset }, Modifier.fillMaxWidth(), enabled = offset > request) {
                    Text("Earlier entries")
                }
            }
        }
    }
}
