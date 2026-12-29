package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun RecurringExpense(expense: RepeatedExpense, home: Dashboard, model: GastaModel) {
    val catalog = home.position.catalog
    val amount = money(expense.cents)
    val slot = catalog.pins.indexOf(null)
    var review by rememberSaveable(home.cursor.generation, home.cursor.revision, expense) { mutableStateOf(false) }
    Heading("Recurring expenses")
    Text(expense.note, style = MaterialTheme.typography.titleSmall)
    val weekly = expense.weekly?.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val frequency = when {
        weekly != null -> "Recorded on ${expense.days} ${weekly}s in the past 8 weeks"
        expense.weekdays -> "Recorded on ${expense.days} weekdays in the past 28 days"
        else -> "Recorded on ${expense.days} of the past ${expense.window} days"
    }
    Caption("$amount · $frequency")
    Rule()
    Heading("Suggestions")
    Caption(if (slot >= 0) "Save this expense to record it in one tap."
        else "Save this expense in your preset library. All Quick Add positions are in use.")
    TextButton({ review = true }, contentPadding = PaddingValues(0.dp)) {
        Text("Create Quick Add preset")
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(GastaSize.inlineIcon))
    }
    if (review) {
        val busy by model.busy.collectAsStateWithLifecycle()
        var name by rememberSaveable { mutableStateOf(expense.note) }
        Panel("Quick Add preset", { review = false }) {
            ProtectSheetChanges(name != expense.note)
            Input("Preset name", name, { name = it })
            Line("Amount", amount)
            Line("Category", catalog.category(expense.category)?.name ?: "General")
            Line("Quick Add", if (slot >= 0) "Position ${slot + 1}" else "Library only")
            Text(expense.note)
            Primary("Save preset", !busy && name.isNotBlank()) {
                val next = catalog.addSuggestedPreset(expense, name)
                model.submit(home.command(add = listOf(model.entry(ChangeCatalog(next))))) { review = false }
            }
        }
    }
}
