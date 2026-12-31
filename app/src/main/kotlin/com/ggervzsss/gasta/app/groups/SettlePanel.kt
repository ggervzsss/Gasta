package com.ggervzsss.gasta.app.groups

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun settlementStep(
    id: String, book: GroupBook, pair: Suggestion, home: Dashboard, model: GastaModel, busy: Boolean,
    back: (() -> Unit)?, done: (String) -> Unit,
): PanelStep {
    var amount by rememberSaveable { mutableStateOf(pair.cents.decimal()) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    val cents = amount.cents() ?: 0L
    val paying = book.owner == pair.from
    val receiving = book.owner == pair.to
    val step = PanelStep(when {
        paying -> "Record payment"
        receiving -> "Record money received"
        else -> "Record settlement"
    }, back) {
        ProtectSheetChanges(amount != pair.cents.decimal() || account != null || note.isNotEmpty() || at != null)
        Line(book.name(pair.from) + " → " + book.name(pair.to), money(pair.cents))
        Input("Amount (₱)", amount, { amount = it }, true)
        TextButton({ amount = pair.cents.decimal() }) { Text("Full amount · " + money(pair.cents)) }
        if (paying || receiving) {
            val selected = account
            DetailField("Record in", if (selected == null) "Group only" else home.position.label(selected),
                home.position.accounts[selected]) { choosing = true }
        }
        PaymentTime("Date and time", at, model.clock) { at = it }
        Input("Note (optional)", note, { note = it })
        if (account != null && cents > 0) BalancePreview(home.position, mapOf(requireNotNull(account) to cents), receiving)
        if (account != null) Line(if (receiving) "Income" else "Additional spending", money(0L))
        if (cents > pair.cents) Text("Up to ${money(pair.cents)} is due.", color = MaterialTheme.colorScheme.error)
        else MoneyTotal("Remaining on this payment", pair.cents - cents)
        Primary("Save payment", !busy && cents in 1..pair.cents) {
            val action = Settlement(id, pair.from, pair.to, cents, account)
            val row = model.entry(action, note, at ?: model.clock.millis())
            model.submit(home.command(add = listOf(row))) { done(row.id) }
        }
    }
    if (choosing) Panel("Record in", { choosing = false }) {
        val finish = sheetFinish()
        fun select(id: String?) { finish { account = id; choosing = false } }
        Choice("Group only", selected = account == null) { select(null) }
        BalancePicker(home.position, account, { select(it) })
    }
    return step
}
