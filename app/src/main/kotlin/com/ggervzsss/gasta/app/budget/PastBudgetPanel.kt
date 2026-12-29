package com.ggervzsss.gasta.app.budget

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

/** Deliberately separate a missed cash opening from a payment made from an account. */
@Composable
fun PastBudgetPanel(
    home: Dashboard, model: GastaModel, day: String, dismiss: () -> Unit,
) {
    var raw by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var hour by rememberSaveable { mutableStateOf("04:00") }
    val later = home.cursor.lastStart?.let { it > day } == true
    val pos = home.position
    val zone = MANILA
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
        ProtectSheetChanges(preview == null && (raw.isNotEmpty() || source != null || note.isNotEmpty() || hour != "04:00"))
        Text("Budget day · " + displayDay(day) + " · " + day.take(4))
        preview?.let { (command, result) ->
            Text("This records the missed opening. No payment is sent.")
            MoneyHero(R.drawable.art_wallet, "Opening", requireNotNull(total))
            Line("From",source?.let(pos::label) ?: "New cash")
            ChangedBalances(home,result)
            Line("Pending carry-over",money(result.cursor.position.on(home.today).pending.values.total()))
            val current = command.revision == home.cursor.revision && command.today == home.today
            if (!current) Text("The day or balances changed. Review the opening again.")
            Primary("Confirm opening", current && !reviewing) { model.submit(command,dismiss) }
            TextButton(close) { Text("Keep editing") }
            return@Panel
        }
        ClockField("Opening time in Manila", hour) { hour = it }
        if (start != null) Text(start.atZone(zone).toLocalDateTime().toString().replace('T',' '))
        else Text("Enter the opening time in 24-hour format.")
        BalanceField("Funded from", pos, source, { source = it }, nullOption = "New cash")
        Input("Opening amount (₱)",raw,{ raw = it },true)
        Input("Note",note,{ note = it })
        val needsBudget = later && !home.active && total != null && total > 0
        Text(when {
            needsBudget -> "Start today’s budget first to receive the carry-over."
            later -> "The full opening will carry into today’s budget. Record missed purchases separately."
            else -> "Any remaining cash will carry into your next budget."
        })
        val valid = total != null && (source == null || total > 0) && start != null && !needsBudget
        Primary("Review opening",valid && !reviewing) {
            reviewing = true
            model.launchChecked {
                try {
                    val cmd = home.missedOpening(requireNotNull(start),zone,model.clock.instant(),requireNotNull(total),
                        source,note)
                    preview = cmd to model.store.preview(cmd)
                } finally { reviewing = false }
            }
        }
    }
}
