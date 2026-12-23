package com.ggervzsss.gasta.app.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.activity.title
import com.ggervzsss.gasta.app.design.Choice
import com.ggervzsss.gasta.app.design.LoadingStatus
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val movementDate = DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm a")

internal fun Posted.movementLabel(position: Position): String {
    val account = effect.changes.keys.single()
    return listOf(entry.note, position.label(account), LocalDateTime.parse(entry.localTime).format(movementDate),
        "#$sequence").filter { it.isNotEmpty() }.joinToString(" · ")
}

private fun Posted.linkOwner(position: Position) = when (val action = entry.action) {
    is Repay -> position.debts[action.loan]?.person
    is GroupRefund -> position.groups[action.group]?.definition?.title
    is Settlement -> position.groups[action.group]?.definition?.title
    else -> null
} ?: title(position)

/** Keep one page in composition, including unavailable matches so the user
 * can tell why a recorded credit or debit cannot be selected twice. */
@Composable
internal fun MovementPicker(
    home: Dashboard, model: GastaModel, amount: Long, selected: String?, paidAt: Long? = null,
    choose: (String) -> Unit,
) {
    if (amount == 0L) {
        Text("Enter the amount to look for a payment.")
        return
    }
    var offset by remember(amount, home.cursor.revision) { mutableIntStateOf(0) }
    var rows by remember(amount, home.cursor.revision, offset) { mutableStateOf<List<MovementCandidate>?>(null) }
    LedgerRead(amount, home.cursor.revision, offset) { rows = model.store.movementChoices(amount, offset) }
    val page = rows
    val direction = if (amount > 0) "Received" else "Sent"
    val label = direction + " · " + money(kotlin.math.abs(amount))
    Text(label, style = MaterialTheme.typography.titleMedium)
    if (page == null) {
        LoadingStatus("Finding recorded payments")
        return
    }
    if (page.isEmpty()) Text(if (offset > 0) "No earlier matches." else
        "No matching movement. Check the amount and direction or choose a different payment method.")
    else Text("Choose one transaction. Your balance won’t change again.", style = MaterialTheme.typography.bodyMedium)
    for ((movement, linked) in page) {
        val reason = when {
            linked != null -> "Already linked · " + linked.linkOwner(home.position)
            paidAt != null && movement.entry.at > paidAt -> "After the selected payment time"
            else -> null
        }
        val caption = movement.movementLabel(home.position)
        if (reason == null) {
            Choice(caption, label, selected == movement.entry.id) { choose(movement.entry.id) }
        } else {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(caption, style = MaterialTheme.typography.bodyLarge)
                Text(reason, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Row {
        if (offset > 0) TextButton({ offset -= 50 }) { Text("Newer matches") }
        if (page.size == 50) TextButton({ offset += 50 }) { Text("Earlier matches") }
    }
}
