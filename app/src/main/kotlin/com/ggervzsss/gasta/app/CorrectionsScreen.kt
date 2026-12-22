package com.ggervzsss.gasta.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.home.title
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.ledger.Record
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Reversed entries are available through the journal, outside the money log and spending totals. */
@Composable
fun CorrectionsScreen(home: Dashboard,model: GastaModel,back: () -> Unit) {
    var rows by remember(home.cursor.revision) { mutableStateOf<List<Record>>(emptyList()) }
    var before by remember(home.cursor.revision) { mutableLongStateOf(Long.MAX_VALUE) }
    var more by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val format = remember { DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm a").withZone(ZoneId.systemDefault()) }
    LedgerRead(before,home.cursor.revision) {
        loading = true
        try {
            val page = model.store.corrections(before)
            rows = rows + page
            more = page.size == 30
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { model.showError(e) }
        finally { loading = false }
    }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
        Top("Changes",back)
        Text("Corrections and reversals across all dates. Removed entries stay out of your totals.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp),contentPadding = PaddingValues(vertical = 12.dp)) {
            if (rows.isEmpty() && !loading) item { Text("No changes recorded yet.") }
            items(rows,key = { it.command.id }) { record ->
                val command = record.command
                val time = format.format(Instant.ofEpochMilli(record.committedAt))
                Text(command.reason,style = MaterialTheme.typography.titleMedium)
                Text(time,style = MaterialTheme.typography.bodySmall)
                command.remove.forEachIndexed { i,id ->
                    Choice(if (command.remove.size == 1) "Removed entry" else "Removed entry ${i+1}", "See earlier versions") {
                        selected = id
                    }
                }
                command.replace.forEach { entry ->
                    Choice(Posted(entry,0,Effect()).title(home.position),entry.day) { selected = entry.id }
                }
                command.add.forEach { entry ->
                    Choice("Added · " + Posted(entry,0,Effect()).title(home.position),entry.day) { selected = entry.id }
                }
            }
            if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (!loading && more) item {
                TextButton({ before = rows.last().command.revision + 1 }) { Text("Earlier changes") }
            }
        }
    }
    selected?.let { id ->
        var versions by remember(id) { mutableStateOf<List<Record>>(emptyList()) }
        LedgerRead(id) { versions = model.store.changes(id) }
        Panel("Entry history",{ selected = null }) {
            versions.forEach { record ->
                val c = record.command
                Text(c.reason.ifBlank { "Original entry" },style = MaterialTheme.typography.titleMedium)
                Text(format.format(Instant.ofEpochMilli(record.committedAt)))
                val entry = (c.add + c.replace).find { it.id == id }
                if (entry == null) Text("Removed from activity")
                else EntryVersion(home.position,entry)
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun EntryVersion(position: Position,entry: Entry) {
    Text(Posted(entry,0,Effect()).title(position))
    Line("Budget day",entry.day)
    when (val a = entry.action) {
        is Purchase -> {
            Line("Receipt",money(a.cents))
            Line("Personal spending",money(a.personal))
            Line("Category",a.categorySnapshot?.name ?: position.catalog.category(a.category)?.name ?: "General")
            a.sources.forEach { (key,amount) -> Line(position.label(key),money(amount)) }
            a.borrowed.forEach { Line("Borrowed from " + it.person,money(it.cents)) }
            a.advanced.forEach { Line("Advanced to " + it.person,money(it.cents)) }
            a.contributions.forEach { Line("Contributed by " + it.person,money(it.cents)) }
        }
        is Repay -> {
            Line("Principal",money(a.principal))
            Line("Interest",money(a.interest))
        }
        is Move -> a.sources.forEach { (id,value) -> Line(position.label(id) + " → " + position.label(a.destination),money(value)) }
        is Claim -> Line("From " + a.fromDay,money(a.cents))
        is External -> Line(position.label(a.account),money(a.cents))
        is Refund -> Line("Received",money(a.cents))
        is Loan -> Line("Principal",money(a.cents))
        is Start -> {
            Line("New cash",money(a.fresh))
            a.sources.forEach { (key,amount) -> Line(position.label(key),money(amount)) }
        }
        is OpenAccount -> Line("Opening balance",money(a.cents))
        is OpenSheet -> Line(a.title,money(a.cents))
        is Group -> Text(a.title)
        is GroupRefund -> Line("Group refund", money(a.cents))
        is GroupBuy -> Line("Group purchase",money(a.cents))
        is Settlement -> Line("Settlement",money(a.cents))
        is Hold -> Line(a.purpose,money(a.cents))
        is Refill -> Line("Added",money(a.cents))
        is Release -> Text(a.cents?.let(::money) ?: "Released all")
        is CloseDebt -> Line(if (a.gift) "Gift" else "Loss",money(a.cents))
        else -> Unit
    }
    if (entry.note.isNotBlank() && entry.action !is Purchase) Text(entry.note)
}
