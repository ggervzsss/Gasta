package com.ggervzsss.gasta.ledger

enum class ShareKind { Treat, TreatReceived, Lent, Contribution }

// A name groups receipts for display only. Debt operations always use the original share ID.
private val spaces = Regex("\\s+")
fun personKey(name: String) = name.trim().replace(spaces, " ").lowercase()

data class PeopleEvent(
    val receipt: String, val day: String, val category: String?, val name: String,
    val kind: ShareKind, val cents: Long, val outstanding: Long = 0,
) {
    val person = personKey(name)
}

data class PeopleTotals(val events: List<PeopleEvent>) {
    val amounts = events.groupBy { it.kind }.mapValues { (_, group) -> group.map { it.cents }.total() }
    val outstanding = events.map { it.outstanding }.total()
    val receipts = events.distinctBy { it.receipt }.size
    operator fun get(kind: ShareKind) = amounts[kind] ?: 0L
}

/** Feed effective postings newest first. Only reductions through the selected end date
 * affect the outstanding amount on advances originating in this period. */
class PeopleReportBuilder {
    private val events = mutableListOf<PeopleEvent>()
    private val reductions = mutableMapOf<String, Long>()

    private fun reduce(id: String, cents: Long) {
        reductions[id] = Math.addExact(reductions[id] ?: 0L, cents)
    }

    fun add(row: Posted) {
        val entry = row.entry
        when (val action = entry.action) {
            is External -> action.contributor?.let {
                events.add(PeopleEvent(entry.id, entry.day, null, it, ShareKind.Contribution, action.cents))
            }
            is Repay -> {
                action.portions().forEach(::reduce)
                action.offsets.forEach(::reduce)
            }
            is Refund -> action.others.forEach(::reduce)
            is CloseDebt -> reduce(action.loan, action.cents)
            is Purchase -> {
                fun record(kind: ShareKind, shares: List<PersonAmount>) {
                    for (share in shares) {
                        val owed = if (kind == ShareKind.Lent)
                            (share.cents - (reductions[share.id] ?: 0L)).coerceAtLeast(0L) else 0L
                        events.add(PeopleEvent(entry.id, entry.day, action.category, share.person.trim(),
                            kind, share.cents, owed))
                    }
                }
                record(ShareKind.Treat, action.treated)
                record(ShareKind.TreatReceived, action.treatsReceived)
                record(ShareKind.Lent, action.advanced)
                record(ShareKind.Contribution, action.contributions)
            }
            else -> Unit
        }
    }

    fun build() = events.toList()
}
