package com.ggervzsss.gasta.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
fun ActivityCalendar(model: GastaModel, home: Dashboard, initial: String, dismiss: () -> Unit, select: (String) -> Unit) {
    val today = LocalDate.parse(home.today)
    var showing by rememberSaveable {
        val selected = runCatching { LocalDate.parse(initial) }.getOrDefault(today)
        mutableStateOf(YearMonth.from(minOf(today,selected)).toString())
    }
    val month = YearMonth.parse(showing)
    val first = month.atDay(1)
    val before = first.dayOfWeek.value - 1
    var report by remember(showing,home.cursor.revision) { mutableStateOf<Report?>(null) }
    LedgerRead(showing,home.cursor.revision) {
        report = model.store.report(Period(first.toString(),month.atEndOfMonth().toString()))
    }
    Panel("Activity calendar",dismiss) {
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ showing = month.minusMonths(1).toString() },enabled = month.year > 1) { Text("Earlier") }
            Text(first.format(DateTimeFormatter.ofPattern("MMM uuuu")))
            TextButton({ showing = month.plusMonths(1).toString() },enabled = month < YearMonth.from(today)) { Text("Later") }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("M","T","W","T","F","S","S").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it) }
            }
        }
        repeat((before+month.lengthOfMonth()+6)/7) { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(7) { column ->
                    val day = 1 + week*7 + column - before
                    if (day !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f))
                    else {
                        val date = month.atDay(day)
                        val info = report?.daily?.get(date)
                        val label = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, uuuu")) +
                            if (info == null) "" else ", activity recorded"
                        val colors = MaterialTheme.colorScheme
                        Surface({ select(date.toString()) }, enabled = date <= today,
                            shape = MaterialTheme.shapes.medium,
                            color = when {
                                date.toString() == initial -> colors.primaryContainer
                                info != null -> colors.secondaryContainer
                                else -> colors.surfaceContainer
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = label }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(day.toString(),color = if (date > today) colors.outline else colors.onSurface)
                            }
                        }
                    }
                }
            }
        }
        Text("Shaded dates have activity. Budget days begin at 4 AM in Manila.")
        TextButton({ select(home.today) }) { Text("Today") }
    }
}
