package com.ggervzsss.gasta.ledger

import java.math.BigInteger

private const val MAX_LENGTH = 128
private const val MAX_OPERANDS = 32
private val hundred = BigInteger.valueOf(100)

fun Iterable<Long>.total(): Long = fold(0L, Math::addExact)

/** Locale-independent peso display, including the full range of signed report totals. */
fun money(cents: Long): String {
    val digits = cents.toString().removePrefix("-").padStart(3, '0')
    val whole = digits.dropLast(2)
    return buildString {
        if (cents < 0) append('−')
        append('₱')
        whole.forEachIndexed { index, digit ->
            if (index > 0 && (whole.length - index) % 3 == 0) append(',')
            append(digit)
        }
        append('.')
        append(digits.takeLast(2))
    }
}

private val decimal = Regex("""(?:[0-9]+(?:\.[0-9]{1,2})?|\.[0-9]{1,2})""")

/** Parse plain PHP input. Never round typed centavos or silently accept a sign or exponent. */
fun parsePesos(text: String): Long {
    require(text.length <= MAX_LENGTH && decimal.matches(text)) {
        "Enter a peso amount with up to two decimal places."
    }
    val whole = text.substringBefore('.')
    val fraction = text.substringAfter('.', "").padEnd(2, '0')
    return requireNotNull((whole + fraction).toLongOrNull()) { "Amount is too large." }
}

data class Calculation(val cents: Long, val rounded: Boolean)

/** Positive divisor, signed numerator. Expression limits bound the size of intermediates. */
private class Ratio(val n: BigInteger, val d: BigInteger) {
    operator fun plus(other: Ratio) = Ratio(n * other.d + other.n * d, d * other.d)
    operator fun times(other: Ratio) = Ratio(n * other.n, d * other.d)
    operator fun unaryMinus() = Ratio(-n, d)

    operator fun div(operand: Ratio): Ratio {
        require(operand.n.signum() > 0) { "Cannot divide by zero." }
        return Ratio(n * operand.d, d * operand.n)
    }

    fun result(): Calculation {
        require(n.signum() >= 0) { "Amount cannot be negative." }
        val (whole, fraction) = (n * hundred).divideAndRemainder(d)
        val rounded = if (fraction.shiftLeft(1) >= d) whole + BigInteger.ONE else whole
        require(rounded.bitLength() <= 63) { "Amount is too large." }
        return Calculation(rounded.longValueExact(), fraction.signum() != 0)
    }
}

private val operandPattern = Regex(
    """(?:₱\s*)?((?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\.[0-9]{1,2})?|\.[0-9]{1,2})"""
)

/** Evaluate in pesos. Finish multiplications and divisions before adding a term. Round once. */
fun calculate(text: String): Calculation {
    require(text.length <= MAX_LENGTH) { "Calculation is too long." }
    val input = text.trim()
    require(input.isNotEmpty()) { "Enter an amount." }
    var sum = Ratio(BigInteger.ZERO, BigInteger.ONE)
    var term = sum
    var at = 0
    var operator = '+'
    var count = 0
    while (true) {
        require(++count <= MAX_OPERANDS) { "Calculation is too long." }
        while (at < input.length && input[at].isWhitespace()) at++
        val token = requireNotNull(operandPattern.matchAt(input, at)) { "Enter the next amount." }
        val cents = parsePesos(token.groupValues[1].replace(",", ""))
        val operand = Ratio(BigInteger.valueOf(cents), hundred)
        when (operator) {
            '+', '-', '−' -> {
                sum += term
                term = if (operator == '+') operand else -operand
            }
            '×', '*' -> term *= operand
            '÷', '/' -> term /= operand
            else -> throw IllegalArgumentException("Use +, −, × or ÷ between amounts.")
        }
        at = token.range.last + 1
        while (at < input.length && input[at].isWhitespace()) at++
        if (at == input.length) return (sum + term).result()
        operator = input[at++]
    }
}

/** Give spare centavos to the first participants in the recorded order. */
fun splitEqually(cents: Long, count: Int): List<Long> {
    require(cents >= 0 && count > 0) { "Choose a nonnegative amount and at least one person." }
    val base = cents / count
    val extra = cents % count
    return List(count) { if (it < extra) base + 1 else base }
}

/** Largest remainders first. The recorded participant order breaks ties. */
fun proportional(cents: Long, weights: List<Long>): List<Long> {
    require(cents >= 0 && weights.all { it >= 0 }) { "Amounts cannot be negative." }
    val divisor = weights.fold(BigInteger.ZERO) { sum, weight -> sum + BigInteger.valueOf(weight) }
    require(divisor.signum() > 0) { "At least one share must be positive." }

    val amount = BigInteger.valueOf(cents)
    val parts = weights.map { (amount * BigInteger.valueOf(it)).divideAndRemainder(divisor) }
    val shares = parts.mapTo(mutableListOf()) { it[0].longValueExact() }
    val spare = Math.toIntExact(cents - shares.total())
    val byRemainder = parts.indices.sortedByDescending { parts[it][1] }
    repeat(spare) { shares[byRemainder[it]]++ }
    return shares
}
