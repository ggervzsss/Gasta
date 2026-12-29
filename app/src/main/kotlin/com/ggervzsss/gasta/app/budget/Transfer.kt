package com.ggervzsss.gasta.app.budget

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    var split by rememberSaveable { mutableStateOf(false) }
    val singleTo = rememberSaveable { mutableStateOf(initialTo) }
    val splitTo = rememberSaveable { mutableStateOf<String?>(CASH) }
    var to by if (split) splitTo else singleTo
    var amount by rememberSaveable { mutableStateOf(initial.amount) }
    var note by rememberSaveable { mutableStateOf(initial.note) }
    var external by rememberSaveable { mutableStateOf(false) }
    val outside = !split && external
    var actualTime by rememberSaveable { mutableStateOf(initial.time) }
    val portions = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    var review by remember { mutableStateOf<MovementReview?>(null) }
    var checking by remember { mutableStateOf(false) }
    var create by rememberSaveable { mutableStateOf(false) }
    if (create) {
        CreateAccountPanel(model, home, busy, { create = false }) {
            to = it
            if (!split) external = false
            create = false
        }
        return
    }
    review?.let {
        ReviewMovement(it, home, model, busy, { review = null }, saved)
        return
    }
    val dest = to.takeUnless { outside }
    val starts = dest == CASH && !home.active
    val pending = pos.pending.values.total()
    val sources = if (split) portions.filter { (id, value) -> id != dest && value.isNotBlank() }.mapValues { it.value.cents() ?: 0L }
        else from?.let { mapOf(it to (amount.cents() ?: 0L)) }.orEmpty()
    val request = TransferRequest(sources, dest)
    val result = runCatching { request.validate(home) }
    val total = result.getOrNull()
    val hasAmount = if (split) sources.isNotEmpty() else amount.isNotBlank()
    val problem = when {
        !hasAmount -> null
        dest == null && !outside -> "Choose a destination."
        total != null -> null
        result.exceptionOrNull() is ArithmeticException -> "The transfer total is too large."
        else -> result.exceptionOrNull()?.message ?: "Check the amount."
    }
    val timed = actualTime?.let { budgetDay(Instant.ofEpochMilli(it)).toString() == home.today } ?: !returning
    val ready = total != null && timed && (dest != null || outside) && (!returning || home.active)
    Panel(if (returning) "Record return transfer" else "Transfer", dismiss) {
        val splitEntered = splitTo.value != CASH || portions.values.any { it.isNotEmpty() }
        val singleEdited = from != initialFrom || singleTo.value != initialTo || external || amount != initial.amount
        ProtectSheetChanges(singleEdited || splitEntered || actualTime != initial.time || note != initial.note)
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
            if (!split) {
                BalanceField("From", pos, from, {
                    from = it
                    if (it == CASH) external = false
                }, includeCash = true, except = dest)
                if (!outside && home.active && page.to == null && from != null && to != null) {
                    TextButton({
                        val before = from
                        from = to
                        to = before
                    }, Modifier.fillMaxWidth()) { Text("Reverse direction") }
                }
            } else Line("From", "Several accounts")
            if (page.to == null) {
                if (!outside) {
                    if (!home.active && to == CASH) {
                        Choice("Start budget", "Fund today from the selected accounts", selected = true) { to = null }
                    } else BalanceField("To", pos, to, { to = it }, includeCash = true, except = from.takeUnless { split }, create = { create = true })
                    if (!home.active && to != CASH) TextButton({ to = CASH }) { Text("Start budget") }
                }
                if (!split && from != CASH && from != null) {
                    Choice("Outside Gasta", "Money leaves tracked balances without recording an expense.",
                        selected = outside) { external = !outside }
                }
            } else Line("To", pos.label(page.to))
            if (accounts.size > 1) {
                TextButton({
                    if (!split && portions.isEmpty() && from != CASH && from != splitTo.value && amount.isNotBlank()) {
                        from?.let { portions[it] = amount }
                    }
                    split = !split
                }) { Text(if (split) "Use one source" else "Use several accounts") }
                if (!split && splitEntered) Hint("Switch back to see your split amounts.")
                if (split && singleEdited) Hint("Switch back to see your single-source transfer.")
                if (split && !portions[dest].isNullOrEmpty()) Hint("The destination account’s amount is excluded.")
            }
        }
        if (split) {
            accounts.filterKeys { it != dest }.forEach { (id, account) ->
                SourceAmount(account, account.name + " · " + money(account.balance), portions[id].orEmpty()) {
                    portions[id] = it
                }
            }
        } else GastaField("Amount", amount, { amount = it }, decimal = true, peso = true, problem = problem)
        if (starts && pending > 0) Line("Carried into today", money(pending))
        Input("Note (optional)", note, { note = it })
        MoneyTotal("Transfer total", total.takeIf { dest != null || outside })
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
}
