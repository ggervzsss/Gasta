package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*

class SecondaryFlowTest : LedgerScreenFixture() {
    @Test fun groupSettlementDefaultsToNotesAndOnlyExplicitMovementChangesWallet() {
        show(dark = true) { h,b -> GroupsScreen(h,model,b,{}) }
        tap("Create a group")
        field("Group name","Trip")
        field("My name", "Me")
        field("Member 2", "Sam")
        save("Create group")
        fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
        click("+ Add expense")
        field("Total amount (₱)","1000")
        field("Description", "Hotel")
        val start = save("Save expense")
        assertEquals(50000L,start.groups.values.single().suggestions().single().cents)
        click("Settle up")
        tap("Sam → Me")
        val note = save("Save payment")
        assertEquals(100000L,note.balance(wallet.id))
        assertTrue(note.groups.values.single().suggestions().isEmpty())
        click("Sam → Me")
        tap("Undo settlement")
        save("Confirm")
        click("Settle up")
        tap("Sam → Me")
        tap("New movement")
        tap("Choose an account")
        tap("Wallet")
        assertEquals(150000L,save("Save payment").balance(wallet.id))
        click("Sam → Me")
        tap("Undo settlement")
        assertEquals(100000L,save("Confirm").balance(wallet.id))
        assertEquals(0L,runBlocking { store.report(day).spending })
        node(hasContentDescription("Group options")).performClick()
        assertTrue(save("Archive group").groups.values.single().definition.archived)
        click("Archived groups")
        click("Trip")
        click("Restore group")
        ui.waitUntil(15000) { model.home.value?.position?.groups?.values?.singleOrNull()?.definition?.archived == false }
        assertFalse(runBlocking { store.home() }.position.groups.values.single().definition.archived)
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
        tap("Monthly")
        save("Save bill")
        tap("Water")
        tap("Record payment")
        val end = save("Save payment")
        assertEquals("2027-02-28",end.bills.values.single().due)
        assertEquals(32450L,end.cash)
        tap("Water")
        tap("View receipt")
        ui.waitForIdle()
        assertEquals(end.bills.values.single().paid.single().receipt,receipt)
        assertEquals(17550L,runBlocking { store.report(day).spending })
    }

    @Test fun partialPrincipalWithInterestThenRecordOnly() {
        show(dark = true) { h,b -> LoansScreen(h,model,b,{},{}) }
        tap("Record a loan")
        field("Borrowed from","Pat")
        field("Amount (₱)","200")
        assertEquals(150000L,save("Save loan").holdings)
        node(hasText("Record payment") and hasClickAction()).performClick()
        field("Amount paid (₱)","75")
        tap("+ Add interest")
        field("Interest (₱)","5")
        tap("Choose an account")
        tap("Wallet")
        val paid = save("Save payment")
        assertEquals(92000L,paid.balance(wallet.id))
        assertEquals(12500L,paid.debts.values.single().due)
        node(hasText("Record payment") and hasClickAction()).performClick()
        tap("Record only")
        val end = save("Save payment")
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
