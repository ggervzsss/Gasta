package com.ggervzsss.gasta.storage

import android.content.Context
import androidx.room3.Room
import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.ledger.Period
import com.ggervzsss.gasta.ledger.Record
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

class RoomLedger internal constructor(
    internal val db: GastaDatabase,
    private val clock: Clock,
    private val beforeCommit: () -> Unit = {},
) : LedgerStore, AutoCloseable {
    companion object {
        fun open(context: Context, clock: Clock, name: String = "gasta.db"): RoomLedger {
            require(name.matches(Regex("[A-Za-z0-9-]+[.]db")))
            val db = Room.databaseBuilder<GastaDatabase>(context.applicationContext, name)
                .addMigrations(migrate1To2)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
            return RoomLedger(db, clock)
        }
    }

    private val dao = db.journal()
    override val revisions = dao.revisions().map { it ?: 0L }
    override fun close() = db.close()

    private fun Head.readCursor() = codec.decodeFromString<Cursor>(cursor).withoutEstimates()

    internal suspend fun current() = dao.head()?.let { it.readCursor() }
        ?: error("The ledger could not be opened.")

    override suspend fun home() = load(includeRecent = true)
    override suspend fun summary() = load(includeRecent = false)

    override suspend fun current(snapshot: Dashboard) =
        snapshot.today == budgetDay(clock.instant()).toString() &&
            dao.matches(snapshot.cursor.revision, snapshot.cursor.generation)

    private suspend fun load(includeRecent: Boolean): Dashboard {
        val existing = db.withReadTransaction {
            dao.head()?.let { dashboard(it.readCursor(), includeRecent) }
        }
        return existing ?: db.withWriteTransaction {
            val cursor = dao.head()?.let { it.readCursor() } ?: run {
                check(dao.hasHistory().not()) { "Ledger header missing. Recovery required." }
                Cursor(newId()).also { dao.advance(Head(revision = 0, cursor = codec.encodeToString(it))) }
            }
            dashboard(cursor, includeRecent)
        }
    }

    private suspend fun dashboard(cursor: Cursor, includeRecent: Boolean): Dashboard {
        val day = budgetDay(clock.instant()).toString()
        return Dashboard(cursor, day, if (includeRecent) dailyLog(day, 40) else emptyList())
    }

    override suspend fun examples(kind: HistoryKind, before: java.time.Instant) = withContext(Dispatchers.IO) {
        val day = budgetDay(before)
        dao.examples(kind.tag, day.minusDays(89).toString(), day.toString(), before.toEpochMilli()).map { it.decode() }
    }

    override suspend fun read(period: Period, limit: Int, offset: Int): List<Posted> {
        require(limit in 1..500 && offset >= 0)
        return withContext(Dispatchers.IO) {
            dao.page(period.from, period.through, period.account, limit, offset).map { it.decode() }
        }
    }

    override suspend fun pageAfter(period: Period, limit: Int, after: PageKey?, kind: ActivityKind?) =
        withContext(Dispatchers.IO) {
            require(limit in 1..500 && (after == null || after.day in period.from..period.through))
            dao.pageAfter(period.from, after?.day ?: period.through, period.account,
                after?.at, after?.sequence, kind?.filter, limit).map { it.decode() }
        }

    override suspend fun activityDays(from: LocalDate, through: LocalDate) =
        dao.activityDays(from.toString(), through.toString()).mapTo(mutableSetOf(), LocalDate::parse)

    override suspend fun claims(fromDay: String) = dao.claims(fromDay).map { it.decode().entry }
    override suspend fun dependents(id: String) = withContext(Dispatchers.Default) {
        dao.children(id).map { it.decode() }
    }
    override suspend fun relatedActivity(ids: Set<String>): List<Posted> = withContext(Dispatchers.Default) {
        // Each ID is bound twice. Keep the query below the older SQLite variable limit.
        val rows = db.withReadTransaction {
            ids.chunked(400).flatMap { dao.related(it) }
        }
        rows.distinctBy { it.id }.map { it.decode() }
    }
    override suspend fun movementChoices(amount: Long, offset: Int, includeLinked: Boolean) =
        withContext(Dispatchers.Default) {
            dao.movementChoices(amount, offset, includeLinked, paymentKinds.map { it.name }).map { row ->
                MovementCandidate(codec.decodeFromString(row.payload), row.attached?.let { codec.decodeFromString<Posted>(it) })
            }
        }
    override suspend fun detail(id: String) = dao.find(id)?.decode()
    override suspend fun corrections(beforeRevision: Long) = withContext(Dispatchers.IO) {
        dao.corrections(beforeRevision).map { it.record() }
    }
    override suspend fun changes(id: String) = dao.historyFor(id).map { it.record() }
    override suspend fun committed(id: String) = dao.intent(id) != null
    override suspend fun confirmed(command: Command) = db.withReadTransaction {
        current().generation == command.generation && dao.intent(command.id)?.record()?.command == command
    }

    override suspend fun sharedPurchases(before: Long) = withContext(Dispatchers.IO) {
        dao.sharedPurchases(before).map { it.decode().entry.action as Purchase }
    }

    override suspend fun people(period: Period) = db.withReadTransaction {
        val people = PeopleReportBuilder()
        scan(period, people::add)
        people.build()
    }

    override suspend fun reportWithPeople(period: Period) = db.withReadTransaction {
        val totals = ReportBuilder(LocalDate.parse(period.from), LocalDate.parse(period.through))
        val people = PeopleReportBuilder()
        scan(period) { row ->
            totals.add(row)
            people.add(row)
        }
        totals.build() to people.build()
    }

    override suspend fun report(period: Period) = db.withReadTransaction {
        val totals = ReportBuilder(LocalDate.parse(period.from), LocalDate.parse(period.through))
        scan(period, totals::add)
        totals.build()
    }

    override suspend fun spendingOutlook(at: java.time.Instant, cursor: Cursor) = db.withReadTransaction {
        // Restoring a backup can preserve a revision number while replacing every receipt.
        val head = current()
        if (head.generation != cursor.generation || head.revision != cursor.revision) return@withReadTransaction null
        val outlook = SpendingOutlookBuilder(at, head.position.catalog)
        scan(outlook.period, outlook::add)
        // The current schedule may include edits later than this forecast.
        val bills = if (head.latestAt <= at.toEpochMilli()) head.position.bills.values else emptyList()
        outlook.build(bills)
    }

    private suspend fun scan(period: Period, add: (Posted) -> Unit) {
        var after: PageKey? = null
        do {
            val batch = nextPage(period, 256, after)
            batch.forEach(add)
            after = batch.lastOrNull()?.pageKey()
        } while (batch.size == 256)
    }

    override suspend fun preview(command: Command) = db.withReadTransaction {
        val cursor = current()
        evaluate(cursor, command, clock.instant(), facts(command, cursor))
    }

    override suspend fun save(command: Command) = db.withWriteTransaction {
        val cursor = current()
        require(command.generation == cursor.generation) { "Ledger replaced. Reopen this screen." }
        val existing = dao.intent(command.id)
        if (existing != null) {
            require(existing.record().command == command) { "This retry has different details." }
            return@withWriteTransaction
        }
        val view = facts(command, cursor)
        val now = clock.instant()
        val commit = evaluate(cursor, command, now, view)
        applyCommit(Record(command, now.toEpochMilli()), commit)
        beforeCommit()
        check(budgetDay(clock.instant()).toString() == command.today) { "Review the new budget date." }
    }

    internal suspend fun applyCommit(record: Record, commit: Commit) {
        val head = commit.cursor
        dao.remember(record.intentRow())
        dao.index(record.command.auditRows())
        for (id in commit.removed) {
            dao.unlink(id)
            dao.unmove(id)
            dao.remove(id)
        }
        for (row in commit.changed) store(row)
        dao.advance(Head(revision = head.revision, cursor = codec.encodeToString(head)))
    }

    internal suspend fun store(row: Posted) {
        dao.post(row.activityRow())
        dao.unmove(row.entry.id)
        dao.unlink(row.entry.id)
        dao.move(row.movements())
        dao.link(row.edges())
    }

    private suspend fun facts(command: Command, cursor: Cursor): JournalView {
        val rebuild = command.requiresReplay(cursor)
        val existing = command.add.filter { dao.used(it.id) }.map { it.id }.toSet()
        val references = if (rebuild) emptyList() else command.add.flatMap { it.action.references() }.distinct()
        val candidate = command.replace.singleOrNull()?.takeIf { it.action is OpenSheet || it.action is Group }
        val original = candidate?.let { detail(it.id) }
        val found = when {
            original != null && command.organizationChange(cursor, original) != null ->
                mapOf(original.entry.id to original)
            rebuild -> dao.timeline().associate { row -> row.decode().let { it.entry.id to it } }
            else -> references.mapNotNull { detail(it) }.associateBy { it.entry.id }
        }
        val children = references.associateWith { id -> dao.children(id).map { it.decode() } }
        return object : JournalView {
            override fun activeById() = found
            override fun used(id: String) = id in existing
            override fun find(id: String) = found[id]
            override fun dependents(id: String) = children[id].orEmpty()
        }
    }
}
