package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.app.design.decimal
import com.ggervzsss.gasta.ledger.*

internal val Plan.recipientLabel get() = when (recipients.size) {
    0 -> "Optional"
    1 -> recipients.single().name
    else -> "${recipients.size} people"
}

internal val Plan.recipientDetail: String? get() {
    val shares = recipients
    if (shares.isEmpty()) return null
    val type = shares.map { it.role.label }.distinct().singleOrNull() ?: "Mixed"
    val total = runCatching { shares.map { parsePesos(it.amount) }.total() }.getOrNull()
    return type + " · " + (total?.let(::money) ?: "Review amounts")
}

internal fun List<Part>.allocated() = map { parsePesos(it.amount) }.total()

/** Keep custom shares unchanged. Allocate any spare centavos in visible order. */
internal fun List<Part>.divide(amount: Long, fixed: List<String> = emptyList()): List<Part>? {
    if (isEmpty()) return emptyList()
    val locked = filter { it.id in fixed }
    val left = amount - locked.allocated()
    val count = size - locked.size
    if (count == 0) return takeIf { left == 0L }
    if (left < count) return null
    val shares = splitEqually(left, count).iterator()
    return map { if (it.id in fixed) it else it.copy(amount = shares.next().decimal()) }
}
