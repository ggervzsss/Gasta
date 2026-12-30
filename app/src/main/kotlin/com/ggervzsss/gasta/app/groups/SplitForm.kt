package com.ggervzsss.gasta.app.groups

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

// Equal shares depend only on membership. The amount strings can still hold
// a previous exact split, and a live Compose map's key view has its own identity.
internal fun Map<String, String>.splitChanged(initial: Map<String, String>, exact: Boolean): Boolean =
    size != initial.size || initial.any { (id, amount) -> id !in this || exact && this[id] != amount }

@Composable
internal fun SplitForm(
    book: GroupBook, amount: Long, custom: Boolean, initial: Map<String, String>, close: () -> Unit,
    payment: Boolean = false, apply: (Boolean, Map<String, String>) -> Unit,
) {
    var exact by rememberSaveable { mutableStateOf(custom) }
    val fields = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>().apply { putAll(initial) } }
    var seeded by rememberSaveable { mutableStateOf(custom) }
    val even = runCatching { book.definition.split(amount, fields.keys) }.getOrNull()
    val portions = if (exact) fields.mapValues { it.value.cents() ?: 0L } else even.orEmpty()
    val total = runCatching { portions.values.total() }.getOrNull()
    Panel(if (payment) "Paid by" else "Split expense", close) {
        val finish = sheetFinish()
        ProtectSheetChanges(exact != custom || fields.splitChanged(initial, exact))
        Line("Total amount", money(amount))
        OptionStrip(if (payment) listOf("One person", "Several people") else listOf("Equally", "Exact amounts"), if (exact) 1 else 0) { index ->
            if (index == 1 && !seeded) {
                even?.forEach { (id, value) -> fields[id] = value.decimal() }
                seeded = true
            }
            exact = index == 1
        }
        if (payment && !exact) {
            book.members.forEach { member ->
                Choice(member.name, selected = initial.size == 1 && member.id in initial,
                    leading = { PersonInitial(member.name, member.owner) }) {
                    finish { apply(false, mapOf(member.id to amount.decimal())) }
                }
            }
            return@Panel
        }
        if (payment) Text("Enter what each person paid at checkout.")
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
        if (payment && total != null) Line("Left to assign", money(amount - total))
        Primary(if (payment) "Apply payments" else "Apply split", (!payment || fields.size > 1) && amount > 0 && total == amount && portions.values.all { it > 0L }) {
            finish { apply(exact, portions.mapValues { it.value.decimal() }) }
        }
    }
}
