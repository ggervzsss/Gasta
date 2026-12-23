package com.ggervzsss.gasta.app.groups

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.loans.PaymentTime
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

@Composable
internal fun ExpenseEditor(
    id: String, book: GroupBook, original: Entry?, home: Dashboard, model: GastaModel, busy: Boolean,
    close: () -> Unit, done: () -> Unit,
) {
    val old = original?.action as? GroupBuy
    var label by rememberSaveable { mutableStateOf(old?.label?.ifBlank { original.note }.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(if (old?.label.isNullOrBlank()) "" else original.note) }
    var raw by rememberSaveable { mutableStateOf(old?.cents?.decimal().orEmpty()) }
    var payer by rememberSaveable { mutableStateOf(old?.payer ?: book.owner ?: book.members.first().id) }
    var exact by rememberSaveable { mutableStateOf(old?.exact ?: false) }
    var at by rememberSaveable { mutableStateOf(original?.at) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var split by rememberSaveable { mutableStateOf(false) }
    var changedSplit by rememberSaveable { mutableStateOf(false) }
    val amounts = rememberSaveable(saver = stringMapSaver) {
        mutableStateMapOf<String, String>().apply {
            if (old == null) book.members.forEach { put(it.id, "") }
            else book.partsFor(original.id).forEach { (person, cents) -> put(person, cents.decimal()) }
        }
    }
    val cents = raw.cents() ?: 0L
    val legacy = old != null && old.parts.isEmpty() && !changedSplit
    val shares = remember(cents, amounts.toMap(), exact, legacy) {
        when {
            legacy -> emptyMap()
            exact -> amounts.mapValues { it.value.cents() ?: 0L }
            else -> runCatching { book.definition.split(cents, amounts.keys) }.getOrNull()
        }
    }
    val valid = legacy || (shares != null && shares.isNotEmpty() &&
        shares.values.all { it > 0 } && runCatching { shares.values.total() }.getOrNull() == cents)
    if (picking) Panel("Paid by", { picking = false }) {
        book.members.forEach { member ->
            Choice(member.name, selected = payer == member.id) { payer = member.id; picking = false }
        }
    } else if (split) SplitForm(book, cents, exact, amounts.toMap(), { split = false }) { custom, values ->
        exact = custom
        amounts.clear()
        amounts.putAll(values)
        changedSplit = true
        split = false
    } else Panel(if (old == null) "Group expense" else "Edit expense", close) {
        Text(book.definition.title)
        Input("Total amount (₱)", raw, { raw = it }, true)
        Input("Description", label, { label = it })
        Choice("Paid by", book.name(payer)) { picking = true }
        Choice("Split between", if (legacy) "Original members · Equal" else
            "${amounts.size} people · " + if (exact) "Exact" else "Equal") { split = true }
        if (cents > 0 && !valid) Text("Update the shares to match the total.", color = MaterialTheme.colorScheme.error)
        if (!legacy && valid && shares != null) {
            if (shares.values.distinct().size == 1) Line("Each person", money(shares.values.first()))
            else if (book.owner != null) Line("Your share", money(shares[book.owner] ?: 0L))
        }
        PaymentTime("Date and time", at, model) { at = it }
        Input("Note (optional)", note, { note = it })
        Text("Only this group changes. Your budget and accounts stay the same.", style = MaterialTheme.typography.bodySmall)
        Primary(if (old == null) "Save expense" else "Save changes", !busy && cents > 0 && valid && label.isNotBlank()) {
            val action = GroupBuy(id, payer, cents, requireNotNull(shares), exact, label.trim())
            val row = model.entry(action, note, at ?: model.clock.millis())
            val cmd = if (original == null) home.command(add = listOf(row)) else {
                val revised = if (row.at == original.at) original.copy(note = row.note, action = action) else row.copy(id = original.id)
                home.command(replace = listOf(revised), reason = "Edit group expense")
            }
            model.submit(cmd, done)
        }
    }
}

@Composable
private fun SplitForm(
    book: GroupBook, amount: Long, custom: Boolean, initial: Map<String, String>, close: () -> Unit,
    apply: (Boolean, Map<String, String>) -> Unit,
) {
    var exact by rememberSaveable { mutableStateOf(custom) }
    val fields = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>().apply { putAll(initial) } }
    val even = runCatching { book.definition.split(amount, fields.keys) }.getOrNull()
    val portions = if (exact) fields.mapValues { it.value.cents() ?: 0L } else even.orEmpty()
    val total = runCatching { portions.values.total() }.getOrNull()
    Panel("Split expense", close) {
        Line("Total amount", money(amount))
        OptionStrip(listOf("Equally", "Exact amounts"), if (exact) 1 else 0) { index ->
            if (index == 1 && !exact) even?.forEach { (id, value) -> fields[id] = value.decimal() }
            exact = index == 1
        }
        book.members.forEach { member ->
            val id = member.id
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(id in fields, { included ->
                    if (included) fields[id] = "" else fields.remove(id)
                }, Modifier.semantics { contentDescription = "Include " + member.name })
                if (exact && id in fields) Box(Modifier.weight(1f)) {
                    Input(member.name + " (₱)", fields[id].orEmpty(), { fields[id] = it }, true)
                } else Line(member.name, portions[id]?.let(::money) ?: "—")
            }
        }
        Line("Assigned", total?.let(::money) ?: "Check amounts")
        Primary("Apply split", amount > 0 && total == amount && portions.values.all { it > 0L }) {
            apply(exact, portions.mapValues { it.value.decimal() })
        }
    }
}
