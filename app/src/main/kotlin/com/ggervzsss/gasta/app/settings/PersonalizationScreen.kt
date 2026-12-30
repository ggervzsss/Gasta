package com.ggervzsss.gasta.app.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.Illustration
import com.ggervzsss.gasta.app.design.Page

internal val Appearance.personalizationSummary: String
    get() = when (val count = listOf(expenseSuggestions, transactionSuggestions, peopleSuggestions, spendingPatterns, spendingEstimates).count { it }) {
        5 -> "Suggestions, patterns and estimates"
        0 -> "Off"
        else -> "$count of 5 features on"
    }

@Composable
internal fun PersonalizationScreen(style: Appearance, back: () -> Unit, update: (Appearance) -> Unit) {
    Page("Personalization", back, gap = 12.dp) {
        SettingsHeading("Entry assistance")
        ToggleRow("Expense suggestions", style.expenseSuggestions,
            "Suggest expense notes, categories and payment accounts.") {
            update(style.copy(expenseSuggestions = it))
        }
        DividerLine()
        ToggleRow("Transaction suggestions", style.transactionSuggestions,
            "Suggest accounts, amounts and descriptions in other forms.") {
            update(style.copy(transactionSuggestions = it))
        }
        DividerLine()
        ToggleRow("People suggestions", style.peopleSuggestions,
            "Show familiar names for loans and shared expenses.") {
            update(style.copy(peopleSuggestions = it))
        }
        SettingsHeading("Analytics")
        ToggleRow("Spending patterns", style.spendingPatterns,
            "Show recurring expenses and changes in weekly and category spending.") {
            update(style.copy(spendingPatterns = it))
        }
        DividerLine()
        ToggleRow("Spending estimates", style.spendingEstimates,
            "Estimate spending for today, this week and this month.") {
            update(style.copy(spendingEstimates = it))
        }
        Spacer(Modifier.height(4.dp))
        DividerLine()
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Illustration(R.drawable.art_personalization_privacy, size = 30.dp)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Privacy", style = MaterialTheme.typography.titleMedium)
                Text("Gasta uses records on this phone. Your financial data stays on your device.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
