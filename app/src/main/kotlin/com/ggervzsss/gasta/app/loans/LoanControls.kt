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

// Activity, schedules and positions must refer to the same ledger revision.
// Keep the last complete pair mounted during a refresh, never across a restore.
internal data class LoanSnapshot(val home: Dashboard, val history: Map<String, LoanHistory>) {
    fun current(latest: Dashboard) = home.cursor.revision == latest.cursor.revision && home.today == latest.today
}

@Composable
internal fun rememberLoans(store: LedgerStore, home: Dashboard, onFailure: () -> Unit): LoanSnapshot? {
    val head = home.cursor
    var snapshot by remember(store, head.generation) { mutableStateOf<LoanSnapshot?>(null) }
    LedgerRead(store, head.generation, head.revision, home.today, onDismiss = onFailure) {
        val rows = withContext(Dispatchers.Default) { store.loanHistory(home.position) }
        snapshot = LoanSnapshot(home, rows)
    }
    return snapshot
}
