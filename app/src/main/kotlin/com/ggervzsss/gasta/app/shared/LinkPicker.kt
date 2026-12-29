package com.ggervzsss.gasta.app.shared

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.activity.*
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.delay

@Composable
internal fun LinkPicker(
    home: Dashboard, model: GastaModel, close: () -> Unit, contributions: Boolean = false,
    amount: Long? = null, select: (Posted) -> Unit,
) {
    var incoming by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val pos = home.position
    val snapshot = readSnapshot<List<Posted>>(home, incoming to amount, query to offset) {
        if (query.isNotEmpty()) delay(180)
        val search = query.trim()
        model.store.linkCandidates(incoming, amount, offset) { row ->
            search.isEmpty() || (row.entry.note + " " + row.activityTitle(pos, null) + " " +
                row.effect.changes.keys.joinToString { pos.label(it) } + " " + money(row.effect.inflow + row.effect.outflow))
                .contains(search, true)
        }
    }
    Panel("Link existing", close) {
        Box {
            SearchField(query, "Search transactions") { query = it; offset = 0 }
            if (!snapshot.failed && !snapshot.current) PendingRead()
        }
        if (snapshot.failed) snapshot.Status()
        if (contributions) OptionStrip(listOf("Expenses", "Contributions"), if (incoming) 1 else 0) {
            incoming = it == 1; offset = 0
        }
        Text(if (incoming) "Choose a deposit received for this note." else
            "Only unused purchases paid directly from your balances appear here.",
            style = MaterialTheme.typography.bodySmall)
        val page = snapshot.value
        if (page != null) {
            if (page.isEmpty() && snapshot.current) Text("No matching transactions.")
            page.take(20).forEach { row ->
                val source = row.effect.changes.keys.joinToString { pos.label(it) }
                ActionRow(row.activityArt(pos), row.activityTitle(pos, null),
                    listOf(row.entry.note, source, timeLabel(row.entry.at)).filter { it.isNotBlank() }.joinToString(" · "),
                    money(if (incoming) row.effect.inflow else row.effect.outflow), enabled = snapshot.current) { select(row) }
            }
            Row {
                if (offset > 0) TextButton({ offset -= 20 }, enabled = snapshot.current) { Text("Newer entries") }
                if (page.size > 20) TextButton({ offset += 20 }, enabled = snapshot.current) { Text("Earlier entries") }
            }
        }
    }
}
