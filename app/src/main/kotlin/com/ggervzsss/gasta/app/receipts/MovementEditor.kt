package com.ggervzsss.gasta.app.receipts

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.budget.MovementTime
import com.ggervzsss.gasta.app.accounts.AccountChoice
import com.ggervzsss.gasta.app.accounts.SourceAmount
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

internal val Action.movementEdit: String?
    get() = when (this) {
        is External -> if (account == CASH) "Edit adjustment" else "Edit movement"
        is Start -> "Edit starting budget"
        is Claim -> if (destination == CASH) null else "Correct carry-over"
        is Move -> "Edit transfer"
        is FundEntry -> "Edit held funds".takeIf { cents > 0 }
        else -> null
    }

/** Validate edits at their original instant by replaying the timeline.
 * Today's available balances are irrelevant to a historical correction. */
@Composable
internal fun MovementEditor(
    model: GastaModel, home: Dashboard, entry: Entry, busy: Boolean, review: (Command) -> Unit,
) {
    val action = entry.action
    val p = home.position
    var raw by rememberSaveable {
        mutableStateOf(when (action) {
            is Start -> action.fresh.decimal()
            is External -> action.cents.decimal()
            is FundEntry -> action.cents.decimal()
            else -> ""
        })
    }
    var at by rememberSaveable { mutableLongStateOf(entry.at) }
    var note by rememberSaveable { mutableStateOf(entry.note) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var destination by rememberSaveable {
        mutableStateOf(when (action) {
            is Move -> action.destination
            is Claim -> action.destination
            is External -> action.account
            else -> CASH
        })
    }
    val original = when (action) {
        is Start -> action.sources
        is Move -> action.sources
        else -> emptyMap()
    }
    val amounts = rememberSaveable(saver = stringMapSaver) {
        mutableStateMapOf<String, String>().apply { putAll(original.mapValues { it.value.decimal() }) }
    }
    if (action is FundEntry) {
        Line(action.kind.label, p.funds[entry.fundId()]?.title.orEmpty())
        Line("Account", p.label(action.account))
        action.destination?.let { Line("To", p.label(it)) }
    }
    if (action is External || action is Start || action is FundEntry) {
        Input(if (action is Start) "New cash (₱)" else "Amount (₱)", raw, { raw = it }, true)
    }
    if (action is Claim) {
        Line("Leftover from ${action.fromDay}", money(action.cents))
        Text("Return this previously saved amount to the original day’s carry-over.")
        Choice("Daily cash", selected = destination == CASH) { destination = CASH }
    }
    if (action is Move || (action is External && action.account != CASH)) {
        Choice(if (action is External) "Account" else "Destination", p.label(destination)) { choosing = true }
        if (choosing) Panel("Choose balance", { choosing = false }) {
            val finish = sheetFinish()
            fun select(id: String) { finish { destination = id; choosing = false } }
            if (action !is External) Choice("Daily cash", selected = destination == CASH) { select(CASH) }
            p.orderedAccounts().forEach { (id, account) ->
                if (!account.archived || id == destination) {
                    AccountChoice(account, selected = id == destination) { select(id) }
                }
            }
        }
    }
    if (action is Start || action is Move) {
        Text("Payment sources", style = MaterialTheme.typography.titleMedium)
        val ids = listOf(CASH) + p.orderedAccounts().keys
        ids.filter { it != destination && (it in original || p.accounts[it]?.archived != true) }.forEach { id ->
            SourceAmount(p.accounts[id], "From ${p.label(id)} (₱)", amounts[id].orEmpty()) { amounts[id] = it }
        }
    }
    val sources = amounts.filter { it.key != destination && it.value.isNotBlank() }
        .mapValues { it.value.cents() ?: -1L }.filterValues { it != 0L }
    val total = runCatching { sources.values.total() }.getOrNull()
    val cents = if (raw.isBlank() && action is Start) 0L else raw.cents()
    val changed = when (action) {
        is FundEntry -> cents?.takeIf { it > 0 }?.let { action.copy(cents = it) }
        is External -> cents?.takeIf { it > 0 }?.let { action.copy(account = destination, cents = it) }
        is Claim -> action.copy(destination = destination)
        is Start -> cents?.let { Start(it, sources) }
        is Move -> if (sources.isEmpty()) null else Move(sources, destination)
        else -> null
    }
    if (action is Move && total != null && sources.values.all { it > 0 }) Line("Transfer total", money(total))
    Input("Note (optional)", note, { note = it })
    MovementTime(entry.day, at, model, "Transaction time") { at = it }
    ProtectSheetChanges(changed != action || entry.note != note || at != entry.at)
    val valid = changed != null && total != null && sources.values.all { it > 0 } &&
        (changed != action || entry.note != note.trim() || at != entry.at)
    Primary("Review changes", valid && !busy) {
        val revised = if (at == entry.at) entry.copy(action = requireNotNull(changed), note = note.trim())
            else Entry(requireNotNull(changed), at, ZoneId.systemDefault().id, entry.id, note.trim())
        review(home.command(replace = listOf(revised), reason = requireNotNull(action.movementEdit)))
    }
}
