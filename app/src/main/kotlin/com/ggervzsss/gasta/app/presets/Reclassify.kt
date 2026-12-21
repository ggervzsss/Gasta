package com.ggervzsss.gasta.app.presets

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*

/** Separate, dated, explicitly confirmed corrections. Never change preset assignments here. */
@Composable
internal fun Reclassify(
    model: GastaModel, home: Dashboard, category: Category, busy: Boolean,
    dismiss: () -> Unit, done: () -> Unit,
) {
    var start by rememberSaveable { mutableStateOf(home.today.take(7) + "-01") }
    var end by rememberSaveable { mutableStateOf(home.today) }
    var to by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Command?>(null) }
    var reading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    Panel("Reclassify expenses",dismiss) {
        val command = preview
        if (command == null) {
            Text("Change previous receipts in ${category.name}. Future presets and account balances stay the same.")
            Input("From · YYYY-MM-DD",start,{ start = it; message = "" })
            Input("Through · YYYY-MM-DD",end,{ end = it; message = "" })
            val valid = runCatching {
                val from = java.time.LocalDate.parse(start)
                val through = java.time.LocalDate.parse(end)
                from <= through && end <= home.today && start.length == 10 && end.length == 10
            }.getOrDefault(false)
            Text("New category")
            Choice("General",selected = to == null) { to = null }
            home.position.catalog.categories.filter { it.id != category.id }.forEach { c ->
                Choice(c.name,selected = to == c.id) { to = c.id }
            }
            if (message.isNotBlank()) Text(message)
            Primary(if (reading) "Checking…" else "Preview changes",valid && !reading && !busy) {
                val target = home.position.catalog.category(to)
                val dates = Period(start,end)
                reading = true
                model.launchChecked {
                    try {
                        val edits = mutableListOf<Entry>()
                        var offset = 0
                        do {
                            val page = model.store.read(dates,100,offset)
                            for (row in page) {
                                val original = row.entry.action as? Purchase ?: continue
                                if (original.category == category.id)
                                    edits += row.entry.copy(action = original.copy(category = target?.id,categorySnapshot = target))
                            }
                            offset += page.size
                        } while (page.size == 100 && edits.size <= 100)
                        when {
                            edits.isEmpty() -> message = "No matching purchases in these dates."
                            edits.size > 100 -> message = "Choose a smaller period to review up to 100 receipts at a time."
                            else -> {
                                val cmd = home.command(replace = edits,reason = "Reclassify previous expenses")
                                model.store.preview(cmd)
                                preview = cmd
                            }
                        }
                    } finally { reading = false }
                }
            }
        } else {
            val newName = (command.replace.first().action as Purchase).categorySnapshot?.name ?: "General"
            Text("${command.replace.size} receipts · ${category.name} → $newName")
            Text("Totals stay the same. Category reports for these dates will change.")
            command.replace.forEach { entry ->
                Line(entry.day + " · " + entry.note.ifBlank { "Expense" },money((entry.action as Purchase).personal))
            }
            if (command.revision != home.cursor.revision) Text("Your ledger changed. Review these dates again.")
            Primary("Confirm reclassification", !busy && command.revision == home.cursor.revision) { model.submit(command,done) }
            TextButton({ preview = null }) { Text("Keep editing") }
        }
    }
}
