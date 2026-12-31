package com.ggervzsss.gasta.app

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.accounts.HeldScreen
import com.ggervzsss.gasta.app.entry.DraftModel
import com.ggervzsss.gasta.app.entry.EntryOverlay
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HeldEntryTest : LedgerScreenFixture() {
    private val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"
    private val bank = entry(OpenAccount("Bank", 10000))
    private val deposit = entry(FundEntry(bank.id, FundKind.Deposit, 2000, owner = "Sam", purpose = "Supplies"))

    private fun purchase(floating: Boolean) {
        show(dark = dark, earlier = listOf(bank, deposit), openBudget = false) { h, busy ->
            val drafts = remember { DraftModel(context, store) }
            val transition = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                if (floating) drafts.startWidget(h, clock.millis(), false)
                else drafts.load(h.cursor.generation)
            }
            DisposableEffect(drafts) { onDispose { drafts.viewModelScope.cancel() } }
            val state by drafts.state.collectAsState()
            if (!floating && state != null && state?.working == null) {
                HeldScreen(bank.id, deposit.id, model, h, busy, {}, {}, {}) { share ->
                    drafts.open(h, clock.millis(), held = share)
                }
            } else EntryOverlay(model, drafts, h, busy, transition, drafts::close, {}, {}, {}, {}, {},
                history = !floating, floating = floating)
        }
        if (!floating) node(hasText("Use funds") and hasClickAction()).performClick()
        tap("2", true)
        tap("0", true)
        if (floating) {
            tap("Payment")
            tap("Account")
            tap("₱100.00 yours")
            tap("Supplies")
            tap("Use payment source")
        }
        val p = save("Save expense · ₱20.00", true)
        assertEquals(0L, p.held(bank.id))
        assertEquals(10000L, p.spendable(bank.id))
        assertEquals(Totals(), runBlocking { store.report(day).totals })
    }

    @Test fun useFundsPrefillsManualEntryWithoutADailyBudget() = purchase(false)
    @Test fun widgetPaymentOffersTheFundAndProtectsThePersonalBalance() = purchase(true)
}
