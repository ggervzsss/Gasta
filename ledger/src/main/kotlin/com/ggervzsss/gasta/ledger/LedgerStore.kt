package com.ggervzsss.gasta.ledger

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

data class Dashboard(val cursor: Cursor, val today: String, val recent: List<Posted>) {
    val position get() = cursor.position.on(today)
    val active get() = position.cashDay == today

    fun command(
        add: List<Entry> = emptyList(),
        replace: List<Entry> = emptyList(),
        remove: List<String> = emptyList(),
        reason: String = "",
        id: String = newId(),
    ) = Command(cursor.generation, cursor.revision, today, add, replace, remove, reason, id)
}

data class Period(val from: String, val through: String, val account: String? = null)

data class MovementCandidate(val movement: Posted, val linked: Posted?)

/** The last examined posting, including a tie-breaker for simultaneous entries. */
data class PageKey(val day: String, val at: Long, val sequence: Long)
fun Posted.pageKey() = PageKey(entry.day, entry.at, sequence)

enum class ActivityKind(val filter: String) { Expenses("Expenses"), Payments("Payments"), Loans("Loans") }

interface LedgerStore {
    val revisions: Flow<Long>
    suspend fun home(): Dashboard
    /** Position and date only. Background work does not display Home's receipt list. */
    suspend fun summary(): Dashboard
    suspend fun current(snapshot: Dashboard): Boolean
    suspend fun read(period: Period, limit: Int, offset: Int = 0): List<Posted>
    suspend fun pageAfter(period: Period, limit: Int, after: PageKey?, kind: ActivityKind?): List<Posted>
    suspend fun examples(kind: HistoryKind, before: java.time.Instant): List<Posted>
    suspend fun activityDays(from: LocalDate, through: LocalDate): Set<LocalDate>
    suspend fun claims(fromDay: String): List<Entry>
    suspend fun dependents(id: String): List<Posted>
    suspend fun relatedActivity(ids: Set<String>): List<Posted>
    suspend fun movementChoices(amount: Long, offset: Int = 0, includeLinked: Boolean = true): List<MovementCandidate>
    suspend fun matchingMovement(amount: Long, offset: Int = 0): List<Posted> =
        movementChoices(amount, offset, includeLinked = false).map { it.movement }
    suspend fun detail(id: String): Posted?
    suspend fun corrections(beforeRevision: Long = Long.MAX_VALUE): List<Record>
    suspend fun changes(id: String): List<Record>
    suspend fun preview(command: Command): Commit
    suspend fun save(command: Command)
    suspend fun committed(id: String): Boolean
    /** A lost save response is success only when the entire persisted request matches. */
    suspend fun confirmed(command: Command): Boolean
    suspend fun report(period: Period): Report
    suspend fun spendingOutlook(at: java.time.Instant, cursor: Cursor): SpendingOutlook?
    suspend fun people(period: Period): List<PeopleEvent>
    suspend fun reportWithPeople(period: Period): Pair<Report, List<PeopleEvent>>
    suspend fun sharedPurchases(before: Long): List<Purchase>
    suspend fun recentPeople(
        before: Long = Long.MAX_VALUE, preferred: (Purchase) -> List<PersonAmount> = { emptyList() },
    ): List<String> = sharedPurchases(before).recentNames(preferred)
}

fun List<Purchase>.recentNames(preferred: (Purchase) -> List<PersonAmount>): List<String> {
    val all = flatMap { it.treated + it.advanced + it.paidByOthers + it.borrowed }
    return (flatMap(preferred) + all).map { it.person.trim() }.distinctBy(::personKey).take(20)
}

suspend fun LedgerStore.nextPage(
    period: Period, limit: Int, after: PageKey?, kind: ActivityKind? = null,
): List<Posted> = if (after == null && kind == null) read(period, limit) else pageAfter(period, limit, after, kind)

/** Keep administrative entries and bank-only adjustments in History and statements.
 * Filter before limiting, so a batch of new accounts cannot crowd out today's expenses. */
fun Action.inDailyLog(): Boolean = when (this) {
    is Start, is Claim, is Hold, is Release, is Refill, is Move,
    is Loan, is Repay, is CloseDebt -> true
    is Purchase -> held == null || sources.isNotEmpty()
    is Refund -> held == null
    is FundEntry -> kind == FundKind.Keep
    is Settlement -> account != null
    is External -> contributor != null || kind == FlowKind.OutsideTransfer || kind == FlowKind.Increase || kind == FlowKind.Decrease
    else -> false
}

suspend fun LedgerStore.dailyLog(day: String, limit: Int = Int.MAX_VALUE): List<Posted> = buildList {
    require(limit > 0)
    val batchSize = minOf(limit, 250)
    var after: PageKey? = null
    while (size < limit) {
        val page = nextPage(Period(day, day), batchSize, after)
        for (row in page) {
            if (row.entry.action.inDailyLog()) add(row)
            if (size == limit) break
        }
        if (page.size < batchSize) break
        after = page.last().pageKey()
    }
}
