package com.ggervzsss.gasta.app.widget

import android.graphics.Paint
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.presets.catalogIcon
import com.ggervzsss.gasta.ledger.Position
import com.ggervzsss.gasta.ledger.setAsideItems

internal val Link.icon get() = when (this) {
    Link.Expense -> R.drawable.art_receipt
    Link.Quick -> R.drawable.art_setting_presets
    Link.Transfer -> R.drawable.art_transfer
    Link.History -> R.drawable.art_menu_history
    Link.Bills -> R.drawable.art_menu_payments
    Link.Loans -> R.drawable.art_menu_loans
    Link.Reports -> R.drawable.art_menu_analytics
    Link.Add -> R.drawable.art_deposit
    Link.Decrease -> R.drawable.art_withdraw
    Link.Reserve -> R.drawable.art_stack
    Link.Groups -> R.drawable.art_menu_groups
    Link.Notes -> R.drawable.art_menu_money_notes
    else -> R.drawable.art_wallet
}

internal fun Panel.actions() {
    val columns = if (format == 0) 2 else 4
    val rows = if (format == 2) 2 else 1
    val height = h / rows
    val width = w / columns
    options.actions.take(columns * rows).forEachIndexed { index, action ->
        val x = width * (index % columns)
        val y = height * (index / columns)
        val labels = options.labels && height >= 52
        val size = minOf(43f, width * .61f, height * if (labels) .48f else .7f)
        art(action.icon, x + width / 2, y + height * if (labels) .39f else .5f, size)
        if (labels) text(action.label, x + width / 2, y + height * .78f, width - 5, 12f,
            align = Paint.Align.CENTER, fit = true)
        target(action, top = y, bottom = y + height, left = x, right = x + width)
    }
}

private data class Tile(val id: String, val label: String, val price: Long, val icon: Int)

internal fun Panel.presets(position: Position) {
    val held = if (options.reserves) position.setAsideItems().filter { it.reserve.cents > 0 } else emptyList()
    val hidden = held.mapNotNull { it.preset?.id }.toSet()
    val tiles = held.map { Tile("reserve-" + it.id, it.name, it.preset?.cents ?: it.reserve.cents, R.drawable.art_stack) } +
        position.widgetPresets(options).filter { it.second.id !in hidden }.map { (key, p) ->
            Tile(key, p.name, p.cents, catalogIcon(p.icon))
        }
    if (tiles.isEmpty()) return empty("Quick Add", "Choose presets", Link.Presets)
    val columns = if (format == 0) 1 else 2
    val width = (w - 16) / columns
    val rows = if (format == 2) 3 else 2
    val height = (h - 44) / rows
    text("Quick Add", inset, 21f, w - 2 * inset, 15f)
    target(Link.Quick, bottom = 40f)
    tiles.take(columns * rows).forEachIndexed { index, item ->
        val x = 8 + width * (index % columns)
        val y = 38 + height * (index / columns)
        val cy = y + height / 2
        pill(x + 2, y + 2, x + width - 2, y + height - 2)
        art(item.icon, x + 23, cy, minOf(30f, height * .68f))
        text(item.label, x + 43, cy - if (options.amounts) 8 else 0, width - 51, 13f)
        if (options.amounts) text(amount(item.price), x + 43, cy + 9, width - 51, 12f, accent, fit = true)
        target(Link.Quick, item.id, y, y + height, x, x + width)
    }
}
