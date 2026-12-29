package com.ggervzsss.gasta.app.budget

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.accounts.SourceAmount
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

/** Correct the opening itself. Real transfers made later belong in Move funds. */
@Composable
internal fun openingStep(
    home: Dashboard, model: GastaModel, opening: Entry, busy: Boolean, dismiss: () -> Unit, finished: () -> Unit,
): PanelStep {
    val original = opening.action as Start
    val amounts = rememberSaveable(saver = stringMapSaver) {
        mutableStateMapOf<String, String>().apply {
            putAll(original.sources.mapValues { it.value.decimal() })
        }
    }
    var fresh by rememberSaveable { mutableStateOf(original.fresh.decimal()) }
    var note by rememberSaveable { mutableStateOf(opening.note) }
    var preview by remember { mutableStateOf<Pair<Command,Commit>?>(null) }
    val close = { if (preview == null) dismiss() else preview = null }
    return PanelStep("Edit starting budget", close, scrollKey = preview != null) {
        val result = preview
        if (result != null) {
            Text("Apply this correction at the original opening time? Later entries and carry stay in place.")
            ChangedBalances(home,result.second)
            Primary("Confirm correction",!busy && home.today == opening.day) {
                model.submit(result.first,finished)
            }
            TextButton(close) { Text("Keep editing") }
            return@PanelStep
        }
        Text("Correct the amounts actually received on ${opening.day}. Record later changes with Add, Decrease or Transfer.")
        Line("Original funding",money(listOf(original.fresh,original.sources.values.total()).total()))
        Input("New cash (₱)",fresh,{ fresh = it },true)
        home.position.orderedAccounts().forEach { (id, account) ->
            if (!account.archived || id in original.sources) {
                SourceAmount(account, "From ${account.name} (₱)", amounts[id].orEmpty()) { amounts[id] = it }
            }
        }
        Input("Note",note,{ note = it })
        val cash = if (fresh.isBlank()) 0L else fresh.cents()
        val sources = amounts.filterValues { it.isNotBlank() }.mapValues { it.value.cents() ?: -1L }.filterValues { it != 0L }
        val adjusted = cash?.let { Start(it,sources) }
        ProtectSheetChanges(adjusted != original || note != opening.note)
        val sum = runCatching { Math.addExact(requireNotNull(cash),sources.values.total()) }.getOrNull()
        if (sum != null && sources.values.all { it > 0 }) Line("Corrected funding",money(sum))
        val valid = adjusted != null && sum != null && sources.values.all { it > 0 } &&
            home.today == opening.day && (original != adjusted || note.trim() != opening.note)
        Primary("Review correction",valid && !busy) {
            val updated = opening.copy(action = requireNotNull(adjusted),note = note.trim())
            val command = home.command(replace = listOf(updated),reason = "Correct starting budget")
            model.launchChecked { preview = command to model.store.preview(command) }
        }
    }
}
