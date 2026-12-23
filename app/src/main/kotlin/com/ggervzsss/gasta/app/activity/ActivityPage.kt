package com.ggervzsss.gasta.app.activity

import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

suspend fun LedgerStore.all(period: Period): List<Posted> = buildList {
    do {
        val page = read(period, 250, size)
        addAll(page)
    } while (page.size == 250)
}

internal data class SearchPage(val rows: List<Posted> = emptyList(), val offset: Int = 0, val more: Boolean = true)

/** Resume after the last examined row, even for a sparse filter. */
internal suspend fun LedgerStore.activityPage(
    period: Period, previous: SearchPage, count: Int, matches: (Posted) -> Boolean,
) = withContext(Dispatchers.Default) {
    val result = previous.rows.toMutableList()
    var offset = previous.offset
    var more = previous.more
    while (more && result.size < count) {
        ensureActive()
        val batch = read(period, 150, offset)
        more = batch.size == 150
        for (row in batch) {
            if (matches(row)) {
                if (result.size == count) {
                    more = true
                    break
                }
                result += row
            }
            offset++
        }
        if (more && result.size == count) break
    }
    SearchPage(result, offset, more)
}
