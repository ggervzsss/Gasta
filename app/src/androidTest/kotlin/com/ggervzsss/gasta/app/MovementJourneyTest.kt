package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class MovementJourneyTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = requireFixtureDevice()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(testTimeout = 3.minutes))

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(15_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }
    private fun tap(label: String) = await(hasText(label) and hasClickAction()).performClick()
    private fun icon(label: String) = await(hasContentDescription(label)).performClick()
    private fun button(label: String) = await(hasText(label) and hasClickAction()).performScrollTo()
    private fun amount(text: String) = await(hasContentDescription("Amount")).performTextReplacement(text)

    @Test fun adjustAndTransferOnceThenReturnToStatement() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        fun capture(label: String) {
            ui.waitForIdle()
            captureFixtureWindow("$label-$theme")
        }
        await(hasText("Set budget"))
        icon("Settings")
        tap("Appearance")
        tap(if (theme == "dark") "Dark" else "Light")
        icon("Back")
        icon("Back")
        val at = System.currentTimeMillis()
        fun entry(action: Action) = Entry(action, at, "Asia/Manila")
        val wallet = entry(OpenAccount("Wallet", 20000))
        val bank = entry(OpenAccount("Bank", 50000, AccountType.Bank))
        val before = runBlocking {
            val home = store.home()
            assertEquals(0L, home.cursor.revision)
            store.save(home.command(add = listOf(wallet, bank, entry(Start(16500)))))
            store.home()
        }
        tap("Add")
        amount("100")
        button("Review change").performClick()
        await(hasText("Review entry"))
        capture("increase")
        button("Keep editing").performClick()
        assertEquals(before.cursor, runBlocking { store.home().cursor })
        button("Review change").performClick()
        button("Add to budget").performClick()
        tap("Done")
        await(hasText("₱265.00"))
        tap("Decrease")
        amount("300")
        button("Review change").assertIsNotEnabled()
        capture("short")
        amount("50")
        button("Review change").performClick()
        button("Decrease budget").performClick()
        tap("Done")
        await(hasText("₱215.00"))
        tap("Transfer")
        button("Reverse direction").performClick()
        button("Use several accounts").performClick()
        await(hasContentDescription("Wallet · ₱200.00")).performTextReplacement("50")
        await(hasContentDescription("Bank · ₱500.00")).performTextReplacement("100")
        capture("split")
        button("Review transfer").performClick()
        await(hasText("Record transfer"))
        capture("review")
        button("Record transfer").performTouchInput { doubleClick() }
        tap("View receipt")
        await(hasText("Budget day"))
        icon("Close")
        await(hasText("₱365.00"))
        icon("Accounts")
        tap("Wallet")
        tap("Transfer")
        await(hasText("Wallet · ₱150.00"))
        button("Outside Gasta").performClick()
        amount("20")
        button("Review transfer").performClick()
        button("Record transfer").performClick()
        tap("Done")
        await(hasText("Transfer"))
        val after = runBlocking { store.home() }
        assertEquals(36500L, after.position.available)
        assertEquals(13000L, after.position.balance(wallet.id))
        assertEquals(40000L, after.position.balance(bank.id))
        assertEquals(before.cursor.revision + 4, after.cursor.revision)
        assertEquals(0L, runBlocking { store.report(Period(after.today, after.today)).spending })
    }
}
