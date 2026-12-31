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
    val position: Position,
    // Earlier Room headers and backups omit this field. Preserve their exact encoding.
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val starter: StarterCatalog = StarterCatalog.Original,
) {
    constructor(generation: String, starter: StarterCatalog = StarterCatalog.Illustrated) :
        this(generation, position = Position(catalog = Catalog(starter.categories)), starter = starter)
}

data class Commit(val cursor: Cursor, val changed: List<Posted>, val removed: List<String>)

fun Command.affectedIds() = add.map { it.id } + replace.map { it.id } + remove

fun Command.requiresReplay(cursor: Cursor) =
    replace.isNotEmpty() || remove.isNotEmpty() || add.any { it.at < cursor.latestAt }

interface JournalView : Links {
    fun used(id: String): Boolean
    fun activeById(): Map<String, Posted>
}

fun Action.references(): List<String> = when (this) {
    is FundEntry -> listOfNotNull(fund)
    is InterestCredit -> listOfNotNull(held?.fund)
    is ChangeBill -> listOfNotNull(id)
    is Settlement -> listOfNotNull(group, link)
    is NoteItem -> listOfNotNull(sheet, receipt)
    is GroupBuy -> listOfNotNull(group, receipt)
    is GroupRefund -> listOfNotNull(group, receipt, link)
    is Release -> listOf(reserve)
    is Refill -> listOf(reserve)
    is Purchase -> listOfNotNull(held?.fund, reserve, billCycle?.substringBeforeLast(':'))
    is Refund -> listOfNotNull(receipt, held?.fund)
    is BundleLoans -> loans
    is SetLoanGroup -> (previous + loans).distinct()
    is LabelLoans -> loans
    is LoanDates -> listOf(loan)
    is Repay -> listOfNotNull(loan, link) + components.keys + offsets.keys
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
fun evaluate(cursor: Cursor, command: Command, now: Instant, view: JournalView, legacySnapshot: Boolean = false): Commit {
    require(cursor.generation == command.generation) { "Ledger replaced. Reopen this screen." }
    require(command.revision == cursor.revision) { "Balances changed. Review this entry again." }
    require(command.today == budgetDay(now).toString()) { "The budget day changed. Review the date." }
    val additions = command.add
    val edits = command.replace.associateBy { it.id }
    val removed = command.remove.toSet()
    val targets = command.affectedIds()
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

    edits.keys.singleOrNull()?.let { id ->
        command.organizationChange(cursor, requireNotNull(view.find(id)))?.let { return it }
    }
    val rebuild = command.requiresReplay(cursor)
    val before = if (rebuild) view.activeById() else emptyMap()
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
    val start = if (rebuild) Cursor(cursor.generation, cursor.starter) else cursor
    var position = start.position
    var lastStart = start.lastStart
    var latestAt = start.latestAt
    val timeline = Timeline(if (rebuild) null else view)
    for ((order, entry) in ordered) {
        val step = Posting(entry, position, timeline, legacySnapshot).apply()
        position = step.position
        if (entry.action is Start) lastStart = entry.day
        latestAt = entry.at
        timeline.put(Posted(entry, order, step.effect))
    }
    if (lastStart != null) require(position.pending.keys.none { it < lastStart }) {
        "Carry the full remaining balance into the next budget."
    }
    for (entry in additions + command.replace) {
        val purchase = entry.action as? Purchase ?: continue
        if (purchase.noteCredit != 0L && (before[entry.id]?.entry?.action as? Purchase)?.noteCredit != purchase.noteCredit) {
            require(timeline.dependents(entry.id).any { it.entry.action is NoteItem }) {
                "Apply contributions from the original note."
            }
        }
    }
    for ((id, row) in timeline.entries) {
        if ((row.entry.action as? Purchase)?.groupShare != null) {
            require(timeline.dependents(id).singleOrNull()?.entry?.action is GroupBuy) {
                "Review the group expense and personal receipt together."
            }
        }
    }
    if (rebuild) protectLinkedHistory(cursor.position, position, before, timeline.entries)
    val next = cursor.copy(
        revision = Math.incrementExact(cursor.revision), sequence = sequence, latestAt = latestAt,
        lastStart = lastStart, position = position,
    )
    return Commit(next, timeline.entries.values.filter { it != before[it.entry.id] }, command.remove)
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
        require(a != null && b != null && a.origin == b.origin && a.direction == b.direction &&
            (a.originalPerson ?: a.person) == (b.originalPerson ?: b.person)) {
            "Review the linked repayment before changing this person or debt direction."
        }
    }
    for ((id, row) in after) {
        val original = before[id]?.entry?.action ?: continue
        when (val action = row.entry.action) {
            is Repay -> {
                require(original is Repay && original.loan == action.loan)
                require(original.components.keys == action.components.keys)
                require(original.offsets == action.offsets) { "Undo the original offset before reallocating it." }
                action.offsets.keys.forEach(::checkDebt)
                action.components.keys.forEach(::checkDebt)
                checkDebt(action.loan)
            }
            is LoanDates -> checkDebt(action.loan)
            is BundleLoans -> action.loans.forEach(::checkDebt)
            is SetLoanGroup -> action.references().forEach(::checkDebt)
            is LabelLoans -> action.loans.forEach(::checkDebt)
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
                        old.paidByOthers.find { it.id == share }?.person == new.paidByOthers.find { it.id == share }?.person) {
                        "Review this participant’s refund first."
                    }
                }
            }
            else -> Unit
        }
    }
}
