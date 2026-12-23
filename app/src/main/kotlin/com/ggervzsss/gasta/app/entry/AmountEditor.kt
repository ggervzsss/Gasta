package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.app.design.decimal
import com.ggervzsss.gasta.ledger.calculate

internal const val ERASE = '⌫'
internal const val OPERATORS = "+−×÷-*/"

/** Draft text is editable at any offset. Equals only replaces the text, never posts. */
internal data class AmountEditor(val text: String, val offset: Int = text.length) {
    init { require(offset in 0..text.length) }

    fun press(key: Char): AmountEditor {
        when (key) {
            'C' -> return AmountEditor("")
            '⇤' -> return copy(offset = 0)
            '⇥' -> return copy(offset = text.length)
            '←' -> return copy(offset = (offset - 1).coerceAtLeast(0))
            '→' -> return copy(offset = (offset + 1).coerceAtMost(text.length))
            '=' -> {
                val value = runCatching { calculate(text) }.getOrNull() ?: return this
                return AmountEditor(value.cents.decimal().removeSuffix(".00"))
            }
        }
        var before = text.take(offset)
        var after = text.drop(offset)
        when (key) {
            ERASE -> before = before.dropLast(1)
            in OPERATORS -> {
                if (before.isEmpty() || before.last() == '.') return this
                if (before.last() in OPERATORS) before = before.dropLast(1)
                if (after.firstOrNull()?.let { it in OPERATORS } == true) after = after.drop(1)
                before += key
            }
            '.' -> before += if (before.isEmpty() || before.last() in OPERATORS) "0." else "."
            in '0'..'9' -> {
                if (before.takeLastWhile { it !in OPERATORS } == "0" && after.firstOrNull()?.isDigit() != true)
                    before = before.dropLast(1)
                before += key
            }
            else -> return this
        }
        val next = before + after
        if (next.length > 128 || next.count { it in OPERATORS } >= 32) return this
        if (next.firstOrNull()?.let { it in OPERATORS } == true) return this
        val terms = next.split(*OPERATORS.toCharArray())
        if (terms.dropLast(1).any { it.isEmpty() } ||
            terms.any { it.count { c -> c == '.' } > 1 || it.substringAfter('.', "").length > 2 }) return this
        return AmountEditor(next, before.length)
    }
}
