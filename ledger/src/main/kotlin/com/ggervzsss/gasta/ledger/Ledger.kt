package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.Serializable

@Serializable
data class Cursor(
    val generation: String,
    val revision: Long = 0,
    val sequence: Long = 0,
    val latestAt: Long = Long.MIN_VALUE,
    val lastStart: String? = null,
    val position: Position = Position(),
)

data class Commit(val cursor: Cursor, val changed: List<Posted>, val removed: List<String>)

interface JournalView : Links {
    fun used(id: String): Boolean
    fun active(): List<Posted>
}

fun Action.references(): List<String> = when (this) {
    is ChangeBill -> listOfNotNull(id)
    is Settlement -> listOfNotNull(group, link)
    is GroupBuy -> listOf(group)
    is GroupRefund -> listOfNotNull(group, receipt, link)
    is Release -> listOf(reserve)
    is Refill -> listOf(reserve)
    is Purchase -> listOfNotNull(reserve, billCycle?.substringBeforeLast(':'))
    is Refund -> listOf(receipt)
    is BundleLoans -> loans
    is LoanDates -> listOf(loan)
    is Repay -> listOfNotNull(loan, link) + components.keys
    is CloseDebt -> listOf(loan)
    else -> emptyList()
}

private class Timeline(val base: Links?) : Links {
    val entries = linkedMapOf<String, Posted>()
    private val links = mutableMapOf<String, MutableList<Posted>>()
    fun put(row: Posted) {
        entries[row.entry.id] = row
        row.entry.action.references().forEach { links.getOrPut(it) { mutableListOf() }.add(row) }
    }

    override fun find(id: String) = entries[id] ?: base?.find(id)
    override fun dependents(id: String) = links[id].orEmpty() + base?.dependents(id).orEmpty()
}

/** Use a bounded read for an ordinary append. Revalidate the timeline on historical changes. */
fun evaluate(cursor: Cursor, command: Command, now: Instant, view: JournalView): Commit {
    require(cursor.generation == command.generation) { "Ledger replaced. Reopen this screen." }
    require(command.revision == cursor.revision) { "Balances changed. Review this entry again." }
    require(command.today == budgetDay(now).toString()) { "The budget day changed. Review the date." }
    val additions = command.add
    val edits = command.replace.associateBy { it.id }
    val removed = command.remove.toSet()
    val targets = (additions + command.replace).map { it.id } + command.remove
    require(command.id.isNotBlank() && targets.isNotEmpty() && targets.distinct().size == targets.size)
    if (edits.isNotEmpty() || removed.isNotEmpty()) require(command.reason.isNotBlank()) { "Explain this correction." }
    for (entry in additions + command.replace) {
        require(entry.id.isNotBlank() && entry.id != CASH)
        val instant = Instant.ofEpochMilli(entry.at)
        require(instant <= now) { "Choose a time that has already passed." }
        require(budgetDay(instant).toString() == entry.day)
        require(instant.atZone(ZoneId.of(entry.zone)).toLocalDateTime().toString() == entry.localTime)
    }
    additions.forEach { require(!view.used(it.id)) { "Entry already recorded." } }
    edits.forEach { (id, replacement) ->
        val old = requireNotNull(view.find(id)) { "This entry is no longer active." }
        require(old.entry.action::class == replacement.action::class) { "Keep the original transaction type." }
        if (replacement.action is Purchase) require((old.entry.action as Purchase).billCycle == replacement.action.billCycle) { "Keep the original bill cycle." }
    }
    removed.forEach { require(view.find(it) != null) { "This entry was already removed." } }

    val rebuild = edits.isNotEmpty() || removed.isNotEmpty() || additions.any { it.at < cursor.latestAt }
    val before = if (rebuild) view.active().associateBy { it.entry.id } else emptyMap()
    val ordered = mutableListOf<Pair<Long, Entry>>()
    var sequence = cursor.sequence
    before.values.forEach { row ->
        if (row.entry.id in removed) return@forEach
        val effective = edits[row.entry.id] ?: row.entry
        // A moved receipt joins the end of its new instant, after any existing opening or transfer.
        // An amount or description correction retains the original ordering and immutable entry ID.
        val tie = if (effective.at == row.entry.at) row.sequence else {
            sequence = Math.incrementExact(sequence)
            sequence
        }
        ordered += tie to effective
    }
    additions.forEach {
        sequence = Math.incrementExact(sequence)
        ordered += sequence to it
    }
    ordered.sortWith(compareBy({ it.second.at }, { it.first }))
    val start = if (rebuild) Cursor(cursor.generation) else cursor
    var position = start.position
    var lastStart = start.lastStart
    var latestAt = start.latestAt
    val timeline = Timeline(if (rebuild) null else view)
    for ((order, entry) in ordered) {
        val step = Posting(entry, position, timeline).apply()
        position = step.position
        if (entry.action is Start) lastStart = entry.day
        latestAt = entry.at
        timeline.put(Posted(entry, order, step.effect))
    }
    if (lastStart != null) require(position.pending.keys.none { it < lastStart }) {
        "Assign the entire leftover to savings or carry before starting another day."
    }
    if (rebuild) protectLinkedHistory(cursor.position, position, before, timeline.entries)
    val next = Cursor(cursor.generation, Math.incrementExact(cursor.revision), sequence, latestAt, lastStart, position)
    return Commit(next, timeline.entries.values.filter { it != before[it.entry.id] }, command.remove)
}

@Serializable
data class Record(val command: Command, val committedAt: Long)

/** The staging validator is also a deterministic reference implementation for repository tests. */
class Journal(generation: String) : JournalView {
    var cursor = Cursor(generation)
        private set
    private val records = linkedMapOf<String, Record>()
    private val rows = linkedMapOf<String, Posted>()
    private val seen = mutableSetOf<String>()
    private val edges = mutableMapOf<String, MutableSet<String>>()
    override fun used(id: String) = id in seen
    override fun find(id: String) = rows[id]
    override fun active() = rows.values.sortedWith(compareBy({ it.entry.at }, { it.sequence }))
    override fun dependents(id: String) = edges[id].orEmpty().mapNotNull { rows[it] }
    fun history() = records.values.toList()

    fun post(command: Command, now: Instant): Boolean {
        require(command.generation == cursor.generation) { "Ledger replaced." }
        records[command.id]?.let {
            require(it.command == command) { "This retry has different details." }
            return false
        }
        val commit = evaluate(cursor, command, now, this)
        for (id in commit.removed + commit.changed.map { it.entry.id }) {
            rows.remove(id)?.entry?.action?.references()?.forEach { edges[it]?.remove(id) }
        }
        for (row in commit.changed) {
            val id = row.entry.id
            rows[id] = row
            seen.add(id)
            row.entry.action.references().forEach { edges.getOrPut(it) { mutableSetOf() }.add(id) }
        }
        cursor = commit.cursor
        records[command.id] = Record(command, now.toEpochMilli())
        return true
    }
}

/** A valid total cannot authorize attaching someone else's payment to a different debt. */
private fun protectLinkedHistory(
    previous: Position,
    current: Position,
    before: Map<String, Posted>,
    after: Map<String, Posted>,
) {
    // A reversal may restore an exhausted reserve, but a later explicit release still wins.
    if (previous.cashDay == current.cashDay) {
        previous.reserves.filterValues { it.released }.keys.forEach { id ->
            if (current.reserves[id]?.released == false) {
                val finalRelease = before.values.lastOrNull { (it.entry.action as? Release)?.reserve == id }
                require(finalRelease?.entry?.id !in after.keys) { "Review the later reserve release before changing this purchase." }
            }
        }
    }
    fun checkDebt(id: String) {
        val a = previous.debts[id]
        val b = current.debts[id]
        require(a != null && b != null && a.origin == b.origin && a.person == b.person && a.direction == b.direction) {
            "Review the linked repayment before changing this person or debt direction."
        }
    }
    for ((id, row) in after) {
        val original = before[id]?.entry?.action ?: continue
        when (val action = row.entry.action) {
            is Repay -> {
                require(original is Repay && original.loan == action.loan)
                require(original.components.keys == action.components.keys)
                action.components.keys.forEach(::checkDebt)
                checkDebt(action.loan)
            }
            is LoanDates -> checkDebt(action.loan)
            is BundleLoans -> action.loans.forEach(::checkDebt)
            is CloseDebt -> {
                require(original is CloseDebt && original.loan == action.loan)
                checkDebt(action.loan)
            }
            is Refund -> {
                require(original is Refund && original.receipt == action.receipt)
                val old = before.getValue(action.receipt).entry.action as Purchase
                val new = after.getValue(action.receipt).entry.action as Purchase
                for (share in action.others.keys.intersect(original.others.keys)) {
                    require(old.advanced.find { it.id == share }?.person == new.advanced.find { it.id == share }?.person &&
                        old.contributions.find { it.id == share }?.person == new.contributions.find { it.id == share }?.person) {
                        "Review this participant’s refund first."
                    }
                }
            }
            else -> Unit
        }
    }
}
