package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import com.ggervzsss.gasta.app.loans.LoansScreen
import com.ggervzsss.gasta.app.payments.BillsScreen
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.analytics.ReportScreen
import com.ggervzsss.gasta.app.history.HistoryScreen
import com.ggervzsss.gasta.ledger.*
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Test

/** Hold a real read open so even a single loading frame becomes observable. */
class ReadContinuityTest : LedgerScreenFixture() {
    private val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"
    @Test fun returningToTheDeckReusesRecentActivityUntilADeposit() {
        val reads = AtomicInteger()
        var visible by mutableStateOf(true)
        show(dark = dark) { _, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun read(period: Period, limit: Int, offset: Int): List<Posted> {
                        if (period.account == wallet.id) reads.incrementAndGet()
                        return store.read(period, limit, offset)
                    }
                }
            }
            val snapshot by reader.home.collectAsState()
            if (visible) snapshot?.let { home ->
                Surface {
                    com.ggervzsss.gasta.app.accounts.RecentStatement(listOf(wallet.id), wallet.id, home, reader) {}
                }
            }
        }
        node(hasText("Opened Wallet"))
        ui.runOnIdle { visible = false }
        ui.waitForIdle()
        ui.runOnIdle { visible = true }
        node(hasText("Opened Wallet"))
        assertEquals(1, reads.get())
        ui.runOnIdle {
            val home = requireNotNull(model.home.value)
            model.submit(home.command(add = listOf(entry(External(wallet.id, 2300, FlowKind.Deposit))))) {}
        }
        node(hasText("Deposit to Wallet"))
        assertEquals(2, reads.get())
    }

    @Test fun statementUpdatesBalanceAndActivityInOneFrame() {
        val gate = CompletableDeferred<Unit>()
        val blocked = CompletableDeferred<Unit>()
        val reads = AtomicInteger()
        show(dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun read(period: Period, limit: Int, offset: Int): List<Posted> {
                        if (period.account == wallet.id && reads.incrementAndGet() > 1) {
                            blocked.complete(Unit)
                            gate.await()
                        }
                        return store.read(period, limit, offset)
                    }
                }
            }
            Surface {
                com.ggervzsss.gasta.app.accounts.StatementScreen(wallet.id, home, reader, {}, {}, {})
            }
        }
        node(hasText("Balance ₱1,000.00"))
        ui.runOnIdle {
            val home = requireNotNull(model.home.value)
            model.submit(home.command(add = listOf(entry(External(wallet.id, 2300, FlowKind.Deposit))))) {}
        }
        ui.waitUntil(10000) { blocked.isCompleted }
        ui.onNodeWithText("₱1,023.00").assertDoesNotExist()
        ui.onNodeWithText("Balance ₱1,000.00").assertExists()
        gate.complete(Unit)
        node(hasText("Balance ₱1,023.00"))
        ui.onAllNodesWithText("₱1,023.00").onFirst().assertIsDisplayed()
    }

    @Test fun openingInsightsWithdrawsAPendingPeopleSelection() {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        show(Purchase(2000), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun people(period: Period): List<PeopleEvent> {
                        started.complete(Unit)
                        gate.await()
                        return store.people(period)
                    }
                }
            }
            Surface { ReportScreen(home, reader, {}) {} }
        }
        node(hasText("My spending"))
        tap("People", true)
        ui.waitUntil(5000) { started.isCompleted }
        tap("Spending insights")
        node(hasContentDescription("Personalization"))
        gate.complete(Unit)
        node(hasContentDescription("Back")).performClick()
        node(hasText("Summary")).assertIsSelected()
    }

    @Test fun noteProtectsPreviousEntriesUntilTheReadSucceeds() {
        val gate = CompletableDeferred<Unit>()
        val attempts = AtomicInteger()
        val note = entry(OpenSheet("Trip", amount = 5000))
        val cost = entry(NoteItem(note.id, 8500, occurredAt = clock.millis()))
        show(earlier = listOf(note, cost), dark = dark) { home, busy ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun dependents(id: String): List<Posted> {
                        gate.await()
                        if (attempts.incrementAndGet() == 1) throw IOException()
                        return store.dependents(id)
                    }
                }
            }
            Surface {
                com.ggervzsss.gasta.app.notes.NoteDetails(note.id, home.position.sheets.getValue(note.id),
                    home, reader, busy, {}, {}, {}, {}, {})
            }
        }
        node(hasText("₱50.00"))
        ui.onNodeWithContentDescription("Delete note").assertIsNotEnabled()
        gate.complete(Unit)
        tap("Close", true)
        ui.onNodeWithContentDescription("Delete note").assertIsNotEnabled()
        tap("Couldn’t refresh · Try again", true)
        node(hasText("Previous entries")).assertIsDisplayed()
        node(hasText("−₱85.00")).assertIsDisplayed()
        ui.onNodeWithContentDescription("Delete note").assertIsEnabled()
    }

    @Composable
    private fun reading(wrap: () -> LedgerStore): GastaModel {
        val reader = remember { GastaModel(wrap(), clock, context) }
        DisposableEffect(reader) { onDispose { reader.viewModelScope.cancel() } }
        return reader
    }

    @Test fun peopleKeepsThePreviousTabUntilReadyAndReusesTheResult() {
        val gate = CompletableDeferred<Unit>()
        val reads = AtomicInteger()
        show(Purchase(2000, treated = listOf(PersonAmount("Sam", 2000))), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun people(period: Period): List<PeopleEvent> {
                        reads.incrementAndGet()
                        gate.await()
                        return store.people(period)
                    }
                }
            }
            Surface { ReportScreen(home, reader, {}) {} }
        }
        node(hasText("My spending"))
        tap("Cash flow", true)
        node(hasText("Net cash flow"))
        tap("People", true)
        ui.waitUntil(5000) { reads.get() == 1 }
        ui.onNodeWithText("Cash flow").assertIsSelected()
        ui.onNodeWithText("Net cash flow").assertIsDisplayed()
        ui.onNodeWithText("Finding shared expenses").assertDoesNotExist()
        tap("Spending", true)
        gate.complete(Unit)
        ui.onNodeWithText("Spending").assertIsSelected()
        tap("People", true)
        node(hasText("By person")).assertIsDisplayed()
        tap("Cash flow", true)
        tap("People", true)
        node(hasText("By person")).assertIsDisplayed()
        assertEquals(2, reads.get())
    }

    @Test fun reopeningSummaryReusesTotalsOnlyUntilTheNextSave() {
        val reads = AtomicInteger()
        var visible by mutableStateOf(true)
        show(Purchase(8500), dark = dark) { _, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun report(period: Period): Report {
                        reads.incrementAndGet()
                        return store.report(period)
                    }
                }
            }
            val snapshot by reader.home.collectAsState()
            if (visible) snapshot?.let { Surface { ReportScreen(it, reader, {}) {} } }
        }
        node(hasText("Where my money went"))
        ui.runOnIdle { visible = false }
        ui.waitForIdle()
        ui.runOnIdle { visible = true }
        node(hasText("Where my money went"))
        assertEquals(1, reads.get())
        ui.runOnIdle {
            val home = requireNotNull(model.home.value)
            model.submit(home.command(add = listOf(entry(Purchase(1500))))) {}
        }
        ui.waitUntil(10000) { ui.onAllNodesWithText("₱100.00").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(2, reads.get())
    }

    @Test fun summarySkipsComparisonUntilSpendingIsRequested() {
        val reads = AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        show(Purchase(8500), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun report(period: Period): Report {
                        if (period.from == "2026-12-01") {
                            reads.incrementAndGet()
                            gate.await()
                        }
                        return store.report(period)
                    }
                }
            }
            Surface { ReportScreen(home, reader, {}) {} }
        }
        node(hasText("Where my money went"))
        assertEquals(0, reads.get())
        tap("Spending", true)
        ui.waitUntil(5000) { reads.get() == 1 }
        ui.onNodeWithText("Summary").assertIsSelected()
        gate.complete(Unit)
        node(hasText("Spending") and isSelected())
        tap("Summary", true)
        tap("Spending", true)
        node(hasText("Spending") and isSelected())
        assertEquals(1, reads.get())
    }

    @Test fun pendingMonthKeepsTheLabelAndAmountsTogetherAndAcceptsAnotherStep() {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        show(Purchase(8500), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun report(period: Period): Report {
                        if (period == Period("2026-12-01", "2026-12-31")) {
                            started.complete(Unit)
                            gate.await()
                        }
                        return store.report(period)
                    }
                }
            }
            Surface { ReportScreen(home, reader, {}) {} }
        }
        node(hasText("My spending"))
        node(hasContentDescription("Previous period")).performClick()
        ui.waitUntil(5000) { started.isCompleted }
        ui.onNodeWithText("January 2027").assertIsDisplayed()
        ui.onAllNodesWithText("₱85.00")[0].assertIsDisplayed()
        ui.onNodeWithText("December 2026").assertDoesNotExist()
        node(hasContentDescription("Previous period")).performClick()
        gate.complete(Unit)
        node(hasText("November 2026")).assertIsDisplayed()
        ui.onNodeWithText("₱85.00").assertDoesNotExist()
    }

    @Test fun keepTheDateAndRowsTogetherAndHonorRapidWeekChanges() {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        show(Purchase(8500), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun read(period: Period, limit: Int, offset: Int): List<Posted> {
                        if (period.from == "2026-12-25") {
                            started.complete(Unit)
                            gate.await()
                        }
                        return store.read(period, limit, offset)
                    }
                }
            }
            Surface { HistoryScreen(home, reader, {}, {}, null, {}) }
        }
        node(hasText("₱415.00")).assertIsDisplayed()
        node(hasContentDescription("Previous week")).performClick()
        ui.waitUntil(5000) { started.isCompleted }
        ui.onNodeWithText("Today · Jan 1").assertIsDisplayed()
        ui.onNodeWithText("₱415.00").assertIsDisplayed()
        ui.onNodeWithText("Loading activity").assertDoesNotExist()
        ui.onNodeWithContentDescription("Add entry").assertIsNotEnabled()
        node(hasContentDescription("Previous week")).performClick()
        node(hasText("Friday · Dec 18, 2026")).assertIsDisplayed()
        gate.complete(Unit)
        node(hasText("No entries this day")).assertIsDisplayed()
        ui.onNodeWithText("₱415.00").assertDoesNotExist()
        tap("Today", true)
        node(hasText("₱415.00")).assertIsDisplayed()
    }

    @Test fun failedDayReadCanBeDismissedOrRetried() {
        val attempts = AtomicInteger()
        show(Purchase(8500), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun read(period: Period, limit: Int, offset: Int): List<Posted> {
                        if (period.from == "2026-12-25" && attempts.incrementAndGet() <= 2) throw IOException()
                        return store.read(period, limit, offset)
                    }
                }
            }
            Surface { HistoryScreen(home, reader, {}, {}, null, {}) }
        }
        node(hasText("₱415.00"))
        node(hasContentDescription("Previous week")).performClick()
        tap("Close", true)
        node(hasContentDescription("Add entry")).assertIsEnabled()
        ui.onNodeWithText("Today · Jan 1").assertIsDisplayed()
        node(hasContentDescription("Previous week")).performClick()
        tap("Try again", true)
        node(hasText("Friday · Dec 25, 2026")).assertIsDisplayed()
        node(hasText("No entries this day")).assertIsDisplayed()
    }

    @Test fun drillUsesTheVisibleYearAndFailureRetainsItsParent() {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val date = java.time.LocalDate.of(2026, 4, 12).atStartOfDay(clock.zone).toInstant().toEpochMilli()
        val bank = Entry(OpenAccount("Bank", 100000), date, clock.zone.id)
        val expense = Entry(Purchase(5000, mapOf(bank.id to 5000L)), date, clock.zone.id)
        show(earlier = listOf(bank, expense), dark = dark) { h, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun report(period: Period): Report {
                        if (period.from == "2025-01-01") {
                            started.complete(Unit)
                            gate.await()
                        }
                        if (period.from == "2026-03-01") throw IOException()
                        return store.report(period)
                    }
                }
            }
            ReportScreen(h, reader, { error("Lost the displayed year") }) {}
        }
        fun icon(label: String) = node(hasContentDescription(label)).performClick()
        icon("Choose period")
        tap("Year")
        tap("2026")
        tap("Show year")
        node(hasText("2026")).assertIsDisplayed()
        icon("Previous period")
        ui.waitUntil(5000) { started.isCompleted }
        node(hasContentDescription("Monthly net spending")).performTouchInput {
            click(Offset(width * 3.5f / 12f, center.y))
        }
        node(hasText("April 2026")).assertIsDisplayed()
        gate.complete(Unit)
        icon("Previous period")
        tap("Close", true)
        node(hasText("April 2026")).assertIsDisplayed()
        icon("Back")
        node(hasText("2026")).assertIsDisplayed()
    }

    @Test fun loanTabSurvivesDelayedRepayment() = delayedRepayment(payments = false)

    @Test fun paymentsStayMountedDuringDelayedRepayment() = delayedRepayment(payments = true)

    private fun delayedRepayment(payments: Boolean) {
        val loan = entry(Loan("Traveler", 30000, Direction.IOwe))
        val schedule = entry(LoanDates(loan.id, Installments("2027-01-01", 3, 30000)))
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        show(earlier = listOf(loan, schedule), dark = dark) { h, b ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun relatedActivity(ids: Set<String>): List<Posted> {
                        if (calls.incrementAndGet() > 1) {
                            started.complete(Unit)
                            gate.await()
                        }
                        return store.relatedActivity(ids)
                    }
                }
            }
            if (payments) BillsScreen(h, reader, b, {}, {})
            else LoansScreen(h, reader, b, {}, {}, loan.id)
        }
        if (payments) tap("Traveler") else tap("Activity", true)
        ui.runOnIdle {
            model.submit(requireNotNull(model.home.value).command(add = listOf(entry(Repay(loan.id, 3000))))) {}
        }
        ui.waitUntil(10000) { started.isCompleted }
        node(hasText("Record payment")).assertIsNotEnabled()
        if (!payments) node(hasText("Activity")).assertIsSelected()
        gate.complete(Unit)
        if (payments) node(hasText("View receipt")).assertExists()
        else {
            node(hasText("Loan repayment")).assertExists()
            node(hasText("Activity")).assertIsSelected()
        }
        node(hasText("Record payment")).assertIsEnabled()
    }

    @Test fun returningToInsightsKeepsTheLastOutlookUntilRefresh() {
        val gate = CompletableDeferred<Unit>()
        val reads = AtomicInteger()
        show(Purchase(1500), dark = dark) { h, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun spendingOutlook(at: java.time.Instant, cursor: Cursor): SpendingOutlook? {
                        if (reads.incrementAndGet() > 1) gate.await()
                        return store.spendingOutlook(at, cursor)
                    }
                }
            }
            ReportScreen(h, reader, {}) {}
        }
        tap("Spending insights")
        val patterns = node(hasText("Spending patterns")).performScrollTo()
        val top = patterns.fetchSemanticsNode().boundsInRoot.top
        node(hasContentDescription("Personalization")).performClick()
        node(hasText("Expense suggestions")).assertExists()
        node(hasContentDescription("Back")).performClick()
        ui.waitUntil(5000) { reads.get() == 2 }
        ui.onNodeWithText("Preparing spending insights").assertDoesNotExist()
        assertEquals(top, patterns.fetchSemanticsNode().boundsInRoot.top, 1f)
        gate.complete(Unit)
    }
}
