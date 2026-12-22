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

private inline fun <reified T> draftItems() = Saver<SnapshotStateList<T>, String>(
    save = { Json.encodeToString(it.toList()) },
    restore = { Json.decodeFromString<List<T>>(it).toMutableStateList() },
)

private val settlementSaver = Saver<Suggestion?, String>(
    save = { it?.let { pair -> Json.encodeToString(listOf(pair.from, pair.to, pair.cents.toString())) } },
    restore = {
        val (from, to, amount) = Json.decodeFromString<List<String>>(it)
        Suggestion(from, to, amount.toLong())
    },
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

@Composable
fun GroupsScreen(home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val pos = home.position
    val active = pos.groups[selected]
    val close = { selected = null }
    BackHandler(active != null, onBack = close)
    if (active != null) {
        GroupPage(selected!!, active, home, model, busy, close)
        return
    }
    Page("Groups", back, { TextButton({ adding = true }) { Text("New") } }) {
        if (pos.groups.isEmpty()) Choice("Create a group", "Split shared costs and record repayments") { adding = true }
        pos.groups.entries.sortedBy { it.value.definition.archived }.forEach { (id, book) ->
            Choice(book.definition.title, (if (book.definition.archived) "Archived" else "${book.members.size} people") + " · " + money(book.total)) { selected = id }
        }
    }
    if (adding) Panel("New group", { adding = false }) {
        var name by rememberSaveable { mutableStateOf("") }
        var others by rememberSaveable { mutableStateOf("") }
        var include by rememberSaveable { mutableStateOf(true) }
        Input("Group name", name, { name = it })
        Input("Names separated by commas", others, { others = it })
        FilterChip(include, { include = !include }, { Text("Include me") })
        val names = others.split(',').map { it.trim() }.filter { it.isNotBlank() }
        Primary("Create group", !busy && name.isNotBlank() && names.size >= if (include) 1 else 2) {
            val members = (if (include) listOf(Member("Me", true)) else emptyList()) + names.map { Member(it) }
            val entry = model.entry(Group(name, members))
            model.submit(home.command(add = listOf(entry))) { adding = false; selected = entry.id }
        }
    }
}

@Composable
private fun GroupPage(id: String, book: GroupBook, home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit) {
    val group = book.definition
    val names = group.members.associate { it.id to it.name }
    val owner = group.members.find { it.owner }?.id
    val balances = book.balances()
    var purchase by rememberSaveable { mutableStateOf(false) }
    var payment by rememberSaveable(stateSaver = settlementSaver) { mutableStateOf<Suggestion?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var inspect by rememberSaveable { mutableStateOf<String?>(null) }
    Page(group.title, back, { TextButton({ editing = true }) { Text("Edit") } }) {
        Line("Group spending", money(book.total))
        val shares = book.share()
        balances.forEach { (member, net) ->
            Text(names.getValue(member), style = MaterialTheme.typography.titleMedium)
            Line("Share", money(shares.getValue(member)))
            Line(if (net < 0) "Owes" else if (net > 0) "Is owed" else "Settled", money(kotlin.math.abs(net)))
        }
        if (!group.archived) {
            Primary("Record group expense") { purchase = true }
            book.suggestions().forEach { pair ->
                Choice("${names[pair.from]} → ${names[pair.to]}", "Settle " + money(pair.cents)) { payment = pair }
            }
        }
        Text("History", style = MaterialTheme.typography.titleMedium)
        book.purchases.forEach { (key, buy) ->
            Choice("${names[buy.payer]} paid " + money(buy.cents), "Group expense") { inspect = key }
        }
        book.settlements.forEach { (key, s) ->
            val mode = s.account?.let(home.position::label) ?: if (s.link != null) "Linked" else "Record only"
            Choice("${names[s.from]} → ${names[s.to]}", money(s.cents) + " · " + mode) { removing = key }
        }
        Choice(if (group.archived) "Restore group" else "Archive group") {
            model.launchChecked {
                val old = requireNotNull(model.store.detail(id))
                model.submit(home.command(replace = listOf(old.entry.copy(action = group.copy(archived = !group.archived))), reason = "Update group"), back)
            }
        }
    }
    if (editing) Panel("Edit group", { editing = false }) {
        var title by rememberSaveable { mutableStateOf(group.title) }
        val people = rememberSaveable(saver = draftItems<Member>()) { mutableStateListOf<Member>().apply { addAll(group.members) } }
        val unused = book.purchases.isEmpty() && book.settlements.isEmpty()
        Input("Name", title, { title = it })
        people.forEachIndexed { index, member ->
            Input(if (member.owner) "My name" else "Member ${index+1}",member.name,{ people[index] = member.copy(name = it) })
            if (unused && !member.owner && people.size > 2)
                TextButton({ people.removeAt(index) }) { Text("Remove member") }
        }
        if (unused) TextButton({ people.add(Member("")) }) { Text("Add member") }
        else Text("Names can change. Membership stays fixed so recorded shares remain the same.")
        Primary("Save group", !busy && title.isNotBlank() && people.all { it.name.isNotBlank() }) {
            val updated = group.copy(title = title.trim(), members = people.toList())
            model.launchChecked {
                val old = requireNotNull(model.store.detail(id))
                val cmd = home.command(replace = listOf(old.entry.copy(action = updated)),reason = "Edit group")
                model.submit(cmd) { editing = false }
            }
        }
    }
    inspect?.let { key ->
        val buy = book.purchases[key] ?: return@let
        var original by remember { mutableStateOf<Entry?>(null) }
        LedgerRead(key) { original = model.store.detail(key)?.entry }
        original?.let { old ->
            var amount by rememberSaveable { mutableStateOf(buy.cents.decimal()) }
            var note by rememberSaveable { mutableStateOf(old.note) }
            var payer by rememberSaveable { mutableStateOf(buy.payer) }
            Panel("Group expense",{ inspect = null }) {
                Text(old.day)
                Input("Amount (₱)",amount,{ amount = it },true)
                Input("Note",note,{ note = it })
                Text("Paid by")
                names.forEach { (member, name) -> Choice(name,selected = payer == member) { payer = member } }
                val cents = amount.cents() ?: 0L
                if (!group.archived) Primary("Save changes",!busy && cents > 0) {
                    val updated = old.copy(note = note,action = buy.copy(cents = cents,payer = payer))
                    model.submit(home.command(replace = listOf(updated),reason = "Edit group expense")) { inspect = null }
                }
                TextButton({ inspect = null; removing = key }) { Text("Remove group expense") }
            }
        }
    }
    if (purchase) Panel("Group expense", { purchase = false }) {
        var payer by rememberSaveable { mutableStateOf<String?>(null) }
        var raw by rememberSaveable { mutableStateOf("") }
        var note by rememberSaveable { mutableStateOf("") }
        Input("Amount (₱)", raw, { raw = it }, true)
        Input("Description", note, { note = it })
        Text("Who paid?")
        names.forEach { (key, name) -> Choice(name, selected = key == payer) { payer = key } }
        val cents = raw.cents() ?: 0L
        Primary("Record in group", !busy && payer != null && cents > 0L) {
            model.submit(home.command(add = listOf(model.entry(GroupBuy(id, payer!!, cents), note)))) { purchase = false }
        }
    }
    payment?.let { pair ->
        var amount by rememberSaveable { mutableStateOf(pair.cents.decimal()) }
        var mode by rememberSaveable { mutableStateOf("Record only") }
        var target by rememberSaveable { mutableStateOf<String?>(null) }
        val cents = amount.cents() ?: 0
        Panel("${names[pair.from]} → ${names[pair.to]}", { payment = null }) {
            Input(if (owner == pair.from) "Amount paid (₱)" else "Amount received (₱)", amount, { amount = it; target = null }, true)
            if (owner == pair.from || owner == pair.to) {
                listOf("Record only", "New movement", "Link existing").forEach { option ->
                    Choice(option, selected = mode == option) { mode = option; target = null }
                }
                if (mode == "New movement") BalancePicker(home.position, target, { target = it })
                if (mode == "Link existing") {
                    MovementPicker(home, model, if (owner == pair.from) -cents else cents, target) { target = it }
                }
            }
            Primary("Settle", !busy && cents in 1..pair.cents && (mode == "Record only" || target != null)) {
                val action = Settlement(id, pair.from, pair.to, cents, target.takeIf { mode == "New movement" }, target.takeIf { mode == "Link existing" })
                model.submit(home.command(add = listOf(model.entry(action)))) { payment = null }
            }
        }
    }
    removing?.let { key ->
        if (key in book.settlements) {
            ReceiptPanel(model, home, key, false, busy, { removing = null }, {})
        } else Panel("Undo group entry?", { removing = null }) {
            Text("Review any settlements that depend on this purchase first.")
            Primary("Confirm undo", !busy) { model.submit(home.command(remove = listOf(key), reason = "Undo group entry")) { removing = null } }
        }
    }
}
