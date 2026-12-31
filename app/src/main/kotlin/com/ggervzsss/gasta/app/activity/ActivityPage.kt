package com.ggervzsss.gasta.app.activity

import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

suspend fun LedgerStore.all(period: Period): List<Posted> = continueDay(period, emptyList())

internal suspend fun LedgerStore.continueDay(period: Period, first: List<Posted>): List<Posted> = buildList {
    addAll(first)
    do {
        val page = nextPage(period, 250, lastOrNull()?.pageKey())
        addAll(page)
    } while (page.size == 250)
}

internal data class SearchPage(val rows: List<Posted> = emptyList(), val after: PageKey? = null, val more: Boolean = true)

/** Resume after the last examined row, even for a sparse filter. */
internal suspend fun LedgerStore.activityPage(
    period: Period, previous: SearchPage, count: Int, matches: (Posted) -> Boolean,
) = withContext(Dispatchers.Default) {
    val result = previous.rows.toMutableList()
    var after = previous.after
    var more = previous.more
    while (more && result.size < count) {
        ensureActive()
        val batch = nextPage(period, 150, after)
        more = batch.size == 150
        for (row in batch) {
            if (matches(row)) {
                if (result.size == count) {
                    more = true
                    break
                }
                result += row
            }
            after = row.pageKey()
        }
        if (more && result.size == count) break
    }
    SearchPage(result, after, more)
}
