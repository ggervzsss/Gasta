package com.ggervzsss.gasta.ledger

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The two membership snapshots keep corrections and replay tied to the same loans. */
@Serializable @SerialName("setLoanGroup")
data class SetLoanGroup(
    val group: String?,
    val previous: List<String>,
    val loans: List<String>,
    val title: String? = null,
) : Action

fun Debt.sameBorrowingAs(other: Debt) =
    direction == other.direction && person.trim().equals(other.person.trim(), ignoreCase = true)

fun Position.loanGroupChange(
    group: String?, members: List<String>, title: String? = loanGroupNames[group],
): SetLoanGroup {
    val previous = if (group == null) emptyList() else debts.filterValues { it.bundle == group }.keys.toList()
    return SetLoanGroup(group, previous, members, title?.trim()?.takeIf { members.size >= 2 && it.isNotEmpty() })
}

/** Submit both entries in one command. A rejected destination must also roll back the removal. */
fun Position.moveLoan(id: String, destination: String?): List<SetLoanGroup> {
    val source = debts.getValue(id).bundle
    require(source != destination)
    return buildList {
        if (source != null) add(loanGroupChange(source, loanComponents(id).keys.toList() - id))
        if (destination != null) {
            val target = debts.filterValues { it.bundle == destination }.keys
            add(loanGroupChange(destination, target.toList() + id))
        }
    }
}

// Replay older create, extend and separate commands with their original membership rules.
internal fun Posting.bundle(a: BundleLoans): Effect {
    val group = a.loans.firstNotNullOfOrNull { position.debts[it]?.bundle }
    val change = position.loanGroupChange(group, if (a.separate) emptyList() else a.loans)
    require(a.loans.size >= 2 && a.loans.distinct().size == a.loans.size)
    if (a.separate) require(change.previous.toSet() == a.loans.toSet())
    else require(a.loans.size > change.previous.size && a.loans.toSet().containsAll(change.previous))
    return setLoanGroup(change)
}

internal fun Posting.setLoanGroup(a: SetLoanGroup): Effect {
    val before = a.previous.toSet()
    val after = a.loans.toSet()
    require(before.size == a.previous.size && after.size == a.loans.size)
    if (a.group == null) require(before.isEmpty() && after.size >= 2)
    else require(before.size >= 2 && before == position.debts.filterValues { it.bundle == a.group }.keys) {
        "The loan group changed. Review its members again."
    }
    require(a.title == null || (after.size >= 2 && a.title.isNotBlank() && a.title == a.title.trim()))
    val changed = (before + after).associateWith { requireNotNull(position.debts[it]) { "Review the selected loans." } }
    val first = changed.values.first()
    require(changed.values.all { it.sameBorrowingAs(first) }) { "Choose the same person and direction." }
    require((after - before).all { id ->
        val loan = changed.getValue(id)
        loan.bundle == null && loan.due > 0
    }) { "Add only open loans that are outside a group." }
    require(after.size >= 2 || before.containsAll(after))
    val group = a.group ?: entry.id
    val members = if (after.size >= 2) after else emptySet()
    members.map { changed.getValue(it).due }.total()
    members.map { changed.getValue(it).principal }.total()
    val names = position.loanGroupNames
    position = position.copy(
        debts = position.debts + changed.mapValues { (id, loan) -> loan.copy(bundle = group.takeIf { id in members }) },
        loanGroupNames = if (a.title == null) names - group else names + (group to a.title),
    )
    return Effect()
}
