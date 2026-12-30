package com.ggervzsss.gasta.storage

import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Entity
internal data class Head(@PrimaryKey val singleton: Int = 1, val revision: Long, val cursor: String)

@Entity(indices = [Index("revision", unique = true)])
internal data class IntentRow(@PrimaryKey val id: String, val revision: Long, val payload: String)

@Entity(primaryKeys = ["intent", "entry"], indices = [Index("entry")])
internal data class AuditRow(val intent: String, val entry: String)

@Entity(indices = [Index("day", "at", "seq"), Index("at", "seq"), Index("seq", unique = true)])
internal data class ActivityRow(@PrimaryKey val id: String, val day: String, val at: Long, val seq: Long, val payload: String, @androidx.room3.ColumnInfo(defaultValue = "1") val visible: Boolean)

@Entity(primaryKeys = ["entry", "account"], indices = [Index("account", "entry"), Index("cents", "entry")])
internal data class MovementRow(val entry: String, val account: String, val cents: Long)

@Entity(primaryKeys = ["entry", "parent"], indices = [Index("parent")])
internal data class EdgeRow(val entry: String, val parent: String)

internal data class MovementLinkRow(val payload: String, val attached: String?)

@Dao
internal interface JournalDao {
    @Query("SELECT * FROM Head WHERE singleton = 1") suspend fun head(): Head?
    @Query("SELECT revision FROM Head WHERE singleton = 1") fun revisions(): Flow<Long?>
    @Query("""SELECT EXISTS(SELECT 1 FROM Head WHERE singleton = 1 AND revision = :revision
        AND json_extract(cursor, '$.generation') = :generation)""")
    suspend fun matches(revision: Long, generation: String): Boolean
    @Upsert suspend fun advance(head: Head)
    @Insert suspend fun remember(row: IntentRow)
    @Insert suspend fun index(rows: List<AuditRow>)
    @Query("SELECT * FROM IntentRow WHERE id = :id") suspend fun intent(id: String): IntentRow?
    @Query("""SELECT * FROM IntentRow
        WHERE revision < :beforeRevision AND
        (json_array_length(payload,'$.command.remove') > 0 OR json_array_length(payload,'$.command.replace') > 0)
        ORDER BY revision DESC LIMIT 30""")
    suspend fun corrections(beforeRevision: Long): List<IntentRow>
    @Query("SELECT COUNT(*) FROM IntentRow") suspend fun historyCount(): Long
    @Query("SELECT * FROM IntentRow WHERE revision > :after ORDER BY revision LIMIT 128")
    suspend fun historyAfter(after: Long): List<IntentRow>
    @Query("SELECT COUNT(*) FROM ActivityRow") suspend fun activityCount(): Int
    @Query("SELECT * FROM ActivityRow WHERE seq > :after ORDER BY seq LIMIT 128")
    suspend fun activityAfter(after: Long): List<ActivityRow>
    @Query("SELECT EXISTS(SELECT 1 FROM IntentRow)") suspend fun hasHistory(): Boolean
    @Query("SELECT * FROM IntentRow WHERE id IN (SELECT intent FROM AuditRow WHERE entry = :id) ORDER BY revision DESC")
    suspend fun historyFor(id: String): List<IntentRow>
    @Query("SELECT EXISTS(SELECT 1 FROM AuditRow WHERE entry = :id)") suspend fun used(id: String): Boolean
    @Upsert suspend fun post(row: ActivityRow)
    @Insert suspend fun move(rows: List<MovementRow>)
    @Insert suspend fun link(rows: List<EdgeRow>)
    @Query("DELETE FROM EdgeRow WHERE entry = :id") suspend fun unlink(id: String)
    @Query("DELETE FROM MovementRow WHERE entry = :id") suspend fun unmove(id: String)
    @Query("DELETE FROM ActivityRow WHERE id = :id") suspend fun remove(id: String)
    @Query("DELETE FROM EdgeRow") suspend fun clearEdges()
    @Query("DELETE FROM MovementRow") suspend fun clearMovements()
    @Query("DELETE FROM ActivityRow") suspend fun clearActivity()
    @Query("DELETE FROM AuditRow") suspend fun clearAudit()
    @Query("DELETE FROM IntentRow") suspend fun clearIntents()
    @Insert suspend fun insertHistory(rows: List<IntentRow>)
    @Insert suspend fun insertActivity(rows: List<ActivityRow>)
    @Query("SELECT * FROM ActivityRow WHERE id = :id") suspend fun find(id: String): ActivityRow?
    @Query("SELECT * FROM ActivityRow WHERE id IN (SELECT entry FROM EdgeRow WHERE parent = :id)")
    suspend fun children(id: String): List<ActivityRow>
    @Query("""SELECT * FROM ActivityRow WHERE id IN (:ids)
        OR id IN (SELECT entry FROM EdgeRow WHERE parent IN (:ids))""")
    suspend fun related(ids: List<String>): List<ActivityRow>
    @Query("""SELECT * FROM ActivityRow WHERE day > :fromDay AND visible = 1
        AND json_extract(payload, '$.entry.action.type') = 'claim'
        AND json_extract(payload, '$.entry.action.fromDay') = :fromDay ORDER BY at, seq""")
    suspend fun claims(fromDay: String): List<ActivityRow>
    @Query("""SELECT a.payload, child.payload AS attached
        FROM MovementRow m JOIN ActivityRow a ON m.entry = a.id
        LEFT JOIN EdgeRow e ON e.parent = m.entry
        LEFT JOIN ActivityRow child ON child.id = e.entry
        WHERE m.cents = :amount AND json_extract(a.payload, '$.entry.action.type') = 'external'
        AND json_extract(a.payload, '$.entry.action.kind') IN (:kinds)
        AND json_extract(a.payload, '$.entry.action.contributor') IS NULL
        AND (:includeLinked OR e.entry IS NULL)
        ORDER BY a.at DESC, a.seq DESC LIMIT 50 OFFSET :offset""")
    suspend fun movementChoices(amount: Long, offset: Int, includeLinked: Boolean, kinds: List<String>): List<MovementLinkRow>
    @Query("""SELECT * FROM ActivityRow WHERE visible = 1 AND at < :before AND
        json_extract(payload, '$.entry.action.type') = 'buy' AND (
        json_array_length(payload, '$.entry.action.treated') > 0 OR
        json_array_length(payload, '$.entry.action.treatsReceived') > 0 OR
        json_array_length(payload, '$.entry.action.advanced') > 0 OR
        json_array_length(payload, '$.entry.action.contributions') > 0 OR
        json_array_length(payload, '$.entry.action.borrowed') > 0)
        ORDER BY at DESC, seq DESC LIMIT 64""")
    suspend fun sharedPurchases(before: Long): List<ActivityRow>
    @Query("""SELECT a.* FROM ActivityRow a
        WHERE a.day BETWEEN :start AND :end AND a.at < :before
        AND (a.visible = 1 OR :tag = 'groupBuy')
        AND json_extract(a.payload, '$.entry.action.type') = :tag
        AND (:tag != 'external' OR NOT EXISTS (SELECT 1 FROM EdgeRow e WHERE e.parent = a.id))
        ORDER BY a.at DESC, a.seq DESC LIMIT 500""")
    suspend fun examples(tag: String, start: String, end: String, before: Long): List<ActivityRow>
    @Query("SELECT * FROM ActivityRow ORDER BY at, seq") suspend fun timeline(): List<ActivityRow>
    @Query("SELECT DISTINCT day FROM ActivityRow WHERE visible = 1 AND day BETWEEN :start AND :end")
    suspend fun activityDays(start: String, end: String): List<String>
    // Tighten the indexed upper day on every batch. Timestamp alone is not
    // unique and the final row of a day can share its instant with a sibling.
    @Query("""SELECT * FROM ActivityRow WHERE visible = 1 AND day BETWEEN :start AND :end
        AND (:at IS NULL OR (day, at, seq) < (:end, :at, :seq))
        AND (:account IS NULL OR id IN (SELECT entry FROM MovementRow WHERE account = :account))
        AND (:kind IS NULL OR
            (:kind = 'Loans' AND json_extract(payload, '$.entry.action.type') IN ('loan', 'repay', 'closeDebt')) OR
            (:kind = 'Payments' AND (json_extract(payload, '$.entry.action.type') = 'repay' OR
                (json_extract(payload, '$.entry.action.type') = 'buy' AND json_extract(payload, '$.entry.action.billCycle') IS NOT NULL))) OR
            (:kind = 'Expenses' AND json_extract(payload, '$.entry.action.type') = 'buy'
                AND json_extract(payload, '$.entry.action.billCycle') IS NULL))
        ORDER BY day DESC, at DESC, seq DESC LIMIT :limit""")
    suspend fun pageAfter(start: String, end: String, account: String?, at: Long?, seq: Long?,
                          kind: String?, limit: Int): List<ActivityRow>

    @Query("""SELECT * FROM ActivityRow WHERE visible = 1 AND day BETWEEN :start AND :end
        AND (:account IS NULL OR id IN (SELECT entry FROM MovementRow WHERE account = :account))
        ORDER BY day DESC, at DESC, seq DESC LIMIT :limit OFFSET :offset""")
    suspend fun page(start: String, end: String, account: String?, limit: Int, offset: Int): List<ActivityRow>
}

@Database(
    entities = [Head::class, IntentRow::class, AuditRow::class, ActivityRow::class, MovementRow::class, EdgeRow::class],
    version = 2,
    exportSchema = true,
)
internal abstract class GastaDatabase : RoomDatabase() {
    abstract fun journal(): JournalDao
}
