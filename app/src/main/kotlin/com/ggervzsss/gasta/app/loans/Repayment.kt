package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.receipts.MovementPicker
import com.ggervzsss.gasta.ledger.*

private enum class Method { Balance, Link, Outside }

/** Both destinations submit one Repay using the same expected revision,
 * including when one receipt has several component loans. */
@Composable
internal fun repaymentStep(
    scope: List<LoanHistory>, home: Dashboard, model: GastaModel, busy: Boolean,
    suggested: Long, close: () -> Unit, installment: Boolean = false,
    posted: ((String, Boolean) -> Unit)? = null, receipt: (String) -> Unit,
): PanelStep {
    val first = scope.first()
    val incoming = first.debt.direction == Direction.OwedToMe
    val components = remember(scope) { scope.associate { it.id to it.debt } }
    val due = components.values.map { it.due }.total()
    val expected by rememberSaveable { mutableLongStateOf(home.cursor.revision) }
    val day by rememberSaveable { mutableStateOf(home.today) }
    var amount by rememberSaveable { mutableStateOf(suggested.decimal()) }
    var interest by rememberSaveable { mutableStateOf<String?>(null) }
    var method by rememberSaveable { mutableStateOf(Method.Balance) }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var link by rememberSaveable { mutableStateOf<String?>(null) }
    var time by rememberSaveable { mutableStateOf<Long?>(null) }
    val principal = amount.cents() ?: 0L
    val fee = if (interest.isNullOrBlank()) 0L else interest?.cents()
    val total = fee?.let { runCatching { Math.addExact(principal, it) }.getOrNull() }
    val limit = if (installment) suggested else due
    val valid = principal in 1..limit && total != null
    val parts = if (valid && components.size > 1) components.principalParts(principal) else emptyMap()
    val ready = when (method) {
        Method.Balance -> account != null
        Method.Link -> link != null
        Method.Outside -> true
    }
    return PanelStep(if (incoming) "Record money received" else "Record payment", close.takeIf { installment }) {
        ProtectSheetChanges(amount != suggested.decimal() || !interest.isNullOrEmpty() || method != Method.Balance ||
            account != null || link != null || time != null)
        if (expected != home.cursor.revision || day != home.today) {
            Text("This balance changed. Review the latest activity before recording another payment.")
            scope.flatMap { it.activity }.lastOrNull { it.entry.action is Repay }?.let {
                Choice("Latest receipt") { receipt(it.entry.id) }
            }
            Primary("Review balance", click = close)
            return@PanelStep
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Illustration(first.art)
            Column {
                Text(first.debt.person, style = MaterialTheme.typography.titleMedium)
                val row = scope.singleOrNull()?.next
                Text(if (row == null) money(due) + " left"
                    else "Installment ${row.number} · Due ${row.due.date.format(fullDate)}")
            }
        }
        GastaField(if (incoming) "Amount received (₱)" else "Amount paid (₱)", amount,
            { amount = it; link = null }, decimal = true,
            problem = if (principal > limit) "Only ${money(limit)} is outstanding." else null)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ amount = limit.decimal(); link = null }, Modifier.weight(1f)) { Text("Full amount · " + money(limit)) }
            TextButton({
                interest = if (interest == null) "" else null
                link = null
            }, Modifier.weight(1f)) { Text(when {
                interest != null -> "Remove interest"
                components.values.any { it.chargesLeft > 0 } -> "+ Extra interest"
                else -> "+ Add interest"
            }) }
        }
        interest?.let { value ->
            Input("Interest (₱)", value, { interest = it; link = null }, true)
            if (valid) Line("Total payment", money(requireNotNull(total)))
        }
        val split = if (valid && !incoming) home.position.allocation(parts.ifEmpty {
            mapOf(first.id to principal)
        }) else null
        if (split != null && (split.spending > 0 || fee != 0L)) {
            SettlementLines(home.position, split, fee ?: 0L)
            HorizontalDivider()
        }
        OptionStrip(listOf("Balance", "Link existing", "Record only"), method.ordinal) {
            method = Method.entries[it]
            link = null
        }
        when (method) {
            Method.Balance -> {
                val history = if (account == null && valid) formHistory(model, home, HistoryKind.Repayment, time) else null
                val usual = remember(history, incoming) { history?.repaymentAccount(incoming) }
                BalanceField(if (incoming) "Received in" else "Paid from", home.position, account,
                    { account = it }, includeCash = true)
                if (usual != null && total != null && (if (usual == CASH) home.active
                    else home.position.accounts[usual]?.archived == false)) {
                    val balance = home.position.spendable(usual)
                    if (if (incoming) total <= Long.MAX_VALUE - balance else total <= balance) {
                        AccountSuggestion("account", home.position.label(usual)) { account = usual }
                    }
                }
            }
            Method.Link -> if (valid)
                MovementPicker(home, model, if (incoming) total else -total, link) { link = it }
            Method.Outside -> Text("Paid outside Gasta. No account movement will be created.")
        }
        if (method != Method.Link) PaymentTime("Payment date and time", time, model.clock) { time = it }
        if (parts.isNotEmpty()) {
            Text("Oldest loan first", style = MaterialTheme.typography.titleSmall)
            scope.forEach { item -> parts[item.id]?.let { Line(item.loanLabel(), money(it)) } }
        }
        if (installment && valid) Line("Left on this installment", money(limit - principal))
        if (valid) MoneyTotal("Remaining after payment", due - principal)
        if (split != null) Text("${money(split.spending + (fee ?: 0L))} counts toward spending.",
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        Primary(if (incoming) "Save repayment" else "Save payment", valid && ready && !busy) {
            val action = Repay(first.id, principal, requireNotNull(fee), account.takeIf { method == Method.Balance },
                link.takeIf { method == Method.Link }, parts)
            model.launchChecked {
                val paidAt = action.link?.let { id ->
                    requireNotNull(model.store.detail(id)) { "Choose the recorded transaction again." }.entry.at
                } ?: time ?: model.clock.millis()
                val entry = model.entry(action, at = paidAt)
                model.submit(home.command(add = listOf(entry))) { posted?.invoke(entry.id, principal == limit) ?: receipt(entry.id) }
            }
        }
    }
}

internal fun LoanHistory.loanLabel() = description.ifBlank { "Loan #${origin.sequence}" }

@Composable
internal fun SettlementLines(position: Position, split: LoanAllocation, extra: Long = 0) {
    val cash = split.principal - split.purchases.values.total()
    if (cash > 0 || split.purchases.isEmpty()) Line("Principal", money(cash))
    split.purchases.forEach { (key, amount) ->
        val label = position.catalog.category(key)?.name ?: "General"
        Line("$label spending", money(amount))
    }
    val interest = split.charges - split.fees + extra
    if (interest > 0L) Line("Interest", money(interest))
    if (split.fees > 0L) Line("Fees", money(split.fees))
}
