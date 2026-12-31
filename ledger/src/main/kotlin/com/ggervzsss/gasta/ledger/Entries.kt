package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

fun newId(): String = UUID.randomUUID().toString()

/** All changes in one request share a commit and a retry key. Replacements retain the original ID. */
@Serializable
data class Command(
    val generation: String,
    val revision: Long,
    val today: String,
    val add: List<Entry> = emptyList(),
    val replace: List<Entry> = emptyList(),
    val remove: List<String> = emptyList(),
    val reason: String = "",
    val id: String = newId(),
)

@Serializable
data class Entry(
    val action: Action,
    val at: Long,
    val zone: String,
    val id: String = newId(),
    val note: String = "",
    val day: String = budgetDay(Instant.ofEpochMilli(at)).toString(),
    val localTime: String = Instant.ofEpochMilli(at).atZone(ZoneId.of(zone)).toLocalDateTime().toString(),
)

@Serializable
sealed interface Action

enum class AccountType { Cash, Wallet, Bank }

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable @SerialName("open")
data class OpenAccount(
    val name: String, val cents: Long, val kind: AccountType = AccountType.Wallet,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val issuer: String? = null,
) : Action

@Serializable @SerialName("account")
data class UpdateAccount(val account: String, val name: String, val archived: Boolean) : Action

/** A day has exactly one opening. Its base can be zero when funded by a carry. */
@Serializable @SerialName("start")
data class Start(val fresh: Long = 0, val sources: Map<String,Long> = emptyMap()) : Action

@Serializable @SerialName("claim")
data class Claim(val fromDay: String, val destination: String, val cents: Long) : Action

const val CASH = "@cash"

@Serializable @SerialName("move")
data class Move(val sources: Map<String, Long>, val destination: String) : Action

enum class FlowKind { Deposit, Withdrawal, OutsideTransfer, Increase, Decrease, Interest }

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable @SerialName("external")
data class External(val account: String, val cents: Long, val kind: FlowKind,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val contributor: String? = null,
) : Action

@Serializable @SerialName("hold")
data class Hold(val purpose: String, val cents: Long, val preset: String? = null) : Action

@Serializable @SerialName("release")
data class Release(val reserve: String, val cents: Long? = null) : Action

@Serializable @SerialName("refill")
data class Refill(val reserve: String, val cents: Long) : Action

@Serializable
data class PersonAmount(val person: String, val cents: Long, val id: String = newId())

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable @SerialName("buy")
data class Purchase(
    val cents: Long,
    val sources: Map<String,Long> = mapOf(CASH to cents),
    val borrowed: List<PersonAmount> = emptyList(),
    val contributions: List<PersonAmount> = emptyList(),
    val advanced: List<PersonAmount> = emptyList(),
    val category: String? = null,
    val preset: String? = null,
    val reserve: String? = null,
    val reservedCents: Long = 0,
    val supplementConfirmed: Boolean = false,
    val billCycle: String? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val categorySnapshot: Category? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val treated: List<PersonAmount> = emptyList(),
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val noteCredit: Long = 0,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val groupShare: Long? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val treatsReceived: List<PersonAmount> = emptyList(),
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val held: HeldShare? = null,
) : Action {
    // Both kinds are direct payments by someone else. Neither creates a loan or personal spending.
    val paidByOthers get() = contributions + treatsReceived
    val personal get() = groupShare ?: Math.subtractExact(
        Math.addExact(sources.values.total(), borrowed.map { it.cents }.total()),
        Math.addExact(advanced.map { it.cents }.total(), noteCredit),
    )
}

enum class Direction { OwedToMe, IOwe }

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable @SerialName("loan")
data class Loan(val person: String, val cents: Long, val direction: Direction, val account: String? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val terms: LoanTerms? = null,
) : Action

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable @SerialName("repay")
data class Repay(
    val loan: String,
    val principal: Long,
    val interest: Long = 0,
    val account: String? = null,
    val link: String? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val components: Map<String,Long> = emptyMap(),
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val offsets: Map<String, Long> = emptyMap(),
) : Action

@Serializable @SerialName("closeDebt")
data class CloseDebt(val loan: String, val cents: Long, val gift: Boolean) : Action

/** Other allocations identify the original share, never just a display name. */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable @SerialName("refund")
data class Refund(
    val receipt: String,
    val destination: String,
    val cents: Long,
    val mine: Long,
    val others: Map<String,Long> = emptyMap(),
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val held: HeldShare? = null,
) : Action
