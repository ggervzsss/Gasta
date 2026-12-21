package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Real panels, real Room and one disposable database per test. */
@RunWith(AndroidJUnit4::class)
class SecondaryFlowTest {
    companion object {
        @JvmStatic @BeforeClass fun requireIsolatedEmulator() = requireFixtureDevice()
    }

    @get:Rule val ui = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val clock = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneId.of("Asia/Manila"))
    private val db = "screens-" + newId() + ".db"
    private lateinit var store: RoomLedger
    private lateinit var model: GastaModel
    private fun entry(a: Action) = Entry(a, clock.millis(), clock.zone.id)
    private val wallet = entry(OpenAccount("Wallet", 100000))
    private val day = Period("2027-01-01", "2027-01-01")

    private fun show(vararg extra: Action, dark: Boolean = false, content: @Composable (Dashboard, Boolean) -> Unit) {
        assertEquals("com.ggervzsss.gasta.app.debug", context.packageName)
        store = RoomLedger.open(context, clock, db)
        runBlocking {
            store.save(store.home().command(add = listOf(wallet,entry(Start(50000))) + extra.map(::entry)))
        }
        model = ui.runOnIdle { GastaModel(store, clock, context) }
        ui.setContent {
            val home by model.home.collectAsState()
            val busy by model.busy.collectAsState()
            GastaTheme(dark, false) { home?.let { content(it, busy) } }
        }
    }

    @After fun close() {
        if (::model.isInitialized) ui.runOnIdle { model.viewModelScope.cancel() }
        if (::store.isInitialized) {
            store.close()
            context.deleteDatabase(db)
        }
    }

    private fun node(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(30000) {
            assertNull(model.errorMessage.value)
            ui.onAllNodes(matcher).fetchSemanticsNodes().size == 1
        }
        return ui.onNode(matcher)
    }
    private fun tap(label: String) = node(hasText(label) and hasClickAction()).performScrollTo().performClick()
    private fun field(label: String, value: String) =
        node(hasSetTextAction() and hasText(label)).performScrollTo().performTextReplacement(value)
    private fun save(label: String): Position {
        val before = requireNotNull(model.home.value).cursor.revision
        tap(label)
        ui.waitUntil(30000) {
            assertNull(model.errorMessage.value)
            !model.busy.value && model.home.value?.cursor?.revision == before + 1
        }
        ui.waitForIdle()
        return runBlocking { store.home().position }
    }

    @Test fun groupSettlementDefaultsToNotesAndOnlyExplicitMovementChangesWallet() {
        show(dark = true) { h,b -> GroupsScreen(h,model,b,{}) }
        tap("Create a group")
        field("Group name","Trip")
        field("Names separated by commas","Sam")
        save("Create group")
        tap("Record group expense")
        field("Amount (₱)","1000")
        tap("Me")
        val start = save("Record in group")
        assertEquals(50000L,start.groups.values.single().suggestions().single().cents)
        tap("Sam → Me")
        val note = save("Settle")
        assertEquals(100000L,note.balance(wallet.id))
        assertTrue(note.groups.values.single().suggestions().isEmpty())
        tap("Sam → Me")
        save("Confirm undo")
        tap("Sam → Me")
        tap("New movement")
        tap("Wallet")
        assertEquals(150000L,save("Settle").balance(wallet.id))
        tap("Sam → Me")
        assertEquals(100000L,save("Confirm undo").balance(wallet.id))
        assertEquals(0L,runBlocking { store.report(day).spending })
        assertTrue(save("Archive group").groups.values.single().definition.archived)
        tap("Trip")
        assertFalse(save("Restore group").groups.values.single().definition.archived)
    }

    @Test fun editArchiveRestoreAndDeleteOpenSheetWithoutMovingMoney() {
        show { h,b -> SheetsScreen(h,model,b,{}) }
        tap("Create a sheet")
        field("Title","Snacks")
        field("Paid by","Pat")
        field("Source label","Cash")
        field("Portion (₱)","97.25")
        assertEquals(9725L,save("Save sheet").sheets.values.single().cents)
        tap("Snacks")
        field("Title","Lunch")
        save("Save sheet")
        tap("Lunch")
        assertTrue(save("Archive").sheets.values.single().archived)
        tap("Lunch")
        assertFalse(save("Restore").sheets.values.single().archived)
        tap("Lunch")
        tap("Delete sheet")
        val end = save("Confirm delete")
        assertTrue(end.sheets.isEmpty())
        assertEquals(150000L,end.holdings)
        assertEquals(0L,runBlocking { store.report(day).spending })
    }

    @Test fun recurringBillAndReceiptLink() {
        var receipt = ""
        show { h,b -> BillsScreen(h,model,b,{},{ receipt = it }) }
        tap("Add your first bill")
        field("Bill name","Water")
        field("Due date · YYYY-MM-DD","2027-01-31")
        field("Amount (₱) · optional","175.50")
        tap("Repeat monthly")
        save("Save bill")
        tap("Water")
        val end = save("Record payment · ₱175.50")
        assertEquals("2027-02-28",end.bills.values.single().due)
        assertEquals(32450L,end.cash)
        tap("Water")
        tap("Paid 2027-01-01")
        ui.waitForIdle()
        assertEquals(end.bills.values.single().paid.single().receipt,receipt)
        assertEquals(17550L,runBlocking { store.report(day).spending })
    }

    @Test fun partialPrincipalWithInterestThenRecordOnly() {
        show(dark = true) { h,b -> LoansScreen(h,model,b,{},{}) }
        tap("Record a loan")
        field("Name","Pat")
        field("Amount (₱)","200")
        assertEquals(150000L,save("Record loan").holdings)
        tap("Pat")
        field("Principal (₱)","75")
        field("Interest (₱) · optional","5")
        tap("Wallet")
        val paid = save("Record repayment")
        assertEquals(92000L,paid.balance(wallet.id))
        assertEquals(12500L,paid.debts.values.single().due)
        tap("Pat")
        tap("Record only")
        val end = save("Record repayment")
        assertEquals(0L,end.debts.values.single().due)
        assertEquals(92000L,end.balance(wallet.id))
        assertEquals(500L,runBlocking { store.report(day).spending })
    }

    @Test fun mixedReceiptShowsOnlyWalletDebit() {
        val receipt = Purchase(20000, mapOf(CASH to 6000L,wallet.id to 9000L),
            borrowed = listOf(PersonAmount("Sam",5000)), advanced = listOf(PersonAmount("Jo",6000)))
        show(receipt) { h,_ -> StatementScreen(wallet.id,h,model,{},{},{}) }
        node(hasText("−₱90.00")).assertIsDisplayed()
        node(hasText("Balance ₱910.00")).assertIsDisplayed()
        ui.onNodeWithText("−₱150.00").assertDoesNotExist()
        assertEquals(14000L,runBlocking { store.report(day).spending })
    }
}
