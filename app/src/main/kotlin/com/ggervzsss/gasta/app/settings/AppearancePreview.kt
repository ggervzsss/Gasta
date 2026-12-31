package com.ggervzsss.gasta.app.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.widget.Kind
import com.ggervzsss.gasta.app.widget.WidgetOptions
import com.ggervzsss.gasta.app.widget.Panel as WidgetPanel

internal enum class Sample(val title: String) {
    Home("Home"), Analytics("Analytics"), Entry("Add expense"), Sheet("Bottom sheet"), Widget("Widget")
}

@Composable
internal fun SampleTheme(dark: Boolean, theme: ThemeOptions, content: @Composable () -> Unit) {
    val prefs = LocalPreferences.current
    CompositionLocalProvider(LocalPreferences provides prefs.copy(theme = theme)) {
        GastaTheme(dark, prefs.systemFont) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
        }
    }
}

@Composable
internal fun PreviewDeck(
    sample: Sample, dark: Boolean, theme: ThemeOptions, full: Boolean, select: (Sample) -> Unit, expand: () -> Unit,
) {
    val items = Sample.entries
    val navigation: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            IconButton({ select(items[(sample.ordinal + items.size - 1) % items.size]) }) {
                Icon(painterResource(R.drawable.ic_chevron), "Previous preview", Modifier.rotate(180f))
            }
            if (full) Text(sample.title, style = MaterialTheme.typography.titleMedium)
            else TextButton(expand) {
                Text(sample.title)
                Icon(painterResource(R.drawable.ic_eye), "Full preview", Modifier.padding(start = 6.dp).size(18.dp))
            }
            IconButton({ select(items[(sample.ordinal + 1) % items.size]) }) {
                Icon(painterResource(R.drawable.ic_chevron), "Next preview")
            }
        }
    }
    if (full) navigation()
    PreviewFrame(sample, dark, theme, full, if (full) null else expand)
    if (!full) navigation()
}

@Composable
internal fun PreviewFrame(
    sample: Sample, dark: Boolean, theme: ThemeOptions, full: Boolean = false, expand: (() -> Unit)? = null,
) {
    SampleTheme(dark, theme) {
        val colors = MaterialTheme.colorScheme
        val shape = MaterialTheme.shapes.large
        val target = if (expand == null) Modifier else Modifier.clickable(role = Role.Button, onClick = expand)
        Column(Modifier.fillMaxWidth().clip(shape).background(colors.surface).border(1.dp, colors.outlineVariant, shape)
            .then(target).semantics { contentDescription = sample.title + " example" }) {
            // Sample amounts never read the ledger or dispatch a transaction.
            Column(Modifier.fillMaxWidth().clearAndSetSemantics {}
                .then(if (sample == Sample.Home) Modifier.homeSky() else Modifier).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (sample) {
                    Sample.Home -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Ga", style = MaterialTheme.typography.headlineMedium)
                            Text("sta", color = if (dark) NightAccent else Day.primary, style = MaterialTheme.typography.headlineMedium)
                            Illustration(if (dark) R.drawable.art_mascot_dark else R.drawable.art_mascot_light, size = 36.dp)
                            Spacer(Modifier.weight(1f))
                            Icon(painterResource(R.drawable.ic_settings), null)
                        }
                        SampleBudget()
                        if (full) {
                            Text("Today", style = MaterialTheme.typography.titleLarge)
                            SampleRows()
                            SampleDock()
                        }
                    }
                    Sample.Analytics -> {
                        BudgetCard {
                            Column(Modifier.padding(14.dp)) {
                                Text("My spending ›", style = MaterialTheme.typography.titleSmall)
                                Text("₱8,250.00", style = MaterialTheme.typography.headlineMedium, color = LocalPalette.current.amount)
                                Text("Dec 1–31, 2026", style = MaterialTheme.typography.bodySmall)
                                Canvas(Modifier.padding(top = 12.dp).fillMaxWidth().height(66.dp)) {
                                    val values = listOf(13,22,6,5,4,2,12,30,14,11,15,5,8,12,3,2,9,45,7,3,64,4,10,25,6,4,3,99,9,4,1)
                                    val step = size.width / values.size
                                    values.forEachIndexed { i, n ->
                                        val h = size.height * n / 100
                                        drawRect(colors.primary, Offset(step * i, size.height - h), Size(step * .65f, h),
                                            alpha = if (n == 99) 1f else .68f)
                                    }
                                }
                            }
                        }
                        if (full) {
                            FlowExample()
                            MoneyTotal("Net cash flow", 40500)
                        }
                    }
                    Sample.Entry -> {
                        Text("Add expense", style = MaterialTheme.typography.titleLarge)
                        Text("Manual Entry", color = colors.primary)
                        BudgetAmount("₱95.00")
                        Text("Food · Lunch")
                        if (full) {
                            Text("Payment · Daily budget")
                            Text("Paid for someone · Optional")
                            Surface(color = LocalPalette.current.button, shape = GastaSize.actionShape) {
                                Text("Save expense", Modifier.fillMaxWidth().padding(14.dp), textAlign = TextAlign.Center, color = Color.White)
                            }
                            listOf("123", "456", "789", ".0⌫").forEach { keys ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    keys.forEach { Text(it.toString(), Modifier.weight(1f)
                                        .background(colors.surfaceContainer, MaterialTheme.shapes.small).padding(10.dp),
                                        textAlign = TextAlign.Center) }
                                }
                            }
                        }
                    }
                    Sample.Sheet -> {
                        Column(Modifier.fillMaxWidth().clip(GastaSize.sheetShape).background(colors.surfaceContainerLowest)
                            .sheetLight(dark, true).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(Modifier.size(34.dp, 4.dp).background(colors.outline, CircleShape))
                            Text("Expense details", Modifier.fillMaxWidth().padding(vertical = 12.dp), style = MaterialTheme.typography.titleLarge)
                            Illustration(R.drawable.art_food)
                            Text("Food")
                            Text("₱95.00", style = MaterialTheme.typography.headlineMedium)
                            if (full) Text("Lunch · Daily cash")
                        }
                    }
                    Sample.Widget -> WidgetSample(theme, dark)
                }
            }
        }
    }
}

@Composable
private fun WidgetSample(theme: ThemeOptions, dark: Boolean) {
    val context = LocalContext.current
    val bitmap = remember(theme, dark, context) {
        WidgetPanel(context, Kind.Budget, WidgetOptions(mode = "Default"), 320, 152, dark, theme).apply {
            text("Available today", inset, 26f, w - 90f, color = muted)
            text("₱1,250.00", inset, 57f, w - 90f, 26f, amountColor)
            art(if (this.dark) R.drawable.widget_bird_4 else R.drawable.widget_bird_0, w - 44, 45f, 70f)
            buttons(listOf(com.ggervzsss.gasta.app.widget.Link.Expense, com.ggervzsss.gasta.app.widget.Link.Accounts))
        }.bitmap.asImageBitmap()
    }
    Image(bitmap, null, Modifier.fillMaxWidth().aspectRatio(320f / 152f).background(Color(0xff6884a1)))
}

@Composable
internal fun SampleBudget() {
    BudgetCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
            Text("Available today ›", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BudgetAmount("₱1,250.00")
        }
        DividerLine()
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("+ Add", "− Decrease", "⇄ Transfer").forEach {
                Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun SampleRows() {
    SampleExpense(R.drawable.art_food, "Lunch", "−₱95.00")
    DividerLine()
    SampleExpense(R.drawable.art_bus, "Transportation", "−₱35.00")
    DividerLine()
    SampleExpense(R.drawable.art_gift, "Gifts & support", "−₱250.00")
}

@Composable
private fun SampleExpense(art: Int, name: String, amount: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Illustration(art, size = 32.dp)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text("Daily cash", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(amount, style = MaterialTheme.typography.titleSmall, color = LocalGastaColors.current.debit)
    }
}

@Composable
internal fun SampleDock() {
    val dark = LocalPalette.current.night
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = GastaSize.dockWidth).fillMaxWidth().height(GastaSize.dockHeight)
            .dockGlass(dark).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_wallet), null)
            DockBird("Expense")
            Icon(painterResource(R.drawable.ic_grid), null)
        }
    }
}
