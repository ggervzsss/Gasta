package com.ggervzsss.gasta.ledger

import java.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class FinancingTest {
    private val book = Journal("sample")
    private val now = Instant.parse("2026-12-22T09:00:00Z")
    private val pos get() = book.cursor.position
    private fun post(action: Action): String {
        val entry = Entry(action, now.toEpochMilli(), "Asia/Manila")
        book.post(Command("sample", book.cursor.revision, entry.day, add = listOf(entry)), now)
        return entry.id
    }
    private fun effect(id: String) = book.find(id)!!.effect

    @Test fun firstPaymentAndLastRoundingMatchLenderAndCash() {
        val wallet = post(OpenAccount("Bank", 600000))
        val loan = post(Loan("Test", 1540000, Direction.IOwe, wallet, LoanTerms(LoanType.Cash, 540000)))
        assertEquals(1600000, pos.balance(wallet))
        post(LoanDates(loan, Installments("2026-12-28", 12, 1540000)))
        val plan = pos.debts.getValue(loan).plan!!
        assertEquals(128337L, plan.amounts!!.last())
        assertEquals(List(12) { 45000L }, plan.charges)
        val payment = effect(post(Repay(loan, 128333, account = wallet)))
        assertEquals(45000L, payment.spending)
        assertEquals(83333L, payment.principalPaid)
        assertEquals(1411667L, pos.debts.getValue(loan).due)
        assertEquals(495000L, effect(post(Repay(loan, 1411667, account = wallet))).spending)
        assertEquals(60000L, pos.holdings)
    }

    @Test fun groupReceiptSeparatesCategoriesAndChargesAndRoundTrips() {
        val wallet = post(OpenAccount("Wallet", 100000))
        val shirt = post(Loan("Jo", 45000, Direction.IOwe, wallet,
            LoanTerms(LoanType.Purchase, 4000, 1000, "education", 10000)))
        assertEquals(10000L, effect(shirt).spending)
        val dinner = post(Loan("Jo", 15000, Direction.IOwe, terms = LoanTerms(LoanType.Purchase)))
        val cash = post(Loan("Jo", 10000, Direction.IOwe))
        post(BundleLoans(listOf(shirt, dinner, cash)))
        val row = post(Repay(shirt, 70000, account = wallet, components = pos.loanComponents(shirt).principalParts(70000)))
        assertEquals(20000L, pos.balance(wallet))
        val day = bankDate(now.toEpochMilli())
        val report = book.active().report(day, day)
        assertEquals(70000L, report.net)
        assertEquals(65000L, report.principalPaid)
        assertEquals(50000L, report.categories[SpendingCategory.Custom("education")])
        assertEquals(15000L, ReportLine.General.contribution(book.find(row)!!))
        assertEquals(4000L, ReportLine.InterestPaid.contribution(book.find(row)!!))
        assertEquals(1000L, ReportLine.FinancingFees.contribution(book.find(row)!!))
        val codec = Json { encodeDefaults = true }
        val copy = Journal("sample")
        for (record in book.history()) {
            val text = codec.encodeToString(Record.serializer(), record)
            if (record.command.add.single().id == cash) assertFalse(text.contains("terms"))
            copy.post(codec.decodeFromString(Record.serializer(), text).command, now)
        }
        assertEquals(book.cursor, copy.cursor)
        assertEquals(book.active(), copy.active())
    }

    @Test fun partialPaymentAndRescheduleKeepOutstandingChargesExact() {
        val loan = post(Loan("Jo", 50000, Direction.IOwe, terms = LoanTerms(LoanType.Cash, 5000)))
        post(LoanDates(loan, Installments("2027-01-01", 2, 50000,
            amounts = listOf(30000, 20000), charges = listOf(4000, 1000))))
        val first = effect(post(Repay(loan, 9999)))
        val second = effect(post(Repay(loan, 20001)))
        assertEquals(4000L, first.spending + second.spending)
        assertThrows(IllegalArgumentException::class.java) {
            post(LoanDates(loan, Installments("2027-02-01", 1, 20000, charges = listOf(900))))
        }
        post(LoanDates(loan, Installments("2027-02-01", 2, 20000)))
        assertEquals(1000L, effect(post(Repay(loan, 20000))).spending)
    }

    @Test fun unscheduledPartialPaymentsUseCumulativeRounding() {
        val loan = post(Loan("Test", 100, Direction.IOwe, terms = LoanTerms(LoanType.Cash, 25)))
        val portions = List(10) { effect(post(Repay(loan, 1))).spending }
        assertEquals(3L, portions.total())
        assertEquals(22L, effect(post(Repay(loan, 90))).spending)
    }
}
