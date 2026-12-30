package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal data class Allocation(val amounts: List<Long> = emptyList(), val problem: String? = null)

/** Null means automatic. Keep raw input separate so rebalancing never rewrites the active field. */
internal fun distributeInstallments(total: Long, fields: List<String?>): Allocation {
    val fixed = fields.map { field -> field?.let { it.cents() ?: 0L } }
    val automatic = fixed.count { it == null }
    var left = total
    for ((index, value) in fixed.withIndex()) {
        if (value == null) continue
        if (value <= 0) return Allocation(problem = "Enter at least ₱0.01 for installment ${index + 1}.")
        if (value > left) return Allocation(problem = "Locked amounts exceed the balance. Lower or unlock one.")
        left -= value
    }
    if (left < automatic) return Allocation(problem = "Leave at least ₱0.01 for each unlocked installment.")
    if (automatic == 0 && left > 0) return Allocation(problem = "Unlock an installment to distribute ${money(left)}.")
    val shares = if (automatic == 0) emptyList() else splitEqually(left, automatic)
    val next = shares.iterator()
    return Allocation(fixed.map { it ?: next.next() })
}

@Composable
internal fun InstallmentEditor(
    dates: List<Due>, amounts: List<Long>, plan: Installments, dismiss: () -> Unit,
    apply: (List<Long>, List<Int>) -> Unit,
) {
    val fixed = rememberSaveable(saver = stringMapSaver) {
        mutableStateMapOf<String, String>().apply {
            for (number in plan.locked) put(number.toString(), amounts[number - 1].decimal())
        }
    }
    // Existing unequal schedules and partially paid dates keep their exact values until an edit.
    var redistribute by rememberSaveable { mutableStateOf(false) }
    val fields = dates.indices.map { fixed[(it + 1).toString()] }
    val allocation = if (redistribute) distributeInstallments(plan.total, fields) else Allocation(amounts)
    GastaSheet("Installment amounts", dismiss) {
        val finish = sheetFinish()
        ProtectSheetChanges(allocation.amounts != amounts || fixed.keys.toSet() != plan.locked.map { it.toString() }.toSet() ||
            allocation.problem != null)
        Line("Still outstanding", money(plan.total))
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(dates) { index, due ->
                val number = index + 1
                val key = number.toString()
                val locked = fields[index] != null
                val text = fields[index] ?: allocation.amounts.getOrNull(index)?.decimal().orEmpty()
                GastaField("$number · ${due.date.format(fullDate)} (₱)", text, {
                    fixed[key] = it
                    redistribute = true
                }, decimal = true, trailing = {
                    IconButton(onClick = {
                        if (locked) {
                            fixed.remove(key)
                            redistribute = true
                        } else fixed[key] = text
                    }, enabled = locked || text.isNotEmpty()) {
                        Icon(
                            painterResource(if (locked) R.drawable.ic_locked else R.drawable.ic_unlocked),
                            if (locked) "Unlock installment $number" else "Lock installment $number",
                            Modifier.size(GastaSize.toolbarIcon),
                            tint = if (locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                })
            }
        }
        Text(allocation.problem ?: "Edit to lock. Unlocked amounts split the rest.",
            style = MaterialTheme.typography.bodySmall,
            minLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({
            fixed.clear()
            redistribute = true
        }, Modifier.fillMaxWidth()) { Text("Split equally") }
        Primary("Apply amounts", allocation.problem == null) {
            val locks = fields.mapIndexedNotNull { index, field -> if (field != null) index + 1 else null }
            finish { apply(allocation.amounts, locks) }
        }
    }
}
