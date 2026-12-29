package com.ggervzsss.gasta.app.groups

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.shared.BalancePreview
import com.ggervzsss.gasta.app.receipts.MovementPicker
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun SettlePanel(
    id: String, book: GroupBook, pair: Suggestion, home: Dashboard, model: GastaModel, busy: Boolean,
    close: () -> Unit, done: (String) -> Unit,
) {
    var amount by rememberSaveable { mutableStateOf(pair.cents.decimal()) }
    var method by rememberSaveable { mutableIntStateOf(0) }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var link by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    val cents = amount.cents() ?: 0L
    val paying = book.owner == pair.from
    val receiving = book.owner == pair.to
    Panel(when {
        paying -> "Record payment"
        receiving -> "Record money received"
        else -> "Record settlement"
    }, close) {
        ProtectSheetChanges(amount != pair.cents.decimal() || method != 0 || account != null ||
            link != null || note.isNotEmpty() || at != null)
        Line(book.name(pair.from) + " → " + book.name(pair.to), money(pair.cents))
        Input("Amount (₱)", amount, { amount = it; link = null }, true)
        TextButton({ amount = pair.cents.decimal(); link = null }) { Text("Full amount · " + money(pair.cents)) }
        if (paying || receiving) {
            OptionStrip(listOf("Record only", "New movement", "Link existing"), method) { method = it; link = null }
            if (method == 1) BalanceField(if (paying) "Paid from" else "Received in", home.position, account,
                { account = it }, includeCash = true)
            if (method == 2) MovementPicker(home, model, if (paying) -cents else cents, link) { link = it }
        }
        if (method == 0) Text("Group only. Your budget and accounts stay the same.")
        if (method != 2) PaymentTime("Date and time", at, model.clock) { at = it }
        Input("Note (optional)", note, { note = it })
        if (method == 1 && account != null && cents > 0) BalancePreview(home.position, mapOf(requireNotNull(account) to cents), receiving)
        if (method != 0) Line(if (receiving) "Income" else "Additional spending", money(0L))
        if (cents > pair.cents) Text("Up to ${money(pair.cents)} is due.", color = MaterialTheme.colorScheme.error)
        else MoneyTotal("Remaining on this payment", pair.cents - cents)
        val valid = cents in 1..pair.cents && (method != 1 || account != null) && (method != 2 || link != null)
        Primary("Save payment", !busy && valid) {
            val action = Settlement(id, pair.from, pair.to, cents, account.takeIf { method == 1 }, link.takeIf { method == 2 })
            model.launchChecked {
                val time = action.link?.let { requireNotNull(model.store.detail(it)).entry.at } ?: at ?: model.clock.millis()
                val row = model.entry(action, note, time)
                model.submit(home.command(add = listOf(row))) { done(row.id) }
            }
        }
    }
}
