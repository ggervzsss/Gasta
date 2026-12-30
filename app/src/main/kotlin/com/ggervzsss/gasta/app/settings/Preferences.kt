package com.ggervzsss.gasta.app.settings

import androidx.datastore.preferences.core.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalTime

enum class TextSize(val scale: Float) { Small(.9f), Default(1f), Large(1.15f), Largest(1.3f) }

enum class Feedback(val label: String) {
    Keypad("Amount keypad"), HoldMenu("Long press"), Reorder("Rearranging items"), Entry("Open or close Add expense"),
    Manual("Manual expenses"), Quick("Quick Add"), Payment("Payment entries"), Budget("Daily budget changes"),
    Transfer("Transfers");

    companion object {
        val interactions = entries.take(4)
        val saves = entries.drop(4)
    }
}

data class Appearance(
    val mode: String = "System", val systemFont: Boolean = false, val budgetMasked: Boolean = false,
    val haptic: Boolean = true, val darkStart: String = "18:00", val darkEnd: String = "06:00",
    val textSize: TextSize = TextSize.Default, val swipe: Boolean = false,
    val expenseSuggestions: Boolean = true,
    val spendingPatterns: Boolean = true, val spendingEstimates: Boolean = true,
    val feedback: Set<Feedback> = Feedback.entries.toSet() - Feedback.Keypad,
    val accountOrder: List<String> = emptyList(),
    val transactionSuggestions: Boolean = expenseSuggestions,
    val peopleSuggestions: Boolean = expenseSuggestions,
) {
    fun darkAt(now: LocalTime): Boolean {
        val from = LocalTime.parse(darkStart)
        val until = LocalTime.parse(darkEnd)
        return if (from > until) now >= from || now < until else now >= from && now < until
    }
    fun allows(kind: Feedback) = haptic && kind in feedback
}

internal fun Command.feedback(): Feedback? {
    val actions = (add + replace).map { it.action }
    if (actions.any { it is Start }) return Feedback.Budget
    if (actions.any { it is Settlement || it is Repay }) return Feedback.Payment
    return when (val action = actions.firstOrNull()) {
        is Claim -> Feedback.Budget
        is Purchase -> when {
            action.billCycle != null -> Feedback.Payment
            action.preset != null || action.reserve != null -> Feedback.Quick
            else -> Feedback.Manual
        }
        is Move -> Feedback.Transfer
        is External -> if (action.kind == FlowKind.Increase || action.kind == FlowKind.Decrease)
            Feedback.Budget else Feedback.Transfer
        is Hold, is Refill, is Release -> Feedback.Budget
        is Loan, is CloseDebt, is Refund -> Feedback.Payment
        else -> null
    }
}

internal object DisplayPreferences {
    // Read with the rest of the display preferences. Only Save order writes this key.
    val orderKey = stringPreferencesKey("accountOrder")
    private val font = booleanPreferencesKey("systemFont")
    internal val budgetMask = booleanPreferencesKey("budgetMask")
    private val mode = stringPreferencesKey("appearance")
    private val haptic = booleanPreferencesKey("haptic")
    private val darkStart = stringPreferencesKey("darkStart")
    private val darkEnd = stringPreferencesKey("darkEnd")
    private val size = stringPreferencesKey("textSize")
    private val swipe = booleanPreferencesKey("swipeTheme")
    private val suggestions = booleanPreferencesKey("expenseSuggestions")
    private val transactions = booleanPreferencesKey("transactionSuggestions")
    private val people = booleanPreferencesKey("peopleSuggestions")
    private val patterns = booleanPreferencesKey("spendingPatterns")
    private val estimates = booleanPreferencesKey("spendingEstimates")
    private val feedback = stringSetPreferencesKey("feedbackActions")

    fun read(p: Preferences) = Appearance(
        p[mode] ?: "System", p[font] ?: false, p[budgetMask] ?: false, p[haptic] ?: true,
        p[darkStart] ?: "18:00", p[darkEnd] ?: "06:00",
        TextSize.entries.find { it.name == p[size] } ?: TextSize.Default, p[swipe] ?: false,
        p[suggestions] ?: true, p[patterns] ?: true, p[estimates] ?: true,
        p[feedback]?.let { saved -> Feedback.entries.filter { it.name in saved }.toSet() } ?: Appearance().feedback,
        p[orderKey]?.let { raw ->
            runCatching { kotlinx.serialization.json.Json.decodeFromString<List<String>>(raw) }.getOrNull()
        }.orEmpty(),
        p[transactions] ?: p[suggestions] ?: true,
        p[people] ?: p[suggestions] ?: true,
    )

    fun write(p: MutablePreferences, value: Appearance) {
        p[font] = value.systemFont
        p[mode] = value.mode
        p[haptic] = value.haptic
        p[darkStart] = value.darkStart
        p[darkEnd] = value.darkEnd
        p[size] = value.textSize.name
        p[swipe] = value.swipe
        p[suggestions] = value.expenseSuggestions
        p[transactions] = value.transactionSuggestions
        p[people] = value.peopleSuggestions
        p[patterns] = value.spendingPatterns
        p[estimates] = value.spendingEstimates
        p[feedback] = value.feedback.map { it.name }.toSet()
    }
}
