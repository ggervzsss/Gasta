package com.ggervzsss.gasta.app.accounts

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

// Mobile Savings, Philippine residents. https://www.maribank.ph/help-center/article/10034
// This is a dated, opt-in draft. Never apply it to an account during replay or an upgrade.
private val mariSavings = RateTiers(first = 325, threshold = 100_000_000, excess = 375, withheld = 2000)

internal fun RateTiers.description() = if (first == excess) "${first.decimal()}% on the full balance"
    else "${first.decimal()}% up to ${money(threshold)} · ${excess.decimal()}% on the excess"

@Composable
internal fun RateEditor(rates: RateTiers?, mari: Boolean, enabled: Boolean, save: (RateTiers) -> Unit) {
    val wasTiered = rates != null && rates.first != rates.excess
    // A single rate has no meaningful boundary. Never show its storage placeholder as a bank term.
    val initialLimit = if (wasTiered) rates?.threshold?.decimal().orEmpty() else ""
    val initialExcess = if (wasTiered) rates?.excess?.decimal().orEmpty() else ""
    var tiered by rememberSaveable { mutableStateOf(wasTiered) }
    var first by rememberSaveable { mutableStateOf(rates?.first?.decimal().orEmpty()) }
    var threshold by rememberSaveable { mutableStateOf(initialLimit) }
    var excess by rememberSaveable { mutableStateOf(initialExcess) }
    var withheld by rememberSaveable { mutableStateOf(rates?.withheld?.decimal().orEmpty()) }
    ProtectSheetChanges(tiered != wasTiered || first != rates?.first?.decimal().orEmpty() ||
        threshold != initialLimit || excess != initialExcess ||
        withheld != rates?.withheld?.decimal().orEmpty())

    if (mari) {
        Choice("Fill MariBank rates", "Mobile Savings · Jan 15, 2026 · PH residents\n" +
            mariSavings.description() + " · ${mariSavings.withheld.decimal()}% tax") {
            tiered = true
            first = mariSavings.first.decimal()
            threshold = mariSavings.threshold.decimal()
            excess = mariSavings.excess.decimal()
            withheld = mariSavings.withheld.decimal()
        }
    }
    Text("Check your bank’s latest terms. Estimates won’t change your balance until you confirm a credit.",
        style = MaterialTheme.typography.bodyMedium)
    OptionStrip(listOf("Single rate", "Tiered rates"), if (tiered) 1 else 0) { tiered = it == 1 }
    Input("Annual rate before tax (%)", first, { first = it }, true)
    if (tiered) {
        Input("First rate applies up to (₱)", threshold, { threshold = it }, true)
        Input("Annual rate on excess (%)", excess, { excess = it }, true)
    }
    Input("Withholding tax (%)", withheld, { withheld = it }, true)
    val rate = first.cents() ?: -1
    // Equal rates make the split irrelevant. Keep any saved boundary for a future tiered edit.
    val tier = RateTiers(rate, if (tiered) threshold.cents() ?: -1 else rates?.threshold ?: 1L,
        if (tiered) excess.cents() ?: -1 else rate, withheld.cents() ?: -1)
    val valid = runCatching { tier.validate() }.isSuccess
    val help = when {
        listOf(first, withheld, if (tiered) excess else "").any { it.isNotBlank() && (it.cents() ?: -1L) !in 0L..10000L } ->
            "Enter each percentage from 0 to 100."
        tiered && threshold.isNotBlank() && (threshold.cents() ?: 0) <= 0 -> "Enter a limit above ₱0."
        else -> "Tax is deducted from interest. Enter 0 only if no tax applies."
    }
    Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Primary("Use these rates from today", enabled && valid) { save(tier) }
}
