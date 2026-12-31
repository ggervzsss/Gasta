package com.ggervzsss.gasta.ledger

import java.time.Instant
import kotlinx.serialization.Serializable

@Serializable
data class Record(val command: Command, val committedAt: Long)

/** The staging validator is also a deterministic reference implementation for repository tests. */
class Journal(
    generation: String, starter: StarterCatalog = StarterCatalog.Illustrated,
    private var legacySnapshot: Boolean = false,
) : JournalView {
    /** Call only after checking the old snapshot against its original cursor. */
    fun finishLegacyImport() {
        legacySnapshot = false
        cursor = cursor.withoutEstimates()
    }

    var cursor = Cursor(generation, starter)
        private set
    private val records = linkedMapOf<String, Record>()
    private val rows = linkedMapOf<String, Posted>()
    private val seen = mutableSetOf<String>()
    private val edges = mutableMapOf<String, MutableSet<String>>()
    override fun used(id: String) = id in seen
    override fun find(id: String) = rows[id]
    val activeCount get() = rows.size
    override fun activeById() = active().associateBy { it.entry.id }
    fun active() = rows.values.sortedWith(compareBy({ it.entry.at }, { it.sequence }))
    override fun dependents(id: String) = edges[id].orEmpty().mapNotNull { rows[it] }
    fun history() = records.values.toList()

    fun post(command: Command, now: Instant): Boolean {
        require(command.generation == cursor.generation) { "Ledger replaced." }
        records[command.id]?.let {
            require(it.command == command) { "This retry has different details." }
            return false
        }
        val commit = evaluate(cursor, command, now, this, legacySnapshot)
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
