package com.ggervzsss.gasta.ledger

import java.math.BigInteger
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Persisted actions from earlier releases. Keep the wire names and credit allocations intact. */
@Serializable
data class RateTiers(val first: Long, val threshold: Long, val excess: Long, val withheld: Long) {
    fun validate() {
        require(first in 0..10000 && excess in 0..10000 && withheld in 0..10000 && threshold > 0)
    }
}

@Serializable @SerialName("rates")
data class SetInterest(val account: String, val rates: RateTiers, val enabled: Boolean) : Action

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable @SerialName("interestCredit")
data class InterestCredit(val account: String, val through: String, val actual: Long,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val held: HeldShare? = null,
) : Action

// Exact common denominator for 365 and 366, including two basis-point factors.
private const val yearFactor = 365L * 366L
private val denominator = BigInteger.valueOf(yearFactor * 10000L * 10000L)

@Serializable
data class InterestState(
    val rates: RateTiers,
    val since: String,
    val enabled: Boolean,
    val estimate: Long = 0,
    val fraction: Long = 0,
    val reconciled: String? = null,
) {
    // Only snapshots through V4 checksum the accrued estimate. Never run on live movements.
    internal fun until(date: LocalDate, balance: Long): InterestState {
        var cursor = LocalDate.parse(since)
        require(date >= cursor)
        if (date == cursor) return this
        if (!enabled || balance == 0L) return copy(since = date.toString())
        val weighted = minOf(balance, rates.threshold).toBigInteger() * rates.first.toBigInteger() +
            (balance - rates.threshold).coerceAtLeast(0L).toBigInteger() * rates.excess.toBigInteger()
        val annual = weighted * (10000L - rates.withheld).toBigInteger()
        var numerator = fraction.toBigInteger()
        // Group full Gregorian 400-year cycles to bound work for very distant timestamps.
        while (cursor < date) {
            if (cursor.dayOfYear == 1 && date.year - cursor.year >= 400) {
                val years = ((date.year - cursor.year) / 400) * 400L
                numerator += annual * yearFactor.toBigInteger() * years.toBigInteger()
                cursor = cursor.plusYears(years)
            } else {
                val next = if (cursor.year == date.year) date else LocalDate.of(cursor.year + 1,1,1)
                val days = ChronoUnit.DAYS.between(cursor, next)
                numerator += annual * (days * (yearFactor / cursor.lengthOfYear())).toBigInteger()
                cursor = next
            }
        }
        val whole = numerator.divideAndRemainder(denominator)
        return copy(since = date.toString(), estimate = Math.addExact(estimate, whole[0].longValueExact()),
            fraction = whole[1].longValueExact())
    }
}

internal fun Posting.setInterest(a: SetInterest): Effect {
    a.rates.validate()
    val account = requireNotNull(position.accounts[a.account])
    require(!account.archived)
    val plan = if (legacySnapshot) {
        val date = bankDate(entry.at)
        account.interest?.until(date, account.balance)?.copy(rates = a.rates, enabled = a.enabled)
            ?: InterestState(a.rates, date.toString(), a.enabled)
    } else InterestState(a.rates, "", false, reconciled = account.interest?.reconciled)
    position = position.copy(accounts = position.accounts + (a.account to account.copy(interest = plan)))
    return Effect()
}

internal fun Posting.creditInterest(a: InterestCredit): Effect {
    val account = requireNotNull(position.accounts[a.account])
    val date = bankDate(entry.at)
    val prior = requireNotNull(account.interest)
    val plan = if (legacySnapshot) prior.until(date, account.balance) else prior
    require(!account.archived && a.actual >= 0 && date.minusDays(1).toString() == a.through)
    require(plan.reconciled == null || plan.reconciled < a.through) { "This period was already reconciled." }
    val updated = account.copy(interest = plan.copy(estimate = 0, reconciled = a.through))
    position = position.copy(accounts = position.accounts + (a.account to updated))
    if (a.actual > 0) change(a.account,a.actual)
    val share = a.held ?: return Effect(income = a.actual)
    require(share.account == a.account && share.cents in 1..a.actual)
    require(a.account in position.funds.getValue(share.fund).balances)
    adjustFund(share.fund, a.account, share.cents) { it.copy(received = Math.addExact(it.received, share.cents)) }
    val mine = a.actual - share.cents
    return Effect(income = mine, personalChanges = if (mine == 0L) emptyMap() else mapOf(a.account to mine))
}

/** Drop derived accruals from old Room headers and verified backups. Keep the
 * last reconciliation for duplicate checks. Original actions remain in the journal. */
fun Cursor.withoutEstimates(): Cursor {
    if (position.accounts.values.none { it.interest?.since?.isNotEmpty() == true }) return this
    return copy(position = position.copy(accounts = position.accounts.mapValues { (_, account) ->
        val plan = account.interest ?: return@mapValues account
        account.copy(interest = InterestState(plan.rates, "", false, reconciled = plan.reconciled))
    }))
}
