package com.ggervzsss.gasta.app.presets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.history.EntryKind
import com.ggervzsss.gasta.app.history.HistoryFilter
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.app.settings.DividerLine
import com.ggervzsss.gasta.app.settings.SettingsHeading
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun Reclassify(
    model: GastaModel, home: Dashboard, category: Category, busy: Boolean, dismiss: () -> Unit,
    done: () -> Unit, history: (HistoryFilter) -> Unit,
) {
    var start by rememberSaveable { mutableStateOf(home.today.take(7) + "-01") }
    var end by rememberSaveable { mutableStateOf(home.today) }
    var to by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Command?>(null) }
    var reading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var receipt by rememberSaveable { mutableStateOf<String?>(null) }
    var savedIds by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val command = preview
    val target = home.position.catalog.category(to)
    val name = target?.name ?: "General"
    val step = when {
        savedIds.isNotEmpty() -> PanelStep("Category updated") {
            StatusMessage(R.drawable.art_setting_categories, "${savedIds.size} updated",
                "${category.name} → $name. Your balances and future presets are unchanged.")
            Primary("View in History") {
                done()
                history(HistoryFilter(EntryKind.Expense, from = start, through = end,
                    category = to, receiptIds = savedIds.toSet()))
            }
            TextButton(done, Modifier.fillMaxWidth()) { Text("Done") }
        }
        command != null -> {
            val stale = home.cursor.revision != command.revision || home.cursor.generation != command.generation ||
                home.today != command.today
            PanelStep("Review changes", { if (!busy) preview = null }, lazy = true) {
                val n = command.replace.size
                Text("$n " + (if (n == 1) "receipt" else "receipts") + " · ${category.name} → $name",
                    style = MaterialTheme.typography.titleMedium)
                Text("$start – $end")
                Text("Category totals will change. Your spending, balances and future presets stay the same.",
                    style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(command.replace, key = { it.id }) { entry ->
                        val amount = (entry.action as Purchase).personal
                        ActionRow(catalogIcon(category.icon), entry.note.ifBlank { "Expense" }, entry.day, money(amount)) {
                            receipt = entry.id
                        }
                        DividerLine()
                    }
                }
                if (stale) Text("Your ledger changed. Review these dates again.", color = MaterialTheme.colorScheme.error)
                Primary(if (busy) "Saving…" else "Confirm reclassification", !busy && !stale) {
                    model.submit(command) { savedIds = command.replace.map { it.id } }
                }
                TextButton({ preview = null }, Modifier.fillMaxWidth(), enabled = !busy) {
                    Text(if (stale) "Review again" else "Keep editing")
                }
            }
        }
        else -> PanelStep("Reclassify expenses") {
            ProtectSheetChanges(start != home.today.take(7) + "-01" || end != home.today || to != null)
            Text("Review past purchases in ${category.name} before changing their category.")
            if (reading) {
                LoadingStatus("Checking receipts")
                return@PanelStep
            }
            CalendarField("From · YYYY-MM-DD", start, { start = it; message = "" })
            CalendarField("Through · YYYY-MM-DD", end, { end = it; message = "" })
            val valid = start.calendarDay() != null && end.calendarDay() != null && start <= end && end <= home.today
            if (!valid) Text("Choose a valid range ending today or earlier.", color = MaterialTheme.colorScheme.error)
            SettingsHeading("New category")
            Choice("General", selected = to == null) { to = null }
            home.position.catalog.categories.filter { it.id != category.id && !it.archived }.forEach { c ->
                Choice(c.name, selected = to == c.id) { to = c.id }
            }
            if (message.isNotBlank()) Text(message)
            Primary("Preview changes", valid && !busy && (to == null || target != null)) {
                reading = true
                scope.launch {
                    try {
                        when (val result = model.store.reviewCategory(home, category.id, to, Period(start, end))) {
                            CategoryReview.Empty -> message = "No matching purchases in these dates."
                            CategoryReview.TooMany -> message = "More than 100 receipts. Choose a smaller date range."
                            is CategoryReview.Ready -> preview = result.command
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        message = "Couldn’t verify these receipts. Check the dates and try again."
                    } finally {
                        reading = false
                    }
                }
            }
        }
    }
    step.Show(if (savedIds.isNotEmpty()) done else dismiss)
    receipt?.let { ReceiptPanel(model, home, it, busy, { receipt = null }) }
}
