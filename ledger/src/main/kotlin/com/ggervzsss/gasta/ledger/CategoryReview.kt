package com.ggervzsss.gasta.ledger

/** The preview is a single revision-bound correction. Never submit a partial match set. */
sealed interface CategoryReview {
    data object Empty : CategoryReview
    data object TooMany : CategoryReview
    data class Ready(val command: Command) : CategoryReview
}

suspend fun LedgerStore.reviewCategory(home: Dashboard, from: String, to: String?, period: Period): CategoryReview {
    val catalog = home.position.catalog
    val target = catalog.category(to)
    require(catalog.category(from) != null && from != to && (to == null || target?.archived == false)) {
        "The categories changed. Choose them again."
    }
    require(period.account == null && period.from <= period.through && period.through <= home.today)
    val edits = mutableListOf<Entry>()
    var offset = 0
    do {
        val page = read(period, 100, offset)
        for (row in page) {
            val original = row.entry.action as? Purchase ?: continue
            if (original.category != from) continue
            if (edits.size == 100) return CategoryReview.TooMany
            edits += row.entry.copy(action = original.copy(category = to, categorySnapshot = target))
        }
        offset += page.size
    } while (page.size == 100)
    if (edits.isEmpty()) return CategoryReview.Empty
    val cmd = home.command(replace = edits, reason = "Reclassify previous expenses")
    preview(cmd)
    return CategoryReview.Ready(cmd)
}
