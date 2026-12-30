package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun ChargeLine(total: Long, charges: Long) {
    Text("${money(total - charges)} principal + ${money(charges)} interest & fees",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

internal fun distributeColumn(total: Long, fields: List<String?>): List<Long>? {
    var remaining = total
    val values = fields.map { text ->
        if (text == null) null else {
            val value = text.cents() ?: return null
            if (value !in 0..remaining) return null
            remaining -= value
            value
        }
    }
    val count = fields.count { it == null }
    if (count == 0 && remaining != 0L) return null
    val auto = if (count > 0) installmentColumn(remaining, count).iterator() else emptyList<Long>().iterator()
    return values.map { it ?: auto.next() }
}

@Composable
internal fun PlanEditor(
    dates: List<Due>, plan: Installments, close: () -> Unit,
    apply: (List<Long>, List<Long>?, List<Int>) -> Unit,
) {
    val costs = plan.charges
    val amounts = plan.amounts ?: dates.map { it.planned }
    if (costs == null) {
        InstallmentEditor(dates, amounts, plan, close) { values, fixed -> apply(values, null, fixed) }
        return
    }
    val fields = rememberSaveable(saver = stringMapSaver) {
        mutableStateMapOf<String, String>().apply {
            for (number in plan.locked) {
                put("p$number", (amounts[number - 1] - costs[number - 1]).decimal())
                put("c$number", costs[number - 1].decimal())
            }
        }
    }
    var changed by rememberSaveable { mutableStateOf(false) }
    val numbers = 1..dates.size
    val principal = if (changed) distributeColumn(plan.total - costs.total(), numbers.map { fields["p$it"] })
        else amounts.zip(costs) { a, b -> a - b }
    val charges = if (changed) distributeColumn(costs.total(), numbers.map { fields["c$it"] }) else costs
    val valid = principal != null && charges != null && principal.indices.all { principal[it] + charges[it] > 0 }
    Panel("Adjust installments", close) {
        val finish = sheetFinish()
        ProtectSheetChanges(changed && (!valid || charges != costs ||
            numbers.filter { fields.containsKey("p$it") } != plan.locked ||
            principal != amounts.mapIndexed { i, value -> value - costs[i] }))
        MoneyTotal("${dates.size} payments left", plan.total)
        Text("Editing locks that row. Each column shares the rest among unlocked payments.")
        TextButton({ fields.clear(); changed = true }) { Text("Split equally") }
        numbers.forEach { n ->
            val p = fields["p$n"] ?: principal?.get(n - 1)?.decimal().orEmpty()
            val c = fields["c$n"] ?: charges?.get(n - 1)?.decimal().orEmpty()
            val locked = fields.containsKey("p$n")
            fun lock(base: String, charge: String) {
                fields["p$n"] = base
                fields["c$n"] = charge
                changed = true
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dates[n - 1].date.format(fullDate), Modifier.weight(1f))
                TextButton({
                    if (locked) {
                        fields.remove("p$n")
                        fields.remove("c$n")
                        changed = true
                    } else lock(p, c)
                }) { Text(if (locked) "Unlock" else "Lock") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Input("Principal $n", p, { lock(it, c) }, true) }
                Box(Modifier.weight(1f)) { Input("Interest & fees $n", c, { lock(p, it) }, true) }
            }
        }
        Text(if (valid) "Each payment must be positive." else "Check both totals or unlock a payment.",
            style = MaterialTheme.typography.bodySmall, minLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Primary("Apply amounts", valid) {
            val values = requireNotNull(principal).zip(requireNotNull(charges)) { a, b -> a + b }
            val locked = numbers.filter { fields.containsKey("p$it") }
            finish { apply(values, charges, locked) }
        }
    }
}
