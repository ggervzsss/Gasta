package com.ggervzsss.gasta.storage

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.ggervzsss.gasta.ledger.*

/** Reference data stays in the journal for corrections and recovery, outside the cash timeline. */
internal fun Posted.inActivity(): Boolean = when (val a = entry.action) {
    is LoanDates, is BundleLoans, is SetInterest, is OpenSheet, is Group, is GroupBuy, is GroupRefund, is ChangeBill, is ChangeCatalog, is UpdateAccount -> false
    is Settlement -> a.account != null
    else -> true
}

internal val migrate1To2 = object : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE ActivityRow ADD COLUMN visible INTEGER NOT NULL DEFAULT 1")
        connection.execSQL("CREATE INDEX index_MovementRow_cents_entry ON MovementRow (cents, entry)")
        // Version one payloads always include the sealed Action's type. Preserve the original
        // serialized strings and all intent IDs so old export validation remains possible.
        connection.execSQL("""
            UPDATE ActivityRow SET visible = 0
            WHERE json_extract(payload, '$.entry.action.type') IN ('sheet','group','groupBuy','bill','catalog','account')
               OR (json_extract(payload, '$.entry.action.type') = 'settlement'
                   AND json_extract(payload, '$.entry.action.account') IS NULL)
        """.trimIndent())
    }
}
