package com.ggervzsss.gasta.storage

import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SchemaTest {
    private val instrument = InstrumentationRegistry.getInstrumentation()
    @get:Rule val helper = MigrationTestHelper(
        instrumentation = instrument,
        file = instrument.targetContext.getDatabasePath("migration-test.db"),
        driver = BundledSQLiteDriver(),
        databaseClass = GastaDatabase::class,
    )

    @Test fun migrateFinancialActivityWithoutLosingReferenceHistory() = runBlocking {
        val entries = listOf(
            ChangeCatalog(Catalog()), Start(5000), Purchase(5000, mapOf(CASH to 5000L)),
            Group("Trip", listOf(Member("A"),Member("B"))), ChangeBill("Power","2027-03-01"),
            Settlement("group", "A", "B", 50), Settlement("group", "A", "B", 50, account = CASH)
        ).mapIndexed { i, a ->
            Posted(Entry(a, 1800000000000L + i, "Asia/Manila"), i + 1L, Effect())
        }
        helper.createDatabase(1).use { db ->
            entries.forEach { post ->
                val e = post.entry
                db.prepare("INSERT INTO ActivityRow(id, day, at, seq, payload) VALUES (?, ?, ?, ?, ?)").use {
                    it.bindText(1,e.id)
                    it.bindText(2,e.day)
                    it.bindLong(3,e.at)
                    it.bindLong(4,post.sequence)
                    it.bindText(5,codec.encodeToString(post))
                    it.step()
                }
            }
        }
        helper.runMigrationsAndValidate(2, listOf(migrate1To2)).use { db ->
            db.prepare("SELECT payload,visible FROM ActivityRow ORDER BY seq").use { cursor ->
                for (posted in entries) {
                    assertTrue(cursor.step())
                    assertEquals(codec.encodeToString(posted), cursor.getText(0))
                    assertEquals(if (posted.inActivity()) 1L else 0L, cursor.getLong(1))
                }
                assertTrue(!cursor.step())
            }
        }
    }
}
