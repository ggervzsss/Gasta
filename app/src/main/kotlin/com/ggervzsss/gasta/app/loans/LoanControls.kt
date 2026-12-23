package com.ggervzsss.gasta.app.loans

import androidx.compose.runtime.*
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.shortDate
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun LocalDate.dueLabel(today: LocalDate) = when {
    this == today -> "Due today"
    this < today -> "Overdue · " + format(shortDate)
    else -> "Due " + format(shortDate)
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
