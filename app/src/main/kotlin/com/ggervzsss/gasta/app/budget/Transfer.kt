package com.ggervzsss.gasta.app.budget

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.Funds
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.accounts.CreateAccountPanel
import com.ggervzsss.gasta.app.accounts.SourceAmount
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.presets.Hint
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import java.time.ZoneId

private enum class Split { None, Sources, Destinations }

internal data class BudgetAddition(val amount: String = "", val note: String = "", val time: Long? = null)

@Composable
internal fun TransferPanel(
    home: Dashboard, model: GastaModel, page: Funds, busy: Boolean,
    dismiss: () -> Unit, initial: BudgetAddition = BudgetAddition(), saved: () -> Unit = dismiss,
) {
    val pos = home.position
    val accounts = pos.orderedAccounts().filterValues { !it.archived }
    val returning = page.to == CASH && page.from != null
    val initialFrom by rememberSaveable { mutableStateOf(page.from ?: accounts.keys.firstOrNull()) }
    val initialTo by rememberSaveable { mutableStateOf(page.to ?: if (initialFrom == CASH) accounts.keys.firstOrNull() else CASH) }
    var from by rememberSaveable { mutableStateOf(initialFrom) }
    var to by rememberSaveable { mutableStateOf(initialTo) }
    var mode by rememberSaveable { mutableStateOf(Split.None) }
    val combining = mode == Split.Sources
    val distributing = mode == Split.Destinations
    val split = mode != Split.None
    var amount by rememberSaveable { mutableStateOf(initial.amount) }
    var note by rememberSaveable { mutableStateOf(initial.note) }
    var outside by rememberSaveable { mutableStateOf(false) }
    var actualTime by rememberSaveable { mutableStateOf(initial.time) }
    // A draft amount going to an account must never silently turn into a
    // withdrawal from it. Only the explicit reverse action swaps the drafts.
    val incoming = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    val outgoing = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    var reversed by rememberSaveable { mutableStateOf(false) }
    fun draft(side: Split) = if ((side == Split.Sources) != reversed) outgoing else incoming
    val portions = draft(mode)
    var review by remember { mutableStateOf<MovementReview?>(null) }
    var checking by remember { mutableStateOf(false) }
    var create by rememberSaveable { mutableStateOf(false) }
    val dest = to.takeUnless { outside || distributing }
    val source = from.takeUnless { combining }
    val starts = dest == CASH && !home.active
    val pending = pos.pending.values.total()
    val fixed = if (combining) dest else source
    val parts = if (!split) emptyMap() else portions.filter { (id, value) -> id != fixed && value.isNotBlank() }
        .mapValues { it.value.cents() ?: 0L }
    val singleAmount = if (distributing) runCatching { parts.values.total() }.getOrNull() else amount.cents()
    val sources = if (combining) parts else source?.let { mapOf(it to (singleAmount ?: 0L)) }.orEmpty()
    val request = TransferRequest(sources, dest, parts.takeIf { distributing })
    val result = runCatching { request.validate(home) }
    val hasDestination = dest != null || outside || distributing
    val total = result.getOrNull().takeIf { hasDestination }
    val hasAmount = if (split) parts.isNotEmpty() else amount.isNotBlank()
    val problem = when {
        !hasAmount -> null
        !hasDestination -> "Choose a destination."
        total != null -> null
        result.exceptionOrNull() is ArithmeticException -> "The transfer total is too large."
        else -> result.exceptionOrNull()?.message ?: "Check the amount."
    }
    val timed = actualTime?.let { budgetDay(Instant.ofEpochMilli(it)).toString() == home.today } ?: !returning
    val ready = total != null && timed && (!returning || home.active)
    var choseDestination by rememberSaveable { mutableStateOf(false) }
    val history = if (!returning && !outside && !split && home.active && timed)
        formHistory(model, home, HistoryKind.Transfer, actualTime) else null
    val hints = remember(history, from, dest) { history?.movements(from, dest) }
    val step = review?.let { movementReviewStep(it, home, model, busy, { review = null }, saved) }
        ?: PanelStep(if (returning) "Record return transfer" else "Transfer") {
        val splitEntered = listOf(incoming, outgoing).any { map -> map.values.any { it.isNotEmpty() } }
        val singleEdited = from != initialFrom || to != initialTo || outside || amount != initial.amount
        ProtectSheetChanges(singleEdited || splitEntered || split || actualTime != initial.time || note != initial.note)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                MoneyHero(R.drawable.art_transfer, if (home.active) "Available today" else "Carry-over",
                    if (home.active) pos.available else pending)
            }
            MovementTime(home.today, actualTime, model, "Transfer time") { actualTime = it }
        }
        if (returning) {
            Hint("Only record money you actually moved back. The original transfer and budget stay in place.")
            Line("From", pos.label(requireNotNull(page.from)))
            Line("To", "Daily cash")
            if (!timed) Hint("Select the actual return time in today’s budget day.")
        } else {
            val count = accounts.size + if (home.active) 1 else 0
            fun splitBy(side: Split, previous: String?) {
                val values = draft(side)
                if (values.isEmpty() && previous != null && amount.isNotBlank()) values[previous] = amount
                mode = side
                choseDestination = true
            }
            fun destination(id: String?) {
                if (distributing) mode = Split.None
                choseDestination = true
                outside = id == null
                to = id
            }
            val canReverse = page.to == null && !outside && !starts &&
                (combining || source != null) && (distributing || dest != null)
            // The switch already has a full touch target. Avoid the sheet's extra gaps on both sides.
            Column(verticalArrangement = Arrangement.spacedBy(if (canReverse) 2.dp else 10.dp)) {
                BalanceField("From", pos, source, {
                    from = it
                    if (combining) mode = Split.None
                    if (it == CASH && outside) {
                        outside = false
                        to = null
                    }
                }, includeCash = true, except = dest, special = "Several balances".takeIf { combining }) { finish ->
                    if (!distributing && !outside && dest != null && count - (if (starts) 0 else 1) >= 2) {
                        Choice("Combine balances", "Enter an amount from each source.", combining) {
                            finish { splitBy(Split.Sources, source) }
                        }
                    }
                }
                if (page.to == null) {
                    if (canReverse) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            IconButton({
                                choseDestination = true
                                reversed = !reversed
                                val old = from
                                from = to
                                to = old
                                mode = when (mode) {
                                    Split.Sources -> Split.Destinations
                                    Split.Destinations -> Split.Sources
                                    Split.None -> Split.None
                                }
                            }) {
                                Icon(painterResource(R.drawable.ic_transfer), "Reverse direction",
                                    Modifier.size(GastaSize.toolbarIcon).rotate(90f), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    val special = when {
                        outside -> "Outside Gasta"
                        distributing -> "Several accounts"
                        starts -> "Start budget"
                        else -> null
                    }
                    BalanceField("To", pos, dest, ::destination, includeCash = true, except = source,
                        create = { create = true }, special = special) { finish ->
                        if (!home.active) Choice("Start budget", "Fund today from the selected accounts", starts) {
                            finish { destination(CASH) }
                        }
                        if (!combining && source != null && count >= 3) {
                            Choice("Use several accounts", "Enter an amount for each destination.", distributing) {
                                finish { outside = false; splitBy(Split.Destinations, dest.takeUnless { starts }) }
                            }
                        }
                        if (source != null && source != CASH) {
                            Choice("Outside Gasta", "Leaves tracked balances without recording an expense.", outside) {
                                finish { destination(null) }
                            }
                        }
                    }
                } else Line("To", pos.label(page.to))
            }
            if (page.to == null) {
                val target = hints?.destination
                if (!choseDestination && target != null && target != dest && target != from &&
                    (target in accounts || target == CASH && home.active)) {
                    AccountSuggestion("destination", pos.label(target)) { destination(target) }
                }
            }
            if (!split && splitEntered) Hint("Switch back to see your split amounts.")
            if (split && fixed != null && !portions[fixed].isNullOrEmpty()) {
                Hint("The amount entered for ${pos.label(fixed)} is excluded.")
            }
        }
        if (split) {
            Text(if (combining) "Amounts from" else "Amounts to", style = MaterialTheme.typography.titleMedium)
            if (home.active && fixed != CASH) {
                SourceAmount(null, "Daily cash · " + money(pos.available), portions[CASH].orEmpty()) { portions[CASH] = it }
            }
            accounts.filterKeys { it != fixed }.forEach { (id, account) ->
                SourceAmount(account, account.name + " · " + money(pos.spendable(id)), portions[id].orEmpty()) {
                    portions[id] = it
                }
            }
        } else {
            val available = from?.let { if (it == CASH) pos.available else if (it in accounts) pos.spendable(it) else null } ?: 0L
            MovementAmount(hints, amount, available, problem) { amount = it }
        }
        if (starts && pending > 0) Line("Carried into today", money(pending))
        MovementNote(hints, amount, note) { note = it }
        if (total != null && CASH in sources) Line("Available after", money(pos.available - sources.getValue(CASH)))
        MoneyTotal("Transfer total", total)
        if (split) Text(problem ?: "Enter an amount for each account you want to use.",
            minLines = 2, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!timed && !returning) Hint("Choose a time in today’s budget day.")
        Primary(if (starts) "Review budget" else "Review transfer", ready && !checking && !busy) {
            if (checking) return@Primary
            checking = true
            model.launchChecked {
                try {
                    val at = actualTime?.let(Instant::ofEpochMilli) ?: model.clock.instant()
                    val command = request.command(home, at, ZoneId.systemDefault(), note)
                    review = MovementReview(command, model.store.preview(command))
                } finally { checking = false }
            }
        }
    }
    step.Show(dismiss)
    if (create) CreateAccountPanel(model, home, busy, { create = false }) {
        to = it
        choseDestination = true
        if (distributing) mode = Split.None
        outside = false
        create = false
    }
}
