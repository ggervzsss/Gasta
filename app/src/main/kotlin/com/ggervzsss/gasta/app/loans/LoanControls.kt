package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.LedgerRead
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val shortDate = DateTimeFormatter.ofPattern("MMM d")
internal val fullDate = DateTimeFormatter.ofPattern("MMM d, uuuu")

internal fun LocalDate.dueLabel(today: LocalDate) = when {
    this == today -> "Due today"
    this < today -> "Overdue · " + format(shortDate)
    else -> "Due " + format(shortDate)
}

internal fun loanArt(label: String): Int {
    val name = label.lowercase()
    return when {
        "repair" in name || "laptop" in name -> R.drawable.art_laptop
        "bike" in name -> R.drawable.art_bike
        "phone" in name -> R.drawable.art_phone
        "concert" in name || "ticket" in name -> R.drawable.art_tickets
        "rent" in name || "home" in name -> R.drawable.art_home
        "trip" in name -> R.drawable.art_trip
        "food" in name || "lunch" in name || "dinner" in name -> R.drawable.art_food
        "tuition" in name || "school" in name -> R.drawable.art_book
        "gift" in name -> R.drawable.art_gift
        else -> R.drawable.art_receipt
    }
}

@Composable
internal fun rememberLoans(store: LedgerStore, home: Dashboard): Map<String, LoanHistory>? {
    val debts = home.position.debts
    var loans by remember(home.cursor.generation) { mutableStateOf<Map<String, LoanHistory>?>(null) }
    LedgerRead(home.cursor.generation, home.cursor.revision) {
        loans = withContext(Dispatchers.Default) { store.loanHistory(home.position) }
    }
    return loans?.takeIf { indexed -> indexed.size == debts.size && debts.all { (id, debt) -> indexed[id]?.debt == debt } }
}

@Composable
internal fun UnderlinedTabs(labels: List<String>, active: Int, amounts: List<Long>? = null, change: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.Bottom) {
        labels.forEachIndexed { i, label ->
            val selected = i == active
            val color = if (selected) colors.primary else colors.onSurfaceVariant
            Column(Modifier.weight(1f).selectable(selected, role = Role.Tab, onClick = { change(i) }),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.heightIn(min = 48.dp).padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, color = color, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                    if (amounts != null) Text(money(amounts[i]), color = if (selected) color else colors.onSurface,
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(thickness = if (selected) 3.dp else 1.dp,
                    color = if (selected) colors.primary else LocalGastaColors.current.hairline)
            }
        }
    }
}

@Composable
internal fun PrincipalProgress(paid: Long, total: Long) {
    val colors = MaterialTheme.colorScheme
    val fraction = if (total <= 0L) 0f else (paid.toDouble() / total).toFloat().coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainer)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(colors.primary))
    }
}
