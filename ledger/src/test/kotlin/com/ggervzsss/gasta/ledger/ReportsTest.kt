package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsTest {
    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.plusDays(6)
    private val wallet = "wallet"

    /** Build actual effects through the posting rules, without an Android database. */
    private class Rows {
        val journal = Journal("report")
        val entries get() = journal.active()

        fun post(day: LocalDate, action: Action, id: String = "id-${journal.cursor.sequence}", note: String = ""): String {
            val zone = ZoneId.of("Asia/Manila")
            val at = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli() + journal.cursor.sequence
            val entry = Entry(action, at, zone.id, id, note)
            val command = Command("report", journal.cursor.revision, day.toString(), add = listOf(entry))
            journal.post(command, Instant.ofEpochMilli(at))
            return id
        }
    }

    private fun week() = Rows().apply {
        post(monday, OpenAccount("Wallet", 100_000), wallet)
        listOf(20_000L, 15_000L, 0L, 25_000L).forEachIndexed { index, amount ->
            val day = monday.plusDays(index.toLong())
            post(day, Start(fresh = amount.coerceAtLeast(100)))
            if (amount == 0L) post(day, External(CASH, 100, FlowKind.Decrease))
            else post(day, Purchase(amount))
        }
        val friday = monday.plusDays(4)
        post(friday, Purchase(6_500, mapOf(wallet to 6_500)))
        post(friday, Purchase(3_500, mapOf(wallet to 3_500)))
    }

    @Test
    fun v35CountDatesOnceAndIncludeZeroSpendBudgets() {
        val result = week().entries.report(monday, sunday)
        assertEquals(70_000L, result.spending)
        assertEquals(5L, result.dayCount())
        assertEquals(14_000L, result.average())
        assertEquals(7L, result.dayCount(AverageBasis.Calendar))
        assertEquals(10_000L, result.average(AverageBasis.Calendar))
        assertEquals(4L, result.dayCount(AverageBasis.Spending))
        assertEquals(17_500L, result.average(AverageBasis.Spending))
        assertEquals(monday.plusDays(2), result.lowestDay)
        assertEquals(monday.plusDays(3), result.highestDay)
        assertEquals(10_000L, result.daily.getValue(monday.plusDays(4)).spending)
        assertFalse(result.daily.getValue(monday.plusDays(4)).budgetSet)
    }

    @Test
    fun v36PrincipalTransfersAndDepositsAloneDoNotCreateTrackedDays() {
        val saturday = monday.plusDays(5)
        listOf(
            Move(mapOf(wallet to 500L), "savings"),
            External(wallet, 500L, FlowKind.Deposit),
            Repay("payable", 500L, account = wallet),
            Repay("receivable", 500L, account = wallet),
        ).forEach { action ->
            val rows = week()
            val friday = saturday.minusDays(1)
            rows.post(friday, OpenAccount("Savings", 0), "savings")
            rows.post(friday, Loan("Sam", 500, Direction.IOwe), "payable")
            rows.post(friday, Loan("Jo", 500, Direction.OwedToMe), "receivable")
            rows.post(saturday, action)
            val result = rows.entries.report(monday, sunday)
            assertFalse(result.daily.getValue(saturday).tracked)
            assertEquals(5L, result.dayCount())
            assertEquals(14_000L, result.average())
        }
        val rows = week()
        rows.post(saturday, Purchase(2_000, emptyMap(), listOf(PersonAmount("Sam", 2_000, "sam"))))
        rows.post(sunday, Repay("sam", 2_000, account = wallet))
        val result = rows.entries.report(monday, sunday)
        assertTrue(result.daily.getValue(saturday).tracked)
        assertFalse(result.daily.getValue(sunday).tracked)
        assertEquals(6L, result.dayCount())
        assertEquals(72_000L, result.spending)
        assertEquals(12_000L, result.average())
    }

    @Test
    fun v37RefundDaysNeverChangeAnyDenominator() {
        val rows = Rows()
        rows.post(monday, OpenAccount("Wallet", 0), wallet)
        repeat(20) { index ->
            val day = monday.plusDays(index.toLong())
            if (index < 10) {
                rows.post(day, Start(60_000))
                rows.post(day, Purchase(60_000), "purchase-$index")
            } else {
                rows.post(day, Start(100))
                rows.post(day, External(CASH, 100, FlowKind.Decrease))
            }
        }
        val refundDay = monday.plusDays(20)
        rows.post(refundDay, Refund("purchase-0", wallet, 60_000, 60_000))
        rows.post(refundDay, Refund("purchase-1", wallet, 40_000, 40_000))
        val result = rows.entries.report(monday, monday.plusDays(29))
        assertEquals(600_000L, result.spending)
        assertEquals(100_000L, result.refund)
        assertEquals(500_000L, result.net)
        assertEquals(30_000L, result.average())
        assertEquals(25_000L, result.average(net = true))
        assertEquals(20_000L, result.average(AverageBasis.Calendar))
        assertEquals(16_667L, result.average(AverageBasis.Calendar, net = true))
        assertEquals(60_000L, result.average(AverageBasis.Spending))
        assertEquals(50_000L, result.average(AverageBasis.Spending, net = true))
        assertFalse(result.daily.getValue(refundDay).tracked)
    }

    @Test
    fun v38DirectLenderAndRepaymentInterestStayDistinct() {
        val rows = Rows()
        rows.post(monday, OpenAccount("Wallet", 100_000), wallet)
        rows.post(monday, Purchase(50_000, mapOf(wallet to 30_000), listOf(PersonAmount("Sam", 20_000, "sam"))))
        val friday = monday.plusDays(4)
        rows.post(friday, Repay("sam", 20_000, 1_000, wallet))
        val result = rows.entries.report(monday, sunday)
        assertEquals(50_000L, result.daily.getValue(monday).spending)
        assertEquals(30_000L, result.daily.getValue(monday).outflow)
        assertEquals(1_000L, result.daily.getValue(friday).spending)
        assertEquals(21_000L, result.daily.getValue(friday).outflow)
        assertEquals(20_000L, result.principalPaid)
        assertEquals(51_000L, result.spending)
        assertEquals(51_000L, result.outflow)
        assertEquals(1_000L, result.categories[SpendingCategory.Interest])
        assertEquals(50_000L, result.categories[SpendingCategory.General])
        assertEquals(30_000L, result.sources.getValue(wallet).purchasePayments)
        assertEquals(51_000L, result.sources.getValue(wallet).outflow)
    }

    @Test
    fun v01AndV08SplitPaymentAndNamedCategoryCannotMasqueradeAsPrincipal() {
        val rows = Rows()
        rows.post(monday, OpenAccount("Wallet", 100_000), wallet)
        rows.post(monday, Start(1_000, mapOf(wallet to 2_000)))
        rows.post(monday, Purchase(
            10_000, mapOf(CASH to 2_000, wallet to 5_000),
            contributions = listOf(PersonAmount("Jo", 3_000)), category = "Loan Repayments"
        ), note = "Loan repayment for dinner")
        rows.post(monday, Loan("Sam", 1000, Direction.IOwe), "sam")
        rows.post(monday, Repay("sam", 1_000, account = CASH))
        val result = rows.entries.report(monday, monday)
        assertEquals(7_000L, result.spending)
        assertEquals(1_000L, result.inflow)
        assertEquals(1_000L, result.income)
        assertEquals(8_000L, result.outflow)
        assertEquals(2_000L, result.transfer)
        assertEquals(1_000L, result.principalPaid)
        assertEquals(2_000L, result.sources.getValue(CASH).purchasePayments)
        assertEquals(1_000L, result.sources.getValue(CASH).inflow)
        assertEquals(5_000L, result.sources.getValue(wallet).purchasePayments)
        assertEquals(7_000L, result.categories[SpendingCategory.Custom("Loan Repayments")])
    }

    @Test
    fun v30GiftAndLossStayOffCashFlowAndOnlyGiftCountsAsSpending() {
        listOf(true, false).forEach { gift ->
            val rows = Rows()
            rows.post(monday, Start(20_000))
            rows.post(monday, Purchase(20_000, advanced = listOf(PersonAmount("Jo", 8_000, "jo"))))
            rows.post(monday, Repay("jo", 3_000, account = CASH))
            val february = monday.plusMonths(1)
            rows.post(february, CloseDebt("jo", 5_000, gift))
            val result = rows.entries.report(february, february)
            assertEquals(if (gift) 5_000L else 0L, result.spending)
            assertEquals(if (gift) 0L else 5_000L, result.loss)
            assertEquals(result.spending, result.categories[SpendingCategory.Gifts] ?: 0L)
            assertEquals(0L, result.outflow)
            assertEquals(0L, result.inflow)
            val full = rows.entries.report(monday, february)
            assertEquals(3_000L, full.principalReceived)
            assertEquals(12_000L, full.monthly.getValue(YearMonth.from(monday)).spending)
        }
    }

    @Test
    fun v31NegativeNetAndEmptyPeriodsHaveUnambiguousAverages() {
        val rows = Rows()
        rows.post(monday, OpenAccount("Wallet", 100_000), wallet)
        val id = rows.post(monday, Purchase(100_000, mapOf(wallet to 100_000)))
        val nextMonth = monday.plusMonths(1)
        rows.post(nextMonth, Refund(id, wallet, 100_000, 100_000))
        val feb = rows.entries.report(nextMonth, nextMonth)
        assertEquals(-100_000L, feb.net)
        assertEquals(0L, feb.income)
        assertNull(feb.average(net = true))
        assertNull(feb.average(AverageBasis.Spending))
        assertEquals(-100_000L, feb.average(AverageBasis.Calendar, net = true))
        assertEquals(0L, rows.entries.report(monday, nextMonth).net)
        val empty = rows.entries.report(sunday, sunday)
        assertNull(empty.highestDay)
        assertNull(empty.lowestDay)
        assertNull(empty.average())
        assertEquals(0L, empty.average(AverageBasis.Calendar))
        assertThrows(IllegalArgumentException::class.java) { rows.entries.report(sunday, monday) }
    }

    @Test
    fun v16ReplayedCorrectionAndReversalMatchOnlyEffectivePostings() {
        val rows = week()
        val journal = rows.journal
        val fridayFare = rows.entries.last().entry
        val replacement = fridayFare.copy(action = Purchase(3_000, mapOf(wallet to 3_000), category = "fare"))
        val now = sunday.atStartOfDay(ZoneId.of("UTC")).toInstant()
        val correction = Command("report", journal.cursor.revision, sunday.toString(),
            replace = listOf(replacement), reason = "Correct fare")
        journal.post(correction, now)
        val report = rows.entries.report(monday, sunday)
        assertEquals(69_500L, report.spending)
        assertEquals(3_000L, report.categories[SpendingCategory.Custom("fare")])
        assertEquals(9_500L, report.sources.getValue(wallet).purchasePayments)
        val recovered = Journal("report")
        journal.history().forEach { recovered.post(it.command, Instant.ofEpochMilli(it.committedAt)) }
        assertEquals(report, recovered.active().report(monday, sunday))
        val reversal = Command("report", recovered.cursor.revision, sunday.toString(),
            remove = listOf(fridayFare.id), reason = "Duplicate fare")
        recovered.post(reversal, now)
        assertFalse(recovered.post(correction, now))
        val current = recovered.active().report(monday, sunday)
        assertEquals(66_500L, current.spending)
        assertEquals(6_500L, current.sources.getValue(wallet).purchasePayments)
        assertFalse(current.categories.containsKey(SpendingCategory.Custom("fare")))
    }

    @Test
    fun v16PagedMultiYearInputReconcilesWithMonthlyAndDailyTotals() {
        val rows = Rows()
        rows.post(monday, OpenAccount("Wallet", 500_000), wallet)
        repeat(1_100) { day ->
            rows.post(monday.plusDays(day.toLong()), Purchase(125, mapOf(wallet to 125)))
        }
        val end = monday.plusDays(1_099)
        val builder = ReportBuilder(monday, end)
        rows.entries.reversed().chunked(31).forEach { batch -> batch.forEach(builder::add) }
        val result = builder.build()
        assertEquals(rows.entries.report(monday, end), result)
        assertEquals(137_500L, result.spending)
        assertEquals(result.spending, result.monthly.values.map { it.spending }.total())
        assertEquals(result.spending, result.daily.values.map { it.spending }.total())
        assertEquals(result.spending, result.categories.values.total())
        assertEquals(result.outflow, result.sources.values.map { it.outflow }.total())
        assertEquals(monday, result.highestDay)
        assertEquals(monday, result.lowestDay)
        assertEquals(125L, result.average())
    }

    @Test fun loanLinesLinkOnlyTheirOwnInterestPrincipalGiftsAndLosses() {
        val rows = Rows().apply {
            post(monday, OpenAccount("Cash", 100000), wallet)
            post(monday, Loan("A", 30000, Direction.IOwe), "debit")
            post(monday, Loan("B", 10000, Direction.OwedToMe), "credit")
            post(monday, Loan("C", 5000, Direction.OwedToMe), "loss")
            post(monday, Repay("debit", 20000, 700, wallet), "paid")
            post(monday, Repay("credit", 8000, 300), "received")
            post(monday, CloseDebt("credit", 2000, true), "gift")
            post(monday, CloseDebt("loss", 5000, false), "writeoff")
            post(monday, External(wallet, 600, FlowKind.Interest))
        }.entries
        val r = rows.report(monday, monday)
        fun check(line: ReportLine, id: String, amount: Long) {
            val matching = rows.mapNotNull { row -> line.contribution(row)?.let { row.entry.id to it } }
            assertEquals(listOf(id to amount), matching)
        }
        check(ReportLine.PrincipalPaid, "paid", r.principalPaid)
        check(ReportLine.InterestPaid, "paid", r.categories.getValue(SpendingCategory.Interest))
        check(ReportLine.PrincipalReceived, "received", r.principalReceived)
        check(ReportLine.InterestReceived, "received", r.interestReceived)
        check(ReportLine.Gifts, "gift", r.categories.getValue(SpendingCategory.Gifts))
        check(ReportLine.Losses, "writeoff", r.loss)
        assertEquals(300L, r.interestReceived)
        assertEquals(900L, r.income)
        assertEquals(2700L, r.net)
        assertEquals(-20100L, r.sources.getValue(wallet).movement)
    }

    @Test fun dailyCashExplainsEveryCentWithoutCountingCarryAsIncome() {
        val rows = Rows().apply {
            post(monday, OpenAccount("Cash", 10000), wallet)
            post(monday, Start(10000))
            post(monday, Purchase(5000))
            val day = monday.plusDays(1)
            val zone = ZoneId.of("Asia/Manila")
            val at = day.atTime(10, 0).atZone(zone).toInstant()
            val actions = listOf(Start(3000, mapOf(wallet to 1000L)), Claim(monday.toString(), CASH, 5000))
            journal.post(Command("report", journal.cursor.revision, day.toString(),
                add = actions.map { Entry(it, at.toEpochMilli(), zone.id) }), at)
            post(day, Move(mapOf(CASH to 1000), wallet))
            post(day, External(CASH, 400, FlowKind.Decrease))
            post(day, Loan("B", 300, Direction.OwedToMe, CASH))
            post(day, Purchase(2000), "meal")
            post(day, Refund("meal", CASH, 800, 800))
        }.entries
        val r = rows.report(monday, sunday)
        assertEquals(BudgetTotals(2, 14000, 5000, -400, -1000, 800, 7000, -300), r.budget)
        assertEquals(11100L, r.budget.unused)
        assertEquals(7000L, r.budget.averageBase)
        assertEquals(13000L, r.income)
        assertEquals("50%", percentage(r.budget.used, r.budget.base))
    }

    @Test fun compareOnlyElapsedDatesAcrossYearAndLeapMonthBoundaries() {
        val today = LocalDate.of(2027, 1, 1)
        assertEquals(Period("2026-01-01", "2026-01-01"), ReportUnit.Year.previous(today, today))
        assertEquals(Period("2026-12-27", "2027-01-01"), ReportUnit.Week.period(today, today))
        assertEquals(Period("2026-12-20", "2026-12-25"), ReportUnit.Week.previous(today, today))
        assertEquals(Period("2024-02-01", "2024-02-29"),
            ReportUnit.Month.previous(LocalDate.of(2024, 3, 1), today))
        val rows = Rows().apply {
            val last = today.minusDays(1)
            post(last, OpenAccount("Cash", 3000), wallet)
            post(last, Purchase(3000, mapOf(wallet to 3000L)), "dinner")
            post(today, Refund("dinner", wallet, 3000, 3000))
        }.entries.report(today, today)
        assertEquals(-3000L, rows.net)
        assertEquals(0L, rows.dayCount())
        assertNull(rows.average(net = true))
        assertEquals(-3000L, rows.average(AverageBasis.Calendar, true))
        assertTrue(rows.categories.isEmpty())
    }
}
