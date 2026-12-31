package com.ggervzsss.gasta.ledger

import kotlinx.serialization.Serializable

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
data class Account(
    val name: String, val kind: AccountType, val balance: Long, val archived: Boolean = false,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val interest: InterestState? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val issuer: String? = null,
)

@Serializable
data class Reserve(val purpose: String, val cents: Long, val preset: String?, val released: Boolean = false)

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
data class Debt(
    val origin: String,
    val person: String,
    val principal: Long,
    val direction: Direction,
    val due: Long = principal,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val plan: Installments? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val bundle: String? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val originalPerson: String? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val purpose: String? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val terms: LoanTerms? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val chargesPaid: Long = 0,
)

/** Compact running position. A new budget must settle every earlier unassigned centavo. */
@Serializable
data class Position(
    val accounts: Map<String, Account> = emptyMap(),
    val cashDay: String? = null,
    val cash: Long = 0,
    val reserves: Map<String, Reserve> = emptyMap(),
    val debts: Map<String, Debt> = emptyMap(),
    val pending: Map<String, Long> = emptyMap(),
    val catalog: Catalog = Catalog(),
    val bills: Map<String, Bill> = emptyMap(),
    val groups: Map<String, GroupBook> = emptyMap(),
    val sheets: Map<String, OpenSheet> = emptyMap(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val funds: Map<String, HeldFund> = emptyMap(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val loanGroupNames: Map<String, String> = emptyMap(),
) {
    val reserved get() = reserves.values.map { it.cents }.total()
    val available get() = Math.subtractExact(cash, reserved)
    val holdings get() = listOf(accounts.values.map { it.balance }.total(), cash, pending.values.total()).total()

    fun on(day: String): Position {
        if (cashDay == null || cashDay >= day) return this
        val left = if (cash > 0) pending + (cashDay to cash) else pending
        return copy(cashDay = null, cash = 0, reserves = emptyMap(), pending = left)
    }

    fun balance(source: String) = if (source == CASH) available else accounts.getValue(source).balance
    fun label(source: String) = if (source == CASH) "Daily cash" else accounts[source]?.name ?: "Unknown account"
}

/** Signed movements in tracked balances, with independently typed measures for reports. */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
data class Effect(
    val changes: Map<String, Long> = emptyMap(),
    val spending: Long = 0,
    val refund: Long = 0,
    val loss: Long = 0,
    val transfer: Long = 0,
    val principalPaid: Long = 0,
    val principalReceived: Long = 0,
    val income: Long = 0,
    val opening: Boolean = false,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val financed: Map<String, Long> = emptyMap(),
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val financingFees: Long = 0,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val personalChanges: Map<String, Long>? = null,
) {
    val personal get() = personalChanges ?: changes
    val outflow get() = if (transfer > 0 || opening) 0L else personal.values.filter { it < 0 }.map(Math::negateExact).total()
    val inflow get() = if (opening) 0L else if (transfer > 0) income else personal.values.filter { it > 0 }.total()
}

@Serializable
data class Posted(val entry: Entry, val sequence: Long, val effect: Effect)
