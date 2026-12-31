package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.accounts.AccountSettings
import com.ggervzsss.gasta.app.accounts.AccountsScreen
import com.ggervzsss.gasta.app.accounts.CreateAccountPanel
import com.ggervzsss.gasta.app.accounts.StatementScreen
import com.ggervzsss.gasta.app.design.FeedbackHost
import com.ggervzsss.gasta.app.design.FeedbackWindow
import com.ggervzsss.gasta.app.design.LocalFeedbackHost
import com.ggervzsss.gasta.app.design.Primary
import com.ggervzsss.gasta.app.design.SaveNotice
import com.ggervzsss.gasta.ledger.*
import androidx.lifecycle.viewModelScope
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AccountsJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun capture(name: String) {
        ui.waitForIdle()
        captureFixtureWindow("$name-$theme")
    }

    @Test fun neighboringCardsLoadOnceAndNeverShowAnotherAccountsRows() {
        val reads = AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        show(OpenAccount("Bank", 2500), dark = theme == "dark") { home, _ ->
            val reader = remember {
                GastaModel(object : LedgerStore by store {
                    override suspend fun read(period: Period, limit: Int, offset: Int): List<Posted> {
                        if (limit == 4 && period.account != wallet.id) {
                            reads.incrementAndGet()
                            gate.await()
                        }
                        return store.read(period, limit, offset)
                    }
                }, clock, context)
            }
            DisposableEffect(reader) { onDispose { reader.viewModelScope.cancel() } }
            AccountsScreen(home, reader, {}, {}, {}, {})
        }
        node(hasText("Opened Wallet")).assertIsDisplayed()
        ui.waitUntil(5000) { reads.get() == 1 }
        icon("Next account")
        node(hasText("Bank") and hasClickAction()).assertIsDisplayed()
        ui.onNodeWithText("Opened Wallet").assertDoesNotExist()
        ui.onNodeWithText("Loading activity").assertDoesNotExist()
        icon("Previous account")
        node(hasText("Opened Wallet")).assertIsDisplayed()
        gate.complete(Unit)
        icon("Next account")
        node(hasText("Opened Bank")).assertIsDisplayed()
        assertEquals(1, reads.get())
        ui.runOnIdle {
            val home = requireNotNull(model.home.value)
            val bank = home.position.accounts.keys.single { it != wallet.id }
            model.submit(home.command(add = listOf(entry(External(bank, 1000, FlowKind.Deposit))))) {}
        }
        node(hasText("Deposit to Bank")).assertIsDisplayed()
        assertEquals(2, reads.get())
    }

    @Test fun openingAnotherAccountFormDoesNotMoveThePreviousNoticeIntoIt() {
        show(dark = theme == "dark") { home, _ ->
            val host = remember { FeedbackHost() }
            var form by remember { mutableStateOf(false) }
            CompositionLocalProvider(LocalFeedbackHost provides host) {
                LaunchedEffect(host) {
                    host.state.showSnackbar(SaveNotice("Account added"))
                }
                Box(Modifier.fillMaxSize()) {
                    Primary("Open another") { form = true }
                    FeedbackWindow(Modifier.align(Alignment.BottomCenter))
                }
                if (form) CreateAccountPanel(model, home, false, {})
            }
        }
        node(hasText("Account added")).assertIsDisplayed()
        click("Open another")
        node(hasText("New account")).assertIsDisplayed()
        ui.onNodeWithText("Account added").assertDoesNotExist()
        capture("new-without-stale-notice")
    }

    @Test fun changingProviderRetainsInputsAndKeepsCustomNamesSeparate() {
        show(dark = theme == "dark") { home, busy ->
            CreateAccountPanel(model, home, busy, {})
        }
        node(hasText("Banks")).assertIsDisplayed()
        for (provider in Institution.entries) node(hasText(provider.title) and hasClickAction()).assertExists()
        capture("account-picker")
        ui.onNodeWithText("Account type").assertDoesNotExist()
        ui.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        tap("Other bank")
        node(hasText("Create account")).assertIsNotEnabled()
        field("Bank name", "Island Bank")
        field("Nickname (optional)", "Payroll")
        field("Opening balance (optional)", "825.50")
        tap("Change")
        node(hasText("Other bank")).assertIsSelected()
        tap("Other e-wallet")
        node(hasContentDescription("E-wallet name")).assertTextEquals("")
        node(hasText("Create account")).assertIsNotEnabled()
        field("E-wallet name", "Pocket")
        tap("Change")
        tap("Other bank")
        node(hasContentDescription("Bank name")).assertTextEquals("Island Bank")
        node(hasContentDescription("Nickname (optional)")).assertTextEquals("Payroll")
        node(hasContentDescription("Opening balance (optional)")).assertTextEquals("825.50")
        awaitKeyboardResize()
        capture("custom-bank")
        val result = save("Create account")
        val account = result.accounts.values.single { it.name == "Island Bank · Payroll" }
        assertEquals(AccountType.Bank, account.kind)
        assertEquals("Island Bank", account.issuer)
        assertEquals(82550L, account.balance)
    }

    @Test fun cycleCardsAndSelectAProviderWithoutChangingItsArtwork() {
        val accounts = Institution.entries.mapIndexed { index, bank ->
            OpenAccount(bank.title, 84000L + 1000L * index, bank.kind, bank.title)
        }
        show(*accounts.toTypedArray(), dark = theme == "dark") { home, _ ->
            AccountsScreen(home, model, {}, {}, {}, {})
        }
        node(hasContentDescription("Open Wallet"))
        icon("Previous account")
        node(hasContentDescription("Open Cash wallet"))
        capture("cash")
        icon("Next account")
        node(hasContentDescription("Open Wallet"))
        for (bank in Institution.entries.take(5)) {
            icon("Next account")
            node(hasContentDescription("Open " + bank.title))
            node(hasText(bank.title) and hasClickAction())
            capture(bank.name.lowercase())
        }
        node(hasContentDescription("Open Maya")).performTouchInput { swipeRight() }
        node(hasContentDescription("Open GCash"))
        icon("Simple view")
        node(hasText("All accounts"))
        capture("simple")
        ui.onNodeWithContentDescription("Hide balances").assertDoesNotExist()
        node(hasText("₱1,000.00")).assertIsDisplayed()
        icon("Card view")
        node(hasContentDescription("Open GCash"))
        icon("New account")
        tap("MariBank")
        node(hasText("Create account")).assertIsNotEnabled()
        field("Nickname (optional)", "GoTyme")
        node(hasText("Create account")).assertIsNotEnabled()
        field("Nickname (optional)", "Savings")
        field("Opening balance (optional)", "250")
        node(hasText("250") and hasSetTextAction()).assertIsDisplayed()
        capture("new")
        val position = save("Create account")
        val savings = position.accounts.values.single { it.nickname == "Savings" }
        assertEquals(Institution.MariBank, savings.institution)
        assertEquals(25000L, savings.balance)
        node(hasContentDescription("Open MariBank · Savings"))
        node(hasText("₱250.00") and hasClickAction()).assertIsDisplayed()
    }

    @Test fun createClassicBanksFromThePickerAndOpenTheirStatements() {
        var selected by mutableStateOf<String?>(null)
        show(dark = theme == "dark") { home, _ ->
            val id = selected
            val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            if (id == null) holder.SaveableStateProvider("accounts") {
                AccountsScreen(home, model, {}, { selected = it }, {}, {})
            } else StatementScreen(id, home, model, { selected = null }, {}, {})
        }
        val banks = listOf(Institution.BDO, Institution.BPI, Institution.CIMB, Institution.Metrobank,
            Institution.PNB, Institution.SecurityBank, Institution.UnionBank)
        for (bank in banks) {
            icon("New account")
            if (bank == banks.first()) capture("bank-picker")
            if (bank == banks.last()) {
                node(hasText("Other bank") and hasClickAction()).performScrollTo().assertIsDisplayed()
                capture("bank-picker-end")
            }
            tap(bank.title)
            field("Opening balance (optional)", "125")
            awaitKeyboardResize()
            node(hasText("Create account")).performScrollTo().assertIsDisplayed().assertIsEnabled()
            val position = save("Create account")
            val account = position.accounts.entries.single { it.value.institution == bank }
            assertEquals(bank.title, account.value.issuer)
            assertEquals(12500L, account.value.balance)
            val name = bank.name.lowercase()
            node(hasContentDescription("Open " + bank.title)).assertIsDisplayed()
            capture(name)
            icon("Open " + bank.title)
            node(hasText("Balance ₱125.00")).assertIsDisplayed()
            assertEquals(account.key, selected)
            capture("$name-statement")
            icon("Back")
            node(hasContentDescription("Open " + bank.title))
        }
    }

    @Test fun settingsWithOldRatesOnlyOfferAccountManagement() {
        val bank = entry(OpenAccount("Savings", 0))
        val plan = entry(SetInterest(bank.id, RateTiers(325, 100_000_000, 375, 2000), true))
        show(dark = theme == "dark", earlier = listOf(bank, plan)) { h, _ ->
            AccountSettings(bank.id, h, model, {}, {})
        }
        node(hasText("Edit nickname"))
        ui.onNodeWithText("Interest").assertDoesNotExist()
        tap("Archive account")
        ui.onNodeWithText("interest", substring = true, ignoreCase = true).assertDoesNotExist()
        assertTrue(save("Archive account").accounts.getValue(bank.id).archived)
    }

    @Test fun keepTheRunningBalanceWhenFilteredAndPreserveAnArchivedStatement() {
        show(External(wallet.id, 2500, FlowKind.Withdrawal), External(wallet.id, 1000, FlowKind.Deposit),
            dark = theme == "dark") { home, _ ->
            StatementScreen(wallet.id, home, model, {}, {}, {})
        }
        node(hasText("Balance ₱985.00"))
        capture("statement")
        click("Money out")
        node(hasText("Balance ₱975.00")).assertIsDisplayed()
        ui.onNodeWithText("Balance ₱985.00").assertDoesNotExist()
        icon("Account settings")
        tap("Remove unused account")
        node(hasText("Move the remaining", substring = true))
        capture("blocked")
        tap("Keep account")
        tap("Archive account")
        assertTrue(save("Archive account").accounts.getValue(wallet.id).archived)
        node(hasText("Archived balance"))
        ui.onNodeWithText("Transfer").assertDoesNotExist()
        node(hasText("Balance ₱975.00")).assertExists()
        icon("Account settings")
        tap("Restore account")
        assertFalse(save("Restore account").accounts.getValue(wallet.id).archived)
        assertEquals(98500L, runBlocking { store.home().position.balance(wallet.id) })
    }

    @Test fun removeOnlyTheUnusedZeroBalanceOpening() {
        var done by mutableStateOf(false)
        show(OpenAccount("Spare", 0, AccountType.Bank), dark = theme == "dark") { home, _ ->
            val id = home.position.accounts.entries.find { it.value.name == "Spare" }?.key
            if (!done && id != null) StatementScreen(id, home, model, { done = true }, {}, {})
        }
        icon("Account settings")
        tap("Remove unused account")
        node(hasText("Confirm removal"))
        capture("remove")
        val end = save("Confirm removal")
        assertTrue(done)
        assertEquals(setOf(wallet.id), end.accounts.keys)
    }

    @Test fun archivedRowsBelongOnlyToListMode() {
        show(OpenAccount("Savings", 30000), UpdateAccount(wallet.id, "Wallet", true),
            dark = theme == "dark") { home, _ ->
            AccountsScreen(home, model, {}, {}, {}, {})
        }
        node(hasText("Recent activity"))
        ui.onNodeWithText("Archived accounts (1)").assertDoesNotExist()
        icon("Simple view")
        click("Archived accounts (1)")
        node(hasText("Archived")).assertExists()
        icon("Card view")
        node(hasText("Recent activity"))
        ui.onNodeWithText("Archived").assertDoesNotExist()
    }

    @Test fun archivedOnlyListKeepsTheStatementReachable() {
        var opened by mutableStateOf<String?>(null)
        show(UpdateAccount(wallet.id, "Wallet", true), dark = theme == "dark") { home, _ ->
            AccountsScreen(home, model, {}, { opened = it }, {}, {})
        }
        node(hasText("All accounts archived"))
        capture("archived")
        click("Wallet")
        assertEquals(wallet.id, opened)
    }

    @Test fun openTheSameProviderStatementFromTheCardAndViewAll() {
        var selected by mutableStateOf<String?>(null)
        show(OpenAccount("GCash", 84000, AccountType.Wallet, "GCash"), dark = theme == "dark") { h, _ ->
            val id = selected
            val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            if (id == null) holder.SaveableStateProvider("accounts") {
                AccountsScreen(h, model, {}, { selected = it }, {}, {})
            }
            else StatementScreen(id, h, model, { selected = null }, {}, {})
        }
        icon("Next account")
        node(hasText("GCash") and hasClickAction())
        icon("Open GCash")
        node(hasText("Balance ₱840.00"))
        capture("provider")
        val fromCard = selected
        assertNotNull(fromCard)
        icon("Back")
        node(hasText("GCash") and hasClickAction())
        click("View all")
        node(hasText("Account balance"))
        assertEquals(fromCard, selected)
    }
}
