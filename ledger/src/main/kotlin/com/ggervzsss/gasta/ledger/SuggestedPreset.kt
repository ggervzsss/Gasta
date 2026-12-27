package com.ggervzsss.gasta.ledger

internal fun Catalog.hasPreset(note: String, cents: Long) = presets.any {
    it.cents == cents && it.note.ifBlank { it.name }.trim().equals(note.trim(), ignoreCase = true)
}

/** A suggested shortcut must never replace a pin or post the expense itself. */
fun Catalog.addSuggestedPreset(expense: RepeatedExpense, name: String): Catalog {
    require(name.isNotBlank()) { "Enter a preset name." }
    require(!hasPreset(expense.note, expense.cents)) { "This expense already has a preset." }
    val category = category(expense.category)
    require(expense.category == null || category?.archived == false) { "This category is no longer available." }
    val preset = Preset(newId(), name.trim(), expense.cents, expense.category, expense.note.trim(),
        category?.icon ?: "receipt")
    val next = pins.indexOf(null)
    return copy(presets = presets + preset, pins = pins.mapIndexed { i, pin -> if (i == next) preset.id else pin })
}
