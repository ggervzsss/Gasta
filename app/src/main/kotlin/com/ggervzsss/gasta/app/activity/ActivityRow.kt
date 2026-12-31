package com.ggervzsss.gasta.app.activity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.Illustration
import com.ggervzsss.gasta.app.design.LocalGastaColors
import com.ggervzsss.gasta.app.design.catalogArt
import com.ggervzsss.gasta.ledger.FundEntry
import com.ggervzsss.gasta.ledger.fundId
import com.ggervzsss.gasta.ledger.CASH
import com.ggervzsss.gasta.ledger.Claim
import com.ggervzsss.gasta.ledger.CloseDebt
import com.ggervzsss.gasta.ledger.Direction
import com.ggervzsss.gasta.ledger.External
import com.ggervzsss.gasta.ledger.FlowKind
import com.ggervzsss.gasta.ledger.Hold
import com.ggervzsss.gasta.ledger.InterestCredit
import com.ggervzsss.gasta.ledger.kind
import com.ggervzsss.gasta.ledger.LoanType
import com.ggervzsss.gasta.app.loans.art
import com.ggervzsss.gasta.app.loans.label
import com.ggervzsss.gasta.ledger.Loan
import com.ggervzsss.gasta.ledger.Move
import com.ggervzsss.gasta.ledger.OpenAccount
import com.ggervzsss.gasta.ledger.Position
import com.ggervzsss.gasta.ledger.Posted
import com.ggervzsss.gasta.ledger.Purchase
import com.ggervzsss.gasta.ledger.Refill
import com.ggervzsss.gasta.ledger.Refund
import com.ggervzsss.gasta.ledger.Release
import com.ggervzsss.gasta.ledger.Repay
import com.ggervzsss.gasta.ledger.Settlement
import com.ggervzsss.gasta.ledger.Start
import com.ggervzsss.gasta.ledger.UpdateAccount
import com.ggervzsss.gasta.ledger.money
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun Position.names(sources: Map<String, Long>): String =
    sources.keys.joinToString(" + ") { label(it) }

internal fun Purchase.categoryLabel(position: Position): String =
    categorySnapshot?.name ?: position.catalog.category(category)?.name ?: "General"

fun Posted.title(position: Position): String = when (val action = entry.action) {
    is Purchase -> entry.note.ifBlank { action.categorySnapshot?.name ?: position.catalog.category(action.category)?.name ?: "Expense" }
    is Start -> when {
        action.sources.isEmpty() -> "Daily budget"
        action.fresh == 0L -> "From ${position.names(action.sources)}"
        else -> "New cash + ${position.names(action.sources)}"
    }
    is Claim -> if (action.destination == CASH) "Carry over" else "Saved to ${position.label(action.destination)}"
    is OpenAccount -> "Opened ${action.name}"
    is UpdateAccount -> if (action.archived) "Archived ${action.name}" else "Updated ${action.name}"
    is Move -> when {
        action.destination == CASH -> "From ${position.names(action.sources)}"
        action.sources.keys.singleOrNull() == CASH -> "To ${position.label(action.destination)}"
        else -> "${position.names(action.sources)} → ${position.label(action.destination)}"
    }
    is Hold -> "Set aside · ${action.purpose}"
    is Release -> if (action.cents == null) "Released remaining reserve" else "Released money"
    is Refill -> "Added to reserve"
    is External -> action.contributor?.let { "From " + it } ?: when (action.kind) {
        FlowKind.Deposit -> "Deposit to ${position.label(action.account)}"
        FlowKind.Withdrawal -> "Withdrawal from ${position.label(action.account)}"
        FlowKind.OutsideTransfer -> "Sent from ${position.label(action.account)}"
        FlowKind.Increase -> "Added to budget"
        FlowKind.Decrease -> "Decreased budget"
        FlowKind.Interest -> "Interest · ${position.label(action.account)}"
    }
    is Loan -> {
        val person = position.debts[entry.id]?.person ?: action.person
        if (action.kind == LoanType.Purchase) "Financed purchase"
        else if (action.direction == Direction.IOwe) "Borrowed from $person" else "Lent to $person"
    }
    is Repay -> if (action.offsets.isNotEmpty()) "Debt offset" else if (effect.principalReceived > 0L) "Repayment received" else "Loan repayment"
    is CloseDebt -> if (action.gift) "Forgiven as a gift" else "Written off as a loss"
    is Refund -> "Credit to ${position.label(action.destination)}"
    is Settlement -> "Group settlement"
    is FundEntry -> action.kind.label
    is InterestCredit -> "Interest · ${position.label(action.account)}"
    else -> "Activity"
}

private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val datedClock = DateTimeFormatter.ofPattern("MMM d · h:mm a", Locale.ENGLISH)

private fun Posted.timestamp(): String {
    val timestamp = LocalDateTime.parse(entry.localTime)
    val format = if (timestamp.toLocalDate().toString() == entry.day) clock else datedClock
    return timestamp.format(format)
}

private val lineBreaks = Regex("""\R+""")

internal fun Posted.activityCaption(position: Position, title: String): String? {
    val note = entry.note.trim().replace(lineBreaks, " ").takeUnless {
        it.isBlank() || it.equals(title, ignoreCase = true)
    }
    val held = position.funds[entry.fundId()]
    val detail = if (held != null) "Held funds · " + held.title else when (val action = entry.action) {
        is Purchase -> when {
            action.treatsReceived.isNotEmpty() -> when {
                action.sources.isNotEmpty() || action.borrowed.isNotEmpty() || action.contributions.isNotEmpty() -> "Split"
                action.treatsReceived.size == 1 -> "Treat from " + action.treatsReceived.single().person
                else -> "Treat for me"
            }
            action.sources.isEmpty() -> if (action.borrowed.isNotEmpty()) "Borrowed" else "Contributed"
            action.sources.size > 1 || action.borrowed.isNotEmpty() || action.contributions.isNotEmpty() -> "Split"
            action.sources.keys.singleOrNull() == CASH && note != null -> null
            else -> position.names(action.sources)
        }
        is Release -> position.reserves[action.reserve]?.purpose
        is Refill -> position.reserves[action.reserve]?.purpose
        is Loan -> action.kind.label
        is Repay -> when {
            action.offsets.isNotEmpty() -> "No money moved"
            action.link != null -> "Linked"
            action.account == null -> "Record only"
            else -> null
        }
        else -> null
    }
    return when {
        note == null -> detail
        detail == null || note.equals(detail, ignoreCase = true) -> note
        else -> "$note · $detail"
    }
}

internal data class ActivityAmount(val cents: Long, val signed: Boolean = true) {
    val incoming get() = signed && cents > 0
    fun text() = (if (incoming) "+" else "") + money(cents)
}

// A Home row shows the tracked payment. Never present a direct loan or another person's
// contribution as cash withdrawn from the owner's balances.
internal fun Posted.activityAmount(account: String? = null): ActivityAmount? {
    // A statement is always expressed from the selected balance's perspective.
    if (account != null) return effect.changes[account]?.let { ActivityAmount(it) }
    val cashChange = effect.changes[CASH]
    val singleChange = effect.changes.values.singleOrNull()
    return when (val action = entry.action) {
        is FundEntry -> when {
            action.cents == 0L -> null
            singleChange != null && singleChange != 0L -> ActivityAmount(singleChange)
            else -> ActivityAmount(action.cents, signed = false)
        }
        is Purchase -> if (effect.outflow > 0) ActivityAmount(-effect.outflow) else ActivityAmount(action.cents, signed = false)
        is Start -> cashChange?.let { ActivityAmount(it) }
        is Claim -> ActivityAmount(action.cents)
        is Move -> if (cashChange != null) ActivityAmount(cashChange) else ActivityAmount(effect.transfer, signed = false)
        is Hold -> ActivityAmount(action.cents, signed = false)
        is Release -> action.cents?.let { ActivityAmount(it, signed = false) }
        is Refill -> ActivityAmount(action.cents, signed = false)
        is Loan -> if (singleChange != null) ActivityAmount(singleChange) else ActivityAmount(action.cents, signed = false)
        is Repay -> if (singleChange != null) ActivityAmount(singleChange) else ActivityAmount(Math.addExact(action.principal, action.interest), signed = false)
        is CloseDebt -> ActivityAmount(action.cents, signed = false)
        else -> singleChange?.let { ActivityAmount(it) }
    }
}

internal fun Posted.activityTitle(position: Position, account: String?): String {
    val action = entry.action
    if (action is Purchase) return action.categoryLabel(position)
    if (account == null) return title(position)
    return when (action) {
        is Start -> if (account == CASH) title(position) else "To daily cash"
        is Move -> if (account == action.destination) "From " + position.names(action.sources)
            else "To " + position.label(action.destination)
        is Claim -> "From " + action.fromDay + " leftover"
        else -> title(position)
    }
}

internal fun Posted.activityArt(position: Position) = when (val action = entry.action) {
        is Purchase -> {
            // Category-led rows must survive later changes to the shortcut that recorded them.
            val catalog = position.catalog
            catalogArt[action.categorySnapshot?.icon]
                ?: catalogArt[catalog.category(action.category)?.icon]
                ?: action.preset?.let { id -> catalogArt[catalog.presets.find { it.id == id }?.icon] }
                ?: R.drawable.art_receipt
        }
        is Claim, is Start -> R.drawable.art_deposit
        is FundEntry -> R.drawable.art_shield
        is Refund -> R.drawable.art_refund
        is InterestCredit -> R.drawable.art_interest
        is External -> when (action.kind) {
            FlowKind.Deposit, FlowKind.Increase -> R.drawable.art_deposit
            FlowKind.Interest -> R.drawable.art_interest
            else -> R.drawable.art_withdraw
        }
        is Loan -> action.kind.art
        is Repay -> if (action.offsets.isNotEmpty()) R.drawable.art_offset else R.drawable.art_receipt
        is Move, is Settlement -> R.drawable.art_transfer
        else -> R.drawable.art_wallet
    }

@Composable
fun ActivityRow(
    row: Posted, position: Position, account: String? = null, enabled: Boolean = true,
    fundActivity: Boolean = false, personal: Boolean = false, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val title = remember(row, position, account) { row.activityTitle(position, account) }
    val caption = remember(row, position, title) { row.activityCaption(position, title) }
    val time = remember(row.entry.localTime, row.entry.day) { row.timestamp() }
    val amount = remember(row, account, fundActivity, personal) {
        val action = row.entry.action
        when {
            fundActivity && action is Purchase && action.held != null -> ActivityAmount(-requireNotNull(action.held).cents)
            fundActivity && action is InterestCredit && action.held != null -> ActivityAmount(requireNotNull(action.held).cents)
            personal && account != null -> row.effect.personal[account]?.let { ActivityAmount(it) }
            personal && action is InterestCredit -> ActivityAmount(row.effect.income)
            else -> row.activityAmount(account)
        }
    }
    val amountText = remember(amount) { amount?.text() }
    val palette = LocalGastaColors.current
    val icon = remember(row, position) { row.activityArt(position) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 71.dp)
            .padding(horizontal = 3.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Illustration(icon)
        val style = MaterialTheme.typography.titleMedium
        val amountColor = when {
            amount == null || !amount.signed -> scheme.onSurface
            amount.incoming -> scheme.primary
            amount.cents < 0 -> palette.debit
            else -> scheme.onSurface
        }
        // Give unusually wide amounts their own line instead of clipping money.
        Layout(modifier = Modifier.weight(1f), content = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (caption != null) Text(caption, style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (amountText != null) Text(amountText, style = style, color = amountColor)
                Text(time, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }) { children, constraints ->
            val width = constraints.maxWidth
            val value = children[1].measure(constraints.copy(minWidth = 0, minHeight = 0))
            val stack = value.width > width * 0.48f
            val space = if (stack) 0 else value.width + 8.dp.roundToPx()
            val available = (width - space).coerceAtLeast(0)
            val copy = children.first().measure(constraints.copy(minWidth = available, maxWidth = available))
            val height = if (stack) copy.height + 2.dp.roundToPx() + value.height
                else maxOf(copy.height, value.height)
            layout(width, height) {
                copy.placeRelative(0, if (stack) 0 else (height - copy.height) / 2)
                value.placeRelative(width - value.width, if (stack) height - value.height else (height - value.height) / 2)
            }
        }
    }
}
