package com.ggervzsss.gasta.app

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.analytics.ReportScreen
import com.ggervzsss.gasta.app.entry.DraftModel
import com.ggervzsss.gasta.app.entry.EntryOverlay
import com.ggervzsss.gasta.app.entry.PaidForSomeone
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.entry.withPayment
import com.ggervzsss.gasta.app.entry.ManualDraft
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.app.settings.ApplyPreferences
import com.ggervzsss.gasta.app.settings.TextSize
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PeopleJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val dark = theme == "dark"

    private fun capture(name: String) {
        ui.waitForIdle()
        captureFixtureWindow("$name-$theme")
    }

    private fun manualEntry() {
        show(dark = dark) { h, busy ->
            val drafts = remember { DraftModel(context, store) }
            val transition = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                drafts.load(h.cursor.generation)
                drafts.open(h, clock.millis())
            }
            DisposableEffect(drafts) { onDispose { drafts.viewModelScope.cancel() } }
            EntryOverlay(model, drafts, h, busy, transition, {}, {}, {}, {}, {}, {})
        }
    }

    @Test fun receivedTreatUsesNoBalanceAndRemembersTheGiver() {
        manualEntry()
        tap("6", true)
        tap("0", true)
        tap("Payment")
        tap("Treat for me")
        node(hasText("Use treat")).assertIsNotEnabled()
        field("Name", "Sam")
        capture("received")
        tap("Use treat")
        node(hasText("Treat for me · Sam"))
        val before = runBlocking { store.report(day).totals }
        val end = save("Save expense · ₱60.00", true)
        assertTrue(end.debts.isEmpty())
        assertEquals(50000L, end.available)
        runBlocking {
            assertEquals(before, store.report(day).totals)
            assertEquals(listOf("Sam"), store.recentPeople())
            val event = store.people(day).single()
            assertEquals(ShareKind.TreatReceived, event.kind)
            assertEquals(6000L, event.cents)
        }
    }

    @Test fun halfTreatUsesOneDebitAndKeepsEntryOpen() {
        manualEntry()
        tap("3", true)
        tap("0", true)
        node(hasText("Save expense · ₱30.00")).assertIsEnabled()
        capture("manual")
        tap("Paid for someone")
        field("Name", "Sam")
        tap("Continue")
        node(hasText("Half", substring = true) and hasClickAction()).performScrollTo().performClick()
        capture("treat")
        tap("Apply")
        node(hasText("Treat · ₱15.00"))
        val end = save("Save expense · ₱30.00", true)
        assertEquals(47000L, end.available)
        assertTrue(end.debts.isEmpty())
        node(hasText("Add expense")).assertExists()
        runBlocking {
            assertEquals(3000L, store.report(day).spending)
            assertEquals(1500L, store.people(day).single().cents)
            assertEquals(listOf("Sam"), store.recentPeople())
        }
    }

    @Test fun splitTreatLeavesOnlyMyPartOnTheDailyBudget() {
        var result: Plan? = null
        show(dark = dark) { h, _ ->
            ApplyPreferences(Appearance(textSize = TextSize.Largest)) {
                PlanPanel(h.position, 9000, Plan(), {}, store = store) { result = it }
            }
        }
        tap("Split")
        tap("+ Add source")
        tap("Treat for me")
        field("Name", "A long name for a sample giver")
        field("Amount (₱)", "30.25")
        tap("Add source")
        capture("received-split")
        tap("Apply split")
        ui.waitForIdle()
        val buy = requireNotNull(result).purchase(9000, null)
        assertEquals(5975L, buy.personal)
        assertEquals(3025L, buy.treatsReceived.single().cents)
    }

    @Test fun splitFirstBuildsTheAmountFromDailyBudgetAndAContribution() {
        var result: Plan? = null
        show(dark = dark) { h, _ ->
            PlanPanel(h.position, 0L, Plan(), {}, store = store) { result = it }
        }
        node(hasText("Treat for me") and hasClickAction()).performScrollTo().assertIsDisplayed()
        capture("payment")
        tap("Split")
        tap("+ Add source")
        tap("Daily budget")
        field("Amount (₱)", "20.75")
        tap("Add source")
        tap("+ Add source")
        tap("Contribution")
        field("Name", "Kai")
        field("Amount (₱)", "10.25")
        tap("Add source")
        capture("split-first")
        tap("Apply split")
        ui.waitForIdle()
        val draft = ManualDraft(day.from).withPayment(requireNotNull(result))
        assertEquals("31", draft.expression)
        val buy = draft.plan.purchase(calculate(draft.expression).cents, null)
        assertEquals(2075L, buy.personal)
        assertEquals(1025L, buy.contributions.single().cents)
    }

    @Test fun keepMyShareAndMixLendingWithTreats() {
        var result: Plan? = null
        show(dark = dark) { _, _ ->
            PaidForSomeone(Plan(), 15000, store, {}) { result = it }
        }
        field("Name", "Rei")
        tap("Continue")
        tap("Lent")
        tap("+ Add another person")
        field("Name", "Luz")
        tap("Continue")
        tap("Amount for others")
        tap("Keep one equal share for myself")
        tap("Use amount")
        tap("Rei")
        tap("Treat")
        tap("Save share")
        capture("mixed")
        tap("Apply")
        ui.waitForIdle()
        val receipt = requireNotNull(result).purchase(15000, null)
        assertEquals(5000L, receipt.treated.single().cents)
        assertEquals("Luz", receipt.advanced.single().person)
        assertEquals(5000L, receipt.advanced.single().cents)
        assertEquals(10000L, receipt.personal)
    }

    private fun analytics(vararg actions: Action) {
        show(*actions, dark = dark) { h, busy ->
            var selected by remember { mutableStateOf<String?>(null) }
            Surface {
                ReportScreen(h, model, {}) { selected = it }
                selected?.let { ReceiptPanel(model, h, it, busy, { selected = null }) }
            }
        }
        node(hasText("Summary")).assertIsSelected()
        tap("People", true)
    }

    @Test fun noReceivedTreatsInAnEmptyPeriod() {
        analytics()
        node(hasText("No shared expenses in this period.")).performScrollTo().assertIsDisplayed()
        tap("Treats for me")
        node(hasText("No matching expenses in this period."))
        node(hasContentDescription("Close")).performClick()
        ui.onNodeWithText("By person").assertDoesNotExist()
    }

    @Test fun receivedTreatOpensTheGiverCategoryReceiptAndEditor() {
        analytics(Purchase(6000, emptyMap(), category = "food", treatsReceived = listOf(PersonAmount("Sam", 6000))))
        val summary = hasText("Treats for me") and hasText("₱60.00")
        node(summary).assertIsDisplayed()
        capture("received-people")
        node(hasText("Sam") and hasText("₱60.00")).performScrollTo().performClick()
        node(hasText("By category"))
        node(summary).assertIsDisplayed()
        capture("received-person")
        ui.onAllNodes(hasText("Food") and hasText("₱60.00")).onFirst().performScrollTo().performClick()
        node(hasContentDescription("Close"))
        ui.onAllNodes(hasText("Treat for me") and hasClickAction()).onLast().performClick()
        node(hasText("Treat from Sam")).performScrollTo().assertIsDisplayed()
        node(hasContentDescription("Expense options")).performClick()
        tap("Edit expense", fixed = true)
        node(hasText("Treat for me · Sam")).assertExists()
        field("Amount (₱)", "65")
        // The IME can still be moving the sheet after text replacement. Invoke the
        // named button action so a coordinate tap cannot land on the scrim.
        node(hasText("Review changes") and hasClickAction()).assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick)
        node(hasText("Treat from Sam"))
        val end = save("Confirm")
        assertEquals(50000L, end.available)
        assertEquals(6500L, runBlocking { store.people(day).single().cents })
        node(hasText("Treats for me") and hasText("₱65.00")).assertIsDisplayed()
    }

    @Test fun traceOnePersonAndReturnToTheSameMetric() {
        val lent = PersonAmount("Sam", 3500)
        analytics(Purchase(12000, mapOf(CASH to 10000L), category = "food",
            advanced = listOf(lent), contributions = listOf(PersonAmount("Jo", 2000)),
            treated = listOf(PersonAmount("Sam", 4500))), Repay(lent.id, 500, account = CASH))
        node(hasText("₱30.00 still owed"))
        capture("people")
        tap("Treats", true)
        node(hasText("Lent") and !hasText("₱35.00") and hasClickAction()).performClick()
        tap("Sam", true)
        node(hasText("By category"))
        capture("person")
        tap("People", true)
        node(hasText("By person"))
        node(hasText("Lent") and !hasText("₱35.00") and hasClickAction()).assertExists()
        tap("Spent on treats", true)
        node(hasContentDescription("Close"))
        ui.onAllNodes(hasText("Sam · Treat") and hasClickAction()).onLast().performClick()
        node(hasText("Treat for Sam"))
        node(hasText("Jo contributed"))
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun largeAmountsStayExactBesideLongNames() {
        val amount = 123456789012L
        analytics(External(wallet.id, amount, FlowKind.Deposit),
            Purchase(amount - 1, emptyMap(), treatsReceived = listOf(PersonAmount("A long name for a sample giver", amount - 1))),
            Purchase(amount, mapOf(wallet.id to amount),
            treated = listOf(PersonAmount("A long name for a sample recipient", amount))))
        node(hasText("By person"))
        ui.onAllNodesWithText("₱1,234,567,890.12").onFirst().assertIsDisplayed()
        node(hasText("Treats for me") and hasText("₱1,234,567,890.11")).assertIsDisplayed()
        capture("people-large")
    }
}
