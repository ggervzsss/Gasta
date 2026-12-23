package com.ggervzsss.gasta.ledger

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

interface LedgerStore {
    val revisions: Flow<Long>
    suspend fun home(): Dashboard
    suspend fun read(period: Period, limit: Int, offset: Int = 0): List<Posted>
    suspend fun claims(fromDay: String): List<Entry>
    suspend fun dependents(id: String): List<Posted>
    suspend fun relatedActivity(ids: Set<String>): List<Posted>
    suspend fun movementChoices(amount: Long, offset: Int = 0, includeLinked: Boolean = true, refunds: Boolean = false): List<MovementCandidate>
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
}
