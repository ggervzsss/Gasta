package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.presets.CategoryPicker

internal fun Position.offsetTargets(share: PersonAmount) = debts.filterValues {
    it.direction == Direction.IOwe && it.due > 0 && it.person.trim().equals(share.person.trim(), true)
}

@Composable
internal fun ApplyShare(
    purchase: Purchase, home: Dashboard, model: GastaModel, busy: Boolean, close: () -> Unit,
    submit: (List<Repay>) -> Unit,
) {
    val revision by rememberSaveable { mutableLongStateOf(home.cursor.revision) }
    val history = rememberLoans(model.store, home)
    val p = home.position
    val shares = purchase.advanced.filter { p.offsetTargets(it).isNotEmpty() }
    val choices = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    val payments = mutableMapOf<String, MutableMap<String, Long>>()
    Panel("Apply to a loan", close) {
        if (revision != home.cursor.revision || shares.isEmpty()) {
            Text("Balances changed. Close and review the expense again.")
            return@Panel
        }
        if (history == null) {
            LoadingStatus("Reading loans")
            return@Panel
        }
        var valid = true
        for (share in shares) {
            val selected = choices[share.id]
            MoneyTotal("${share.person}’s share", share.cents)
            Choice("${share.person} owes me", "Keep a separate balance to collect later.", selected == "",
                leading = { Illustration(R.drawable.art_menu_money_notes) }) { choices[share.id] = "" }
            for ((id, debt) in p.offsetTargets(share)) {
                val loan = history.getValue(id)
                val left = debt.due - payments[id]?.values.orEmpty().total()
                if (left == 0L) continue
                Choice(loan.loanLabel(), "Offset up to ${money(minOf(left, share.cents))} · ${loan.subtitle}",
                    selected == id, leading = { Illustration(loan.art) }) { choices[share.id] = id }
                if (selected == id) {
                    val amount = minOf(left, share.cents)
                    payments.getOrPut(id) { mutableMapOf() }[share.id] = amount
                    Line("Remaining on loan", money(left - amount))
                    if (amount < share.cents) Line("Still to collect", money(share.cents - amount))
                }
            }
            if (selected != "" && payments.values.none { share.id in it }) valid = false
        }
        val targets = payments.mapValues { it.value.values.total() }
        val spending = p.allocation(targets).spending
        Text("In Analytics", style = MaterialTheme.typography.titleMedium)
        Line("My share", money(purchase.personal))
        Line("Spending from offsets", money(spending))
        Line("Money out", money(purchase.sources.values.total()))
        MoneyTotal("Personal spending", Math.addExact(purchase.personal, spending))
        Text("Your account is charged once. Undoing the offset keeps the original expense.")
        Primary(if (targets.isEmpty()) "Save expense" else "Save expense and offset", valid && !busy) {
            submit(payments.map { (id, credits) -> offsetPayment(mapOf(id to targets.getValue(id)), credits) })
        }
    }
}
