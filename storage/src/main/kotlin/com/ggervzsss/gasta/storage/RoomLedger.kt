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

    internal suspend fun current() = dao.head()?.let { codec.decodeFromString<Cursor>(it.cursor) }
        ?: error("The ledger could not be opened.")

    override suspend fun home(): Dashboard {
        val existing = db.withReadTransaction {
            dao.head()?.let { dashboard(codec.decodeFromString<Cursor>(it.cursor)) }
        }
        return existing ?: db.withWriteTransaction {
            val cursor = dao.head()?.let { codec.decodeFromString<Cursor>(it.cursor) } ?: run {
                check(dao.hasHistory().not()) { "Ledger header missing. Recovery required." }
                Cursor(newId()).also { dao.advance(Head(revision = 0, cursor = codec.encodeToString(it))) }
            }
            dashboard(cursor)
        }
    }

    private suspend fun dashboard(cursor: Cursor): Dashboard {
        val day = budgetDay(clock.instant()).toString()
        return Dashboard(cursor, day, dailyLog(day, 40))
    }

    override suspend fun read(period: Period, limit: Int, offset: Int): List<Posted> {
        require(limit in 1..500 && offset >= 0)
        return withContext(Dispatchers.IO) {
            dao.page(period.from, period.through, period.account, limit, offset).map { it.decode() }
        }
    }

    override suspend fun activityDays(from: LocalDate, through: LocalDate) =
        dao.activityDays(from.toString(), through.toString()).mapTo(mutableSetOf(), LocalDate::parse)

    override suspend fun claims(fromDay: String) = dao.claims(fromDay).map { it.decode().entry }
    override suspend fun dependents(id: String) = dao.children(id).map { it.decode() }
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

    override suspend fun linkCandidates(
        incoming: Boolean, amount: Long?, offset: Int, matches: (Posted) -> Boolean,
    ): List<Posted> = withContext(Dispatchers.IO) {
        val results = mutableListOf<Posted>()
        var skip = offset
        var start = 0
        do {
            val batch = dao.unlinked(if (incoming) "external" else "buy", amount, start)
            for (row in batch) {
                val candidate = row.decode()
                if (candidate.entry.action.linkable(incoming) && matches(candidate)) {
                    if (skip > 0) skip-- else results += candidate
                    if (results.size == 21) return@withContext results
                }
            }
            start += batch.size
        } while (batch.size == 64)
        results
    }

    override suspend fun recentPeople() = withContext(Dispatchers.IO) {
        dao.sharedPurchases().flatMap {
            val a = it.decode().entry.action as Purchase
            a.treated + a.advanced + a.contributions + a.borrowed
        }.map { it.person.trim() }.distinctBy(::personKey).take(20)
    }

    override suspend fun people(period: Period) = db.withReadTransaction {
        val people = PeopleReportBuilder()
        scan(period, people::add)
        people.build()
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
        var offset = 0
        do {
            val batch = read(period, 256, offset)
            batch.forEach(add)
            offset += batch.size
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
        val all = if (rebuild) dao.timeline().map { it.decode() } else emptyList()
        val existing = command.add.filter { dao.used(it.id) }.map { it.id }.toSet()
        val references = if (rebuild) emptyList() else command.add.flatMap { it.action.references() }.distinct()
        val found = if (rebuild) all.associateBy { it.entry.id } else
            references.mapNotNull { detail(it) }.associateBy { it.entry.id }
        val children = references.associateWith { id -> dao.children(id).map { it.decode() } }
        return object : JournalView {
            override fun active() = all
            override fun used(id: String) = id in existing
            override fun find(id: String) = found[id]
            override fun dependents(id: String) = children[id].orEmpty()
        }
    }
}
