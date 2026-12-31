package com.ggervzsss.gasta.app.loans

import androidx.compose.runtime.*
import com.ggervzsss.gasta.app.GastaModel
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
    fun current(latest: Dashboard) = home.cursor.generation == latest.cursor.generation &&
        home.cursor.revision == latest.cursor.revision && home.today == latest.today
}

@Composable
internal fun rememberLoans(model: GastaModel, home: Dashboard, onFailure: () -> Unit): LoanSnapshot? {
    val head = home.cursor
    var snapshot by remember(model, head.generation) {
        mutableStateOf(model.recentLoans?.takeIf { it.home === home })
    }
    if (snapshot?.current(home) != true) LedgerRead(model, head.generation, head.revision, home.today, onDismiss = onFailure) {
        val rows = withContext(Dispatchers.Default) { model.store.loanHistory(home.position) }
        val result = LoanSnapshot(home, rows)
        snapshot = result
        if (model.home.value === home) model.recentLoans = result
    }
    return snapshot
}
