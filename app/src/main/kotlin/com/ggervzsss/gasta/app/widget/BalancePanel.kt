package com.ggervzsss.gasta.app.widget

import android.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.withTranslation
import androidx.compose.ui.text.intl.LocaleList
import com.ggervzsss.gasta.app.accounts.cardMark
import com.ggervzsss.gasta.app.accounts.drawCard
import com.ggervzsss.gasta.ledger.Account
import com.ggervzsss.gasta.ledger.total
import com.ggervzsss.gasta.ledger.held
import com.ggervzsss.gasta.ledger.spendable

private fun Panel.card(account: Account, left: Float, top: Float, width: Float) {
    val height = width * 200 / 316
    val mark = account.cardMark()?.let { context.getDrawable(it) }?.let {
        BitmapPainter(it.toBitmap(200, 316).asImageBitmap())
    }
    val density = Density(1f)
    val locales = LocaleList(context.resources.configuration.locales.toLanguageTags())
    val text = TextMeasurer(createFontFamilyResolver(context), locales, density, LayoutDirection.Ltr)
    canvas.withTranslation(left, top) {
        clipPath(Path().apply { addRoundRect(0f, 0f, width, height, 6f, 6f, Path.Direction.CW) })
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(this), Size(width, height)) {
            drawCard(account, mark, text)
        }
    }
}

internal suspend fun Panel.balance(data: WidgetData) {
    val selected = options.accounts.distinct().mapNotNull { id ->
        data.position.accounts[id]?.takeUnless { it.archived }?.let { id to it }
    }
    if (selected.isEmpty()) return empty("Choose an account", "Edit widget", Link.Accounts)
    val single = selected.singleOrNull()
    val compact = format == 0
    val show = !compact && options.buttons && single != null
    val end = if (format == 2) h * if (single == null) .32f else .58f else h
    val bottom = if (show) end - 48 else end
    val width = if (compact) minOf(w * .49f, h * .61f) else minOf(w * .31f, bottom * 1.23f)
    val hasHeld = selected.any { data.position.held(it.first) > 0 }
    val name = (if (hasHeld) "Yours · " else "") + (single?.second?.name ?: "Combined · " + selected.size)
    val available = if (compact) w - 2 * inset else w - width - 3 * inset
    val total = selected.map { data.position.spendable(it.first) }.total()
    card(selected.first().second, if (compact) inset else w - inset - width,
        if (compact) h * .09f else (bottom - width * 200 / 316) / 2, width)
    text(name, inset, bottom * if (compact) .6f else .33f, available, 14f, muted)
    text(amount(total), inset, bottom * if (compact) .8f else .65f, available, if (compact) 21f else 25f, amountColor, fit = true)
    target(if (single == null) Link.Accounts else Link.Statement, single?.first, bottom = bottom)
    if (show) buttons(listOf(Link.Deposit, Link.Withdraw, Link.Transfer), single.first, bottom, end)
    if (format != 2) return
    if (single != null) recent(data, single.first, end)
    else {
        val step = (h - end - 6) / selected.size
        selected.forEachIndexed { i, (id, account) ->
            lineRow(end + step * i, step, Link.Accounts.icon, account.name, "", amount(data.position.spendable(id)), accent, Link.Statement, id)
        }
    }
}
