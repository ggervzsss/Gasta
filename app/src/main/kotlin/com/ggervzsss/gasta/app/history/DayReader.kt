package com.ggervzsss.gasta.app.history

import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.activity.continueDay
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import kotlinx.coroutines.*

internal class HistoryDay(
    val date: String, val revision: Long, val sunday: LocalDate, val marks: Set<LocalDate>,
    val rows: List<Posted>, val summary: HistoryMoney,
)

/** Start at most one page while the menu or destination opens.
 * The screen takes ownership on entry. Later date changes remain cancellable
 * and use LedgerRead's normal retry path. Accessed only on the main thread. */
internal class DayReader(private val store: LedgerStore, private val scope: CoroutineScope) {
    private var owner: Dashboard? = null
    private var today: HistoryDay? = null
    private var opening: Deferred<List<Posted>>? = null

    fun reset() {
        opening?.cancel()
        opening = null
        today = null
        owner = null
    }

    fun cached(home: Dashboard, date: String) = today?.takeIf { owner === home && date == it.date }

    fun prepare(home: Dashboard) {
        if (owner === home && (today != null || opening != null)) return
        reset()
        owner = home
        opening = scope.async(Dispatchers.Default) {
            store.read(Period(home.today, home.today), 500)
        }
    }

    suspend fun read(home: Dashboard, date: String, previous: HistoryDay?): HistoryDay {
        cached(home, date)?.let { return it }
        if (owner !== home) {
            reset()
            owner = home
        }
        val pending = opening
        opening = null
        val first = if (pending != null && date == home.today) {
            try { pending.await() } finally { pending.cancel() }
        } else {
            pending?.cancel()
            null
        }
        val result = load(home, date, previous, first)
        if (owner === home && date == home.today && result.rows.size <= 750) today = result
        return result
    }

    private suspend fun load(
        home: Dashboard, date: String, previous: HistoryDay?, first: List<Posted>?,
    ) = withContext(Dispatchers.Default) {
        val sunday = LocalDate.parse(date).sunday()
        val revision = home.cursor.revision
        val marks = previous?.takeIf { it.sunday == sunday && it.revision == revision }?.marks
            ?: store.activityDays(sunday, sunday.plusDays(6))
        val period = Period(date, date)
        val rows = when {
            first == null -> store.all(period)
            first.size < 500 -> first
            else -> store.continueDay(period, first)
        }
        HistoryDay(date, revision, sunday, marks, rows, historyMoney(date, rows))
    }
}
