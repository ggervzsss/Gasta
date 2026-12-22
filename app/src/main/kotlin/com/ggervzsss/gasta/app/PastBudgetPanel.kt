package com.ggervzsss.gasta.app

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.app.design.BalanceField
import com.ggervzsss.gasta.app.design.MoneyHero
import com.ggervzsss.gasta.app.budget.displayDay
import java.time.LocalDate
import java.time.ZoneId

/** Deliberately separate a missed cash opening from a payment made from an account. */
@Composable
fun PastBudgetPanel(
    home: Dashboard, model: GastaModel, day: String, dismiss: () -> Unit,
) {
    var raw by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var hour by rememberSaveable { mutableStateOf("04:00") }
    val amounts = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String,String>() }
    val later = home.cursor.lastStart?.let { it > day } == true
    val pos = home.position
    val zone = ZoneId.of("Asia/Manila")
    val start = runCatching {
        val date = LocalDate.parse(day)
        val time = java.time.LocalTime.parse(hour)
        require(hour.length == 5)
        (if (time.hour < 4) date.plusDays(1) else date).atTime(time).atZone(zone).toInstant()
    }.getOrNull()
    val total = raw.cents()
    var preview by remember { mutableStateOf<Pair<Command,Commit>?>(null) }
    var reviewing by remember { mutableStateOf(false) }
    val close = { if (preview == null) dismiss() else preview = null }
    Panel("Record missed budget",close) {
        Text("Budget day · " + displayDay(day) + " · " + day.take(4))
        preview?.let { (command, result) ->
            Text("This records the opening and the destinations shown here. No payment is sent.")
            MoneyHero(R.drawable.art_wallet, "Opening", requireNotNull(total))
            Line("From",source?.let(pos::label) ?: "New cash")
            ChangedBalances(home,result)
            Line("Unassigned after",money(result.cursor.position.on(home.today).pending.values.total()))
            val current = command.revision == home.cursor.revision && command.today == home.today
            if (!current) Text("The day or balances changed. Review the opening again.")
            Primary("Confirm opening", current && !reviewing) { model.submit(command,dismiss) }
            TextButton(close) { Text("Keep editing") }
            return@Panel
        }
        Input("Opening time in Manila · HH:mm",hour,{ hour = it })
        if (start != null) Text(start.atZone(zone).toLocalDateTime().toString().replace('T',' '))
        else Text("Enter the opening time in 24-hour format.")
        BalanceField("Funded from", pos, source, { source = it }, nullOption = "New cash")
        Input("Opening amount (₱)",raw,{ raw = it },true)
        Input("Note",note,{ note = it })
        val parts = amounts.filterValues { it.isNotBlank() }.mapValues { it.value.cents() ?: -1 }
        val sum = runCatching { parts.values.total() }.getOrNull()
        if (later) {
            Text("A later budget already exists. Assign the full opening now. Record any missed purchases separately and review their effect on these amounts.")
            if (home.active) Input("Add to today (₱)", amounts[CASH].orEmpty(), { amounts[CASH] = it },true)
            pos.accounts.filterValues { !it.archived }.forEach { (key,a) ->
                Input("Save to ${a.name} (₱)",amounts[key].orEmpty(),{ amounts[key] = it },true)
            }
            if (total != null && sum != null && sum >= 0) {
                if (sum > total) Line("Over by", money(sum - total)) else Line("Unassigned", money(total - sum))
            }
        } else Text("This amount will be available to assign when you start your next budget.")
        val valid = total != null && (source == null || total > 0) && start != null &&
            (!later || (sum == total && parts.values.all { it > 0 }))
        Primary("Review opening",valid && !reviewing) {
            reviewing = true
            model.launchChecked {
                try {
                    val cmd = home.missedOpening(requireNotNull(start),zone,model.clock.instant(),requireNotNull(total),
                        source,parts,note)
                    preview = cmd to model.store.preview(cmd)
                } finally { reviewing = false }
            }
        }
    }
}
