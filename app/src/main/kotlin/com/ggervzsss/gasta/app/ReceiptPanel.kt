package com.ggervzsss.gasta.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import com.ggervzsss.gasta.app.design.LoadingStatus
import com.ggervzsss.gasta.app.home.title
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.entry.Part
import com.ggervzsss.gasta.app.entry.Role
import com.ggervzsss.gasta.app.presets.CategoryPicker
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private fun Purchase.plan(): Plan {
    val first = sources.keys.firstOrNull()
    return Plan(first, sources.filterKeys { it != first }.mapValues { it.value.decimal() },
        borrowed.map { Part(Role.Borrow, it.person, it.cents.decimal(), it.id) } +
        advanced.map { Part(Role.Advance, it.person, it.cents.decimal(), it.id) } +
        contributions.map { Part(Role.Contribution, it.person, it.cents.decimal(), it.id) })
}

@Composable
fun ReceiptPanel(model: GastaModel, home: Dashboard, id: String, masked: Boolean, busy: Boolean,
    dismiss: () -> Unit, reveal: () -> Unit,
) {
    var inspect by rememberSaveable(id) { mutableStateOf<String?>(null) }
    inspect?.let { next ->
        key(next) { ReceiptPanel(model, home, next, masked, busy, { inspect = null }, reveal) }
        return
    }
    var row by remember(id) { mutableStateOf<Posted?>(null) }
    var mode by rememberSaveable(id) { mutableStateOf("") }
    val p = home.position
    var missing by remember(id) { mutableStateOf(false) }
    LedgerRead(home.cursor.revision, id) {
        row = model.store.detail(id)
        missing = row == null
    }
    val item = row
    if (item == null) {
        Panel(if (missing) "Entry unavailable" else "Transaction", dismiss) {
            if (missing) Text("Review Changes in History for earlier versions.")
            else LoadingStatus("Opening receipt")
        }
        return
    }
    val entry = item.entry
    val a = entry.action
    val purchase = a as? Purchase
    var related by remember(id) { mutableStateOf<List<Posted>>(emptyList()) }
    LedgerRead(home.cursor.revision,id,masked) {
        if (masked) return@LedgerRead
        val debts = p.debts.filterValues { it.origin == id }.keys
        related = (debts + id).flatMap { model.store.dependents(it) }
            .filter { it.entry.action is Repay || it.entry.action is Refund || it.entry.action is CloseDebt || it.entry.action is Settlement }
            .distinctBy { it.entry.id }.sortedByDescending { it.entry.at }
    }
    val title = item.title(p)
    val zone = LocalDateTime.parse(entry.localTime).format(DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm a"))
    var preview by remember { mutableStateOf<Command?>(null) }
    var outcome by remember { mutableStateOf<Commit?>(null) }
    var reconciliation by remember { mutableStateOf<ClosedDayChange?>(null) }
    fun stage(command: Command) {
        model.launchChecked {
            val result = model.store.preview(command)
            outcome = result
            preview = command
        }
    }
    fun review(command: Command) {
        val change = home.closedChange(command, entry)
        if (change != null && (change.needed > 0 || change.allocate > 0)) reconciliation = change
        else stage(command)
    }
    @Composable fun confirmation() {
        if (preview == null || outcome == null) return
        val command = preview!!
        Panel(command.reason, { preview = null; if (mode == "Remove") mode = "" }) {
            Text(title)
            Text(zone)
            command.replace.find { it.id == entry.id && it.at != entry.at }?.let { replacement ->
                Text("Revised time · " + replacement.localTime.replace('T',' ') + " · " + replacement.zone)
                Line("Revised budget day", replacement.day)
            }
            ChangedBalances(home, outcome!!)
            command.add.mapNotNull { it.action as? Refund }.forEach {
                Line("Received",money(it.cents))
                Line("Your refund",money(it.mine))
                Line("Other participants",money(it.others.values.total()))
            }
            if (purchase != null && mode != "Refund")
                Line("Personal spending", money(purchase.personal) + " → " + money((command.replace.firstOrNull()?.action as? Purchase)?.personal ?: 0L))
            if (mode == "Remove") Text("This removes the entry from totals and keeps its correction history. No real money moves.")
            Primary("Confirm", !busy) { model.submit(command, dismiss) }
            TextButton({ preview = null; if (mode == "Remove") mode = "" }) { Text("Go back") }
        }
    }
    val close = { if (mode.isEmpty()) dismiss() else mode = "" }
    Panel(mode.ifEmpty { title }, close) {
        Text(zone + " · " + entry.zone)
        Line("Budget day", entry.day)
        if (masked) {
            Text("Amounts hidden")
            Primary("View amounts and actions", click = reveal)
            return@Panel
        }
        when (mode) {
            "Changes" -> {
                var changes by remember { mutableStateOf<List<com.ggervzsss.gasta.ledger.Record>>(emptyList()) }
                LedgerRead(id) { changes = model.store.changes(id) }
                changes.forEach { record ->
                    val revision = record.command
                    Text(revision.reason.ifBlank { "Original entry" }, style = MaterialTheme.typography.titleMedium)
                    val old = (revision.add + revision.replace).find { it.id == id }
                    old?.let { EntryVersion(p,it) }
                }
            }
            "Edit expense" -> if (purchase != null) {
                var amount by rememberSaveable { mutableStateOf(purchase.cents.decimal()) }
                var note by rememberSaveable { mutableStateOf(entry.note) }
                var plan by rememberSaveable(stateSaver = com.ggervzsss.gasta.app.entry.planSaver) { mutableStateOf(purchase.plan()) }
                var category by rememberSaveable { mutableStateOf(purchase.category) }
                var choosing by rememberSaveable { mutableStateOf(false) }
                var changeSource by rememberSaveable { mutableStateOf(false) }
                var changeTime by rememberSaveable { mutableStateOf(false) }
                var at by rememberSaveable { mutableLongStateOf(entry.at) }
                val changed = if (entry.at == at) entry else Entry(entry.action, at, ZoneId.systemDefault().id, entry.id, entry.note)
                Choice("Purchase time", changed.localTime.replace('T', ' ') + " · " + changed.zone) { changeTime = true }
                if (changeTime) com.ggervzsss.gasta.app.entry.TimePanel(at, model.clock.millis(), { changeTime = false }) {
                    at = it
                    changeTime = false
                }
                Input("Amount (₱)", amount, { amount = it }, true)
                Input("Note", note, { note = it })
                Choice("Category", p.catalog.category(category)?.name ?: "General") { choosing = true }
                if (choosing) CategoryPicker(p.catalog, emptyList(), category, { category = it; choosing = false }, { choosing = false })
                val cents = amount.cents() ?: 0
                Choice("Pay from", plan.primary?.let { p.label(it) } ?: "Other") { changeSource = true }
                if (changeSource) PlanPanel(p.copy(cashDay = changed.day), cents, plan, { changeSource = false }, historical = true) { plan = it; changeSource = false }
                Primary("Review changes", cents > 0) {
                    model.launchChecked {
                        val adjusted = plan.purchase(cents, category)
                        val reserved = minOf(purchase.reservedCents, adjusted.sources[CASH] ?: 0)
                        val revised = adjusted.copy(billCycle = purchase.billCycle, preset = purchase.preset,
                            reserve = purchase.reserve.takeIf { reserved > 0 }, reservedCents = reserved,
                            supplementConfirmed = purchase.supplementConfirmed,
                            categorySnapshot = if (category == purchase.category) purchase.categorySnapshot else p.catalog.category(category))
                        review(home.command(replace = listOf(changed.copy(action = revised, note = note.trim())), reason = "Edit expense"))
                    }
                }
            }
            "Refund" -> if (purchase != null) {
                var amount by rememberSaveable { mutableStateOf("") }
                var destination by rememberSaveable { mutableStateOf<String?>(null) }
                val cents = amount.cents() ?: 0
                val shares = purchase.advanced + purchase.contributions
                val others = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
                var allocation by rememberSaveable { mutableStateOf(if (shares.isEmpty()) "My share" else "") }
                var recipient by rememberSaveable { mutableStateOf<String?>(null) }
                Input("Received (₱)", amount, {
                    amount = it
                    if (allocation == "Someone else’s share") recipient?.let { id -> others[id] = it }
                }, true)
                if (shares.isNotEmpty()) {
                    Text("Whose part of the purchase was refunded?")
                    listOf("My share","Someone else’s share","Split refund").forEach { label ->
                        Choice(label,selected = allocation == label) {
                            if (allocation != label) {
                                allocation = label
                                others.clear()
                                recipient = null
                            }
                        }
                    }
                    if (allocation == "Someone else’s share") {
                        shares.forEach { person ->
                            Choice(person.person,money(person.cents),recipient == person.id) {
                                recipient = person.id
                                others.clear()
                                others[person.id] = amount
                            }
                        }
                    }
                    if (allocation == "Split refund") {
                        Text("Enter other people’s portions. The remainder is yours.")
                        TextButton({
                            val parts = proportional(cents, listOf(purchase.personal) + shares.map { it.cents })
                            shares.forEachIndexed { i, person -> others[person.id] = parts[i + 1].decimal() }
                        },enabled = cents > 0 && cents <= purchase.cents) { Text("Split proportionally") }
                        shares.forEach { person ->
                            Input(person.person, others[person.id].orEmpty(), { others[person.id] = it }, true)
                        }
                    }
                }
                val amounts = others.filterValues { it.isNotBlank() }.mapValues { it.value.cents() ?: -1L }
                val mine = runCatching { Math.subtractExact(cents, amounts.values.total()) }.getOrNull()
                if (mine != null) Line("My refund", money(mine))
                Text("Received in")
                BalancePicker(p, destination, { destination = it })
                val assigned = allocation.isNotEmpty() && (allocation != "Someone else’s share" || (recipient != null && mine == 0L))
                Primary("Review refund", assigned && destination != null && cents > 0 && mine != null && mine >= 0 && amounts.values.none { it < 0 }) {
                    val refund = Refund(id, destination!!, cents, mine!!, amounts.filterValues { it > 0 })
                    review(home.command(add = listOf(model.entry(refund)), reason = "Record refund"))
                }
            }
            else -> {
                if (purchase != null) {
                    Line("Receipt", money(purchase.cents))
                    Line("My share", money(purchase.personal))
                    Line("Category", purchase.categorySnapshot?.name ?: p.catalog.category(purchase.category)?.name ?: "General")
                    purchase.borrowed.forEach { Line("Borrowed from " + it.person, money(it.cents)) }
                    purchase.contributions.forEach { Line(it.person + " contributed", money(it.cents)) }
                    purchase.advanced.forEach { Line("Advanced to " + it.person, money(it.cents)) }
                    (purchase.borrowed + purchase.advanced).forEach { person ->
                        p.debts[person.id]?.let { debt ->
                            Line("Outstanding · " + person.person,money(debt.due))
                        }
                    }
                    val refunds = related.mapNotNull { it.entry.action as? Refund }
                    if (refunds.isNotEmpty()) Line("Refunded so far",money(refunds.map { it.cents }.total()))
                }
                when (a) {
                    is Refund -> {
                        Line("Your refund",money(a.mine))
                        Line("Other participants",money(a.others.values.total()))
                    }
                    is Repay -> {
                        p.debts[a.loan]?.let { Text(it.person) }
                        Line("Principal",money(a.principal))
                        if (a.interest != 0L) Line("Interest",money(a.interest))
                        if (a.link != null) Text("Linked movement · unlinking keeps the original transfer.")
                        else if (a.account == null) Text("Record only · no tracked money moved.")
                    }
                    is Loan -> Line("Principal",money(a.cents))
                    is CloseDebt -> Line(if (a.gift) "Gift" else "Loss",money(a.cents))
                    is Hold -> Line("Set aside",money(a.cents))
                    is Refill -> Line("Added to reserve",money(a.cents))
                    is Release -> Text(a.cents?.let(::money) ?: "Released the remaining amount")
                    is Claim -> Line("From budget day",a.fromDay)
                    else -> Unit
                }
                item.effect.changes.forEach { (key, value) -> Line(p.label(key), money(value)) }
                if (entry.note.isNotBlank() && title != entry.note) Text(entry.note)
                if (purchase != null) {
                    Choice("Edit expense") { mode = "Edit expense" }
                    Choice("Record refund") { mode = "Refund" }
                }
                if (related.isNotEmpty()) {
                    Text("Linked activity",style = MaterialTheme.typography.titleMedium)
                    Text("Review these entries before reversing their source.")
                    related.forEach { child ->
                        Choice(child.title(p),child.entry.day) { inspect = child.entry.id }
                    }
                }
                if (a !is OpenAccount && a !is Claim && a !is Start && a !is UpdateAccount) Choice("Remove entry") {
                    mode = "Remove"
                    review(home.command(remove = listOf(id), reason = "Remove entry"))
                }
                TextButton({ mode = "Changes" }) { Text("Changes") }
            }
        }
    }
    confirmation()
    reconciliation?.let {
        ClosedDayPanel(model, home, it, { reconciliation = null }) { cmd ->
            reconciliation = null
            stage(cmd)
        }
    }
}
