package com.ggervzsss.gasta.app.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.BudgetActions
import com.ggervzsss.gasta.app.design.BudgetAmount
import com.ggervzsss.gasta.app.design.BudgetCard
import com.ggervzsss.gasta.app.design.HomeControls
import com.ggervzsss.gasta.app.design.LocalBudgetColors
import com.ggervzsss.gasta.ledger.Dashboard
import com.ggervzsss.gasta.ledger.Position
import com.ggervzsss.gasta.ledger.money
import com.ggervzsss.gasta.ledger.total
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    home: Dashboard,
    masked: Boolean,
    onMask: () -> Unit,
    onSettings: () -> Unit,
    onSetup: () -> Unit,
    onAccount: () -> Unit,
    onRollover: () -> Unit,
    onAdd: () -> Unit,
    onDecrease: () -> Unit,
    onTransfer: () -> Unit,
    onHistory: () -> Unit,
    onReceipt: (String) -> Unit,
    onBudget: () -> Unit,
    onEntry: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    entryModifier: Modifier = Modifier,
) {
    val position = home.position
    val hasAccount = position.accounts.values.any { !it.archived }
    Surface(modifier.fillMaxSize()) {
        Column(
            // systemBarsPadding includes the navigation bar, including landscape side navigation.
            modifier = Modifier.systemBarsPadding().displayCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LazyColumn(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp, start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Gasta",
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                        IconButton(onClick = onSettings) {
                            Icon(painterResource(R.drawable.ic_settings), "Settings", Modifier.size(22.dp))
                        }
                    }
                }
                item {
                    BudgetCard {
                        when {
                            home.active -> ActiveBudget(
                                position, masked, hasAccount, onMask, onAdd, onDecrease, onTransfer,
                            )
                            position.pending.isNotEmpty() -> PendingBudget(home, masked, onMask, onRollover)
                            else -> NewBudget(home, hasAccount, masked, onMask, onSetup)
                        }
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Today",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.semantics { heading() },
                        )
                        if (home.cursor.revision > 0) {
                            TextButton(onClick = onHistory) {
                                Text("View all", style = MaterialTheme.typography.labelMedium)
                                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp))
                            }
                        }
                    }
                }
                if (home.recent.isEmpty()) {
                    item {
                        EmptyLog(hasAccount, position.pending.isNotEmpty(), onAccount)
                    }
                }
                items(home.recent, key = { it.entry.id }) { row ->
                    ActivityRow(row, position, masked) { onReceipt(row.entry.id) }
                }
            }
            HomeControls(
                onBudget, onEntry, onMenu,
                modifier = Modifier.padding(bottom = 8.dp),
                entryModifier = entryModifier,
            )
        }
    }
}

@Composable
private fun ActiveBudget(
    position: Position,
    masked: Boolean,
    hasAccount: Boolean,
    onMask: () -> Unit,
    onAdd: () -> Unit,
    onDecrease: () -> Unit,
    onTransfer: () -> Unit,
) {
    val available = position.available
    val reserved = position.reserved
    BudgetLabel(if (position.cash == 0L) "Budget spent" else "Available today", masked, onMask)
    BudgetAmount(if (masked) HIDDEN else money(available))
    when {
        reserved > 0L -> {
            val purpose = position.reserves.values.singleOrNull { it.cents > 0 }?.purpose
            val label = buildString {
                if (available == 0L) append("All ")
                append(if (masked) HIDDEN else money(reserved))
                append(" set aside")
                if (!masked && purpose != null) append(" for $purpose")
            }
            BudgetMessage(label)
        }
        position.cash == 0L -> BudgetMessage(
            if (hasAccount) "Add funds or pay from an account." else "Add funds to keep spending.",
        )
    }
    Column(Modifier.padding(top = 14.dp)) {
        BudgetActions(onAdd, onDecrease, onTransfer, canDecrease = available > 0, canTransfer = available > 0)
    }
}

private val shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

@Composable
private fun PendingBudget(home: Dashboard, masked: Boolean, onMask: () -> Unit, onRollover: () -> Unit) {
    val pending = home.position.pending
    val date = pending.keys.singleOrNull()?.let { LocalDate.parse(it) }
    val yesterday = LocalDate.parse(home.today).minusDays(1)
    val label = when (date) {
        null -> "Earlier budgets"
        yesterday -> "Yesterday · ${date.format(shortDate)}"
        else -> "Left over · ${date.format(shortDate)}"
    }
    BudgetLabel(label, masked, onMask)
    BudgetAmount(if (masked) HIDDEN else money(pending.values.total()))
    BudgetMessage("Left to assign before starting today.")
    PrimaryAction(if (date == yesterday) "Review yesterday" else "Review leftovers", onRollover)
}

@Composable
private fun NewBudget(
    home: Dashboard,
    hasAccount: Boolean,
    masked: Boolean,
    onMask: () -> Unit,
    onSetup: () -> Unit,
) {
    BudgetLabel("Daily budget", masked, onMask)
    Text(
        if (home.recent.isEmpty()) "No budget yet" else "No cash budget",
        modifier = Modifier.padding(horizontal = 6.dp),
        style = MaterialTheme.typography.headlineMedium,
        fontSize = 29.sp,
        lineHeight = 37.sp,
    )
    BudgetMessage(
        when {
            home.position.accounts.values.any { !it.archived && it.balance > 0L } -> "You can still pay from an account."
            hasAccount -> "Start with new cash or fund an account."
            else -> "Start with cash or add an account."
        },
    )
    PrimaryAction("Set today’s budget", onSetup)
}

@Composable
private fun BudgetLabel(label: String, masked: Boolean, onMask: () -> Unit) {
    Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f, fill = false))
        IconButton(onClick = onMask) {
            Icon(
                painterResource(if (masked) R.drawable.ic_eye_off else R.drawable.ic_eye),
                if (masked) "Show amounts" else "Hide amounts",
                Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun BudgetMessage(message: String) {
    Text(
        message,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 5.dp),
    )
}

@Composable
private fun PrimaryAction(label: String, onClick: () -> Unit) {
    val colors = LocalBudgetColors.current
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colors.action, contentColor = colors.onCard),
    ) {
        Text(label, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp))
    }
}

@Composable
private fun EmptyLog(hasAccount: Boolean, pending: Boolean, onAccount: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = MaterialTheme.shapes.large,
        ) {
            Icon(painterResource(R.drawable.ic_receipt), null, Modifier.padding(15.dp).size(27.dp))
        }
        Text("No activity yet", style = MaterialTheme.typography.titleMedium)
        Text(
            when {
                pending -> "Today’s log starts fresh at 4 AM."
                hasAccount -> "Tap + to record an expense."
                else -> "Your purchases and transfers will appear here."
            },
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!hasAccount) {
            TextButton(onClick = onAccount) { Text("Add an opening balance") }
        }
    }
}
