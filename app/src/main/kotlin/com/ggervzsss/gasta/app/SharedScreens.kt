package com.ggervzsss.gasta.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateList
import kotlinx.serialization.json.Json
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import com.ggervzsss.gasta.app.home.title
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.ledger.Group

internal inline fun <reified T> draftItems() = Saver<SnapshotStateList<T>, String>(
    save = { Json.encodeToString(it.toList()) },
    restore = { Json.decodeFromString<List<T>>(it).toMutableStateList() },
)

@Composable
fun SheetsScreen(home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val pos = home.position
    Page("Open Sheets", back, { TextButton({ editing = "" }) { Text("New") } }) {
        Text("Keep shared notes here. These amounts do not affect your balances.")
        if (pos.sheets.isEmpty()) Choice("Create a sheet") { editing = "" }
        pos.sheets.entries.sortedBy { it.value.archived }.forEach { (id, sheet) ->
            Choice(sheet.title, (if (sheet.archived) "Archived" else sheet.date ?: "Undated") + " · " + money(sheet.cents)) {
                editing = id
            }
        }
    }
    val id = editing ?: return
    val existing = pos.sheets[id]
    var name by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(existing?.date.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(existing?.category) }
    var select by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val people = rememberSaveable(saver = draftItems<Portion>()) { mutableStateListOf<Portion>().apply { addAll(existing?.portions ?: listOf(Portion("", "", 0))) } }
    val amounts = rememberSaveable(saver = draftItems<String>()) { mutableStateListOf<String>().apply { addAll(people.map { if (it.cents == 0L) "" else it.cents.decimal() }) } }
    fun save(sheet: OpenSheet) {
        model.launchChecked {
            val command = if (existing == null) home.command(add = listOf(model.entry(sheet)))
            else home.command(replace = listOf(requireNotNull(model.store.detail(id)).entry.copy(action = sheet)), reason = "Update sheet")
            model.submit(command) { editing = null }
        }
    }
    Panel(if (existing == null) "New sheet" else "Edit sheet", { editing = null }) {
        Input("Title", name, { name = it })
        Input("Optional date · YYYY-MM-DD", date, { date = it })
        Choice("Category", pos.catalog.category(category)?.name ?: "Optional") { select = true }
        if (select) CategoryPicker(pos.catalog, emptyList(), category, { category = it; select = false }, { select = false })
        people.forEachIndexed { i, person ->
            HorizontalDivider()
            Input("Paid by", person.person, { people[i] = person.copy(person = it) })
            Input("Source label", person.source, { people[i] = person.copy(source = it) })
            Input("Portion (₱)", amounts[i], { amounts[i] = it; people[i] = person.copy(cents = it.cents() ?: 0L) }, true)
            if (people.size > 1) TextButton({ people.removeAt(i); amounts.removeAt(i) }) { Text("Remove portion") }
        }
        TextButton({ people.add(Portion("", "", 0)); amounts.add("") }) { Text("Add portion") }
        val total = runCatching { people.map { it.cents }.total() }.getOrNull()
        if (total != null) Line("Total", money(total))
        Primary("Save sheet", !busy && total != null && name.isNotBlank() && people.all { it.person.isNotBlank() && it.source.isNotBlank() && it.cents > 0 }) {
            save(OpenSheet(name, people.toList(), date.ifBlank { null }, category, existing?.archived ?: false))
        }
        if (existing != null) {
            Choice(if (existing.archived) "Restore" else "Archive") { save(existing.copy(archived = !existing.archived)) }
            TextButton({
                if (deleting) model.submit(home.command(remove = listOf(id), reason = "Delete sheet")) { editing = null }
                else deleting = true
            }) { Text(if (deleting) "Confirm delete" else "Delete sheet") }
        }
    }
}
