package com.ggervzsss.gasta.storage

import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.ledger.Record
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal const val MAX_RECORD_BYTES = 4 * 1024 * 1024
internal val codec = Json { encodeDefaults = true }
internal fun ActivityRow.decode() = codec.decodeFromString<Posted>(payload)
internal fun IntentRow.record() = codec.decodeFromString<Record>(payload)

/** Reference data stays in the journal for corrections and recovery, outside the cash timeline. */
internal fun Posted.inActivity(): Boolean = when (val a = entry.action) {
    is LoanDates, is BundleLoans, is SetLoanGroup, is LabelLoans,
    is SetInterest, is NoteItem, is OpenSheet, is Group, is GroupBuy, is GroupRefund, is ChangeBill, is ChangeCatalog, is UpdateAccount -> false
    is Settlement -> a.account != null
    else -> true
}

internal fun Record.intentRow(): IntentRow {
    val payload = codec.encodeToString(this)
    // At most three UTF-8 bytes per UTF-16 code unit. Avoid a copy for ordinary entries.
    require(payload.length <= MAX_RECORD_BYTES / 3 || payload.toByteArray().size <= MAX_RECORD_BYTES) {
        "This entry is too large to back up. Shorten it or split it into smaller entries."
    }
    return IntentRow(command.id, command.revision + 1, payload)
}

internal fun Command.auditRows() = affectedIds().map { AuditRow(id, it) }
internal fun Posted.activityRow() =
    ActivityRow(entry.id, entry.day, entry.at, sequence, codec.encodeToString(this), inActivity())
internal fun Posted.movements() = effect.changes.map { MovementRow(entry.id, it.key, it.value) }
internal fun Posted.edges() = entry.action.references().distinct().map { EdgeRow(entry.id, it) }
