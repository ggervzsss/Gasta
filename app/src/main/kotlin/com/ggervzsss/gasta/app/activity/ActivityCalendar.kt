package com.ggervzsss.gasta.app.activity

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.sheetFinish
import com.ggervzsss.gasta.app.design.Panel
import com.ggervzsss.gasta.app.design.Primary
import com.ggervzsss.gasta.app.history.DateButton
import com.ggervzsss.gasta.app.history.monthTitle
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ActivityCalendar(model: GastaModel, home: Dashboard, initial: String, dismiss: () -> Unit, select: (String) -> Unit) {
    val today = LocalDate.parse(home.today)
    val current = runCatching { LocalDate.parse(initial) }.getOrDefault(today).coerceAtMost(today)
    var showing by rememberSaveable { mutableStateOf(YearMonth.from(current).toString()) }
    val month = YearMonth.parse(showing)
    val first = month.atDay(1)
    val before = first.dayOfWeek.value % 7
    var marked by remember(showing, home.cursor.revision) { mutableStateOf(emptySet<LocalDate>()) }
    LedgerRead(showing, home.cursor.revision) {
        marked = model.store.activityDays(first, month.atEndOfMonth())
    }
    Panel("Choose a day", dismiss) {
        val finish = sheetFinish()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton({ showing = month.minusMonths(1).toString() }, enabled = month.year > 1 || month.monthValue > 1) {
                Icon(painterResource(R.drawable.ic_chevron), "Previous month", Modifier.size(18.dp).rotate(180f))
            }
            Text(first.format(monthTitle), style = MaterialTheme.typography.titleMedium)
            IconButton({ showing = month.plusMonths(1).toString() }, enabled = month < YearMonth.from(today)) {
                Icon(painterResource(R.drawable.ic_chevron), "Next month", Modifier.size(18.dp))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("Sun","Mon","Tue","Wed","Thu","Fri","Sat").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Column {
            repeat((before + month.lengthOfMonth() + 6) / 7) { week ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { column ->
                        val number = 1 + week * 7 + column - before
                        if (number !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f))
                        else {
                            val date = month.atDay(number)
                            DateButton(date, today, current, date in marked, Modifier.weight(1f), false) { finish { select(date.toString()) } }
                        }
                    }
                }
            }
        }
        Text("Dots mark recorded activity. Budget days start at 4 AM in Manila.", style = MaterialTheme.typography.bodySmall)
        Primary("Go to today") { finish { select(home.today) } }
    }
}
