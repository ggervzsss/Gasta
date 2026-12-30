package com.ggervzsss.gasta.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.activity.SearchPage
import com.ggervzsss.gasta.app.activity.activityPage
import com.ggervzsss.gasta.app.analytics.Selection
import com.ggervzsss.gasta.app.history.EntryKind
import com.ggervzsss.gasta.app.history.HistoryFilter
import com.ggervzsss.gasta.app.reminders.AlertResult
import com.ggervzsss.gasta.app.reminders.AlertRoute
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptOriginTest {
    @Test fun theSamePurchaseAppearsInTodayStatementsReportsHistoryAndPaidReminders() = runBlocking {
        requireFixtureDevice()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val clock = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneId.of("Asia/Manila"))
        val db = "origin-${newId()}.db"
        try {
            RoomLedger.open(context, clock, db).use { store ->
                val today = store.home().today
                fun post(a: Action) = Entry(a, clock.millis(), clock.zone.id)
                val bank = post(OpenAccount("Wallet", 100000))
                val bill = post(ChangeBill("Fiber", today, 10000))
                val cycle = "${bill.id}:$today"
                val history = List(155) { i ->
                    post(Purchase(100, mapOf(bank.id to 100L), category = if (i % 2 == 0) "food" else "bills"))
                }
                val payment = post(Purchase(10000, mapOf(bank.id to 10000L), category = "bills", billCycle = cycle))
                    .copy(note = "House internet")
                store.save(store.home().command(add = listOf(bank, bill) + history + payment))
                val range = Period(today, today)
                val filter = HistoryFilter(EntryKind.Expense, account = bank.id, category = "bills", from = today, through = today)
                val report = Selection("Bills", range, ReportLine.Gross, "bills")
                suspend fun checkLinks(expected: Entry) {
                    val h = store.home()
                    val notice = AlertRoute("Bills", "bill-$cycle", h.cursor.generation)
                    assertEquals(AlertResult.Paid(payment.id), notice.resolve(h.position, h.cursor.generation))
                    assertEquals(expected, h.recent.first().entry)
                    assertEquals(expected, store.read(range.copy(account = bank.id), 1).single().entry)
                    val period = range.copy(account = bank.id)
                    assertEquals(store.report(range) to store.people(range), store.reportWithPeople(range))
                    val page = store.nextPage(period, 64, null)
                    val tail = store.nextPage(period, 100, page.last().pageKey())
                    assertEquals(store.read(period, 200), page + tail)
                    assertEquals(expected, store.nextPage(period, 2, null, ActivityKind.Payments).single().entry)
                    assertEquals(history.asReversed(), store.nextPage(period, 200, null, ActivityKind.Expenses).map { it.entry })
                    assertTrue(store.nextPage(period, 2, null, ActivityKind.Loans).isEmpty())
                    val first = store.activityPage(range, SearchPage(), 60) { report.portion(it) != null }
                    assertTrue(first.more)
                    val all = store.activityPage(range, first, 120) { report.portion(it) != null }
                    assertFalse(all.more)
                    assertEquals(78, all.rows.size)
                    assertEquals(expected, all.rows.first().entry)
                    assertEquals(all.rows.size, all.rows.distinctBy { it.entry.id }.size)
                    val result = store.activityPage(filter.period(today), SearchPage(), 60) {
                        filter.matches(it, h.position, "internet")
                    }
                    assertEquals(expected, result.rows.single().entry)
                    assertEquals(all.rows.mapNotNull(report::portion).total(),
                        store.report(range).categories.getValue(SpendingCategory.Custom("bills")))
                }
                checkLinks(payment)
                val renamed = payment.copy(note = "Fiber internet")
                store.save(store.home().command(replace = listOf(renamed), reason = "Correct note"))
                checkLinks(renamed)
                assertEquals(2, store.changes(payment.id).size)
                assertEquals(74500L, store.home().position.balance(bank.id))
            }
        } finally {
            context.deleteDatabase(db)
        }
    }
}
