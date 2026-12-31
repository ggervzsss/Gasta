package com.ggervzsss.gasta.ledger

/** A pin or archive flag has no effect on later postings, including legacy
 * note items and group purchases. Require the original entry and the head
 * to agree. Any other edit still follows the full replay path. */
fun Command.organizationChange(cursor: Cursor, original: Posted): Commit? {
    if (add.isNotEmpty() || remove.isNotEmpty()) return null
    val entry = replace.singleOrNull() ?: return null
    if (original.entry.copy(action = entry.action) != entry) return null
    val id = entry.id
    val position = cursor.position
    val next = when (val updated = entry.action) {
        is OpenSheet -> {
            val note = position.sheets[id] ?: return null
            if (original.entry.action != note || updated == note ||
                note.copy(archived = updated.archived, pinned = updated.pinned) != updated) return null
            position.copy(sheets = position.sheets + (id to updated))
        }
        is Group -> {
            val book = position.groups[id] ?: return null
            val group = book.definition
            if (original.entry.action != group || group.copy(archived = !group.archived) != updated) return null
            position.copy(groups = position.groups + (id to book.copy(definition = updated)))
        }
        else -> return null
    }
    return Commit(cursor.copy(revision = Math.incrementExact(cursor.revision), position = next),
        listOf(original.copy(entry = entry)), emptyList())
}
