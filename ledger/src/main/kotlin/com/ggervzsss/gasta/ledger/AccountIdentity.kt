package com.ggervzsss.gasta.ledger

/** The institution is stored independently of the nickname. Art and UI
 * colors remain a presentation decision and never enter the journal. */
enum class Institution(val title: String, val kind: AccountType, val fullName: String? = null) {
    MariBank("MariBank", AccountType.Bank, "MariBank Philippines"),
    GoTyme("GoTyme", AccountType.Bank, "GoTyme Bank"),
    LandBank("LANDBANK", AccountType.Bank, "Land Bank of the Philippines"),
    GCash("GCash", AccountType.Wallet),
    Maya("Maya", AccountType.Wallet),
    BDO("BDO", AccountType.Bank, "BDO Unibank"),
    BPI("BPI", AccountType.Bank, "Bank of the Philippine Islands"),
    CIMB("CIMB Bank", AccountType.Bank, "CIMB Bank Philippines"),
    Metrobank("Metrobank", AccountType.Bank, "Metropolitan Bank and Trust Company"),
    PNB("PNB", AccountType.Bank, "Philippine National Bank"),
    SecurityBank("Security Bank", AccountType.Bank, "Security Bank Corporation"),
    UnionBank("UnionBank", AccountType.Bank, "Union Bank of the Philippines"),
    Cash("Cash wallet", AccountType.Cash);

    companion object {
        private fun normalize(name: String) = name.filter(Char::isLetterOrDigit).lowercase()
        // The original journal reserved only these issuer names. New picker entries
        // must never invalidate a custom issuer or nickname in a saved command.
        private val original = listOf(MariBank, GoTyme, LandBank, GCash, Maya, Cash)
            .associateBy { normalize(it.title) }
        internal fun originalIssuer(name: String) = original[normalize(name)]

        private val names = buildMap {
            for (bank in Institution.entries) {
                put(normalize(bank.title), bank)
                bank.fullName?.let { put(normalize(it), bank) }
            }
            put("cimb", CIMB)
            put("cimbbankph", CIMB)
            put("bancodeoro", BDO)
        }
        fun find(name: String) = names[normalize(name)]
    }
}

val Account.institution: Institution?
    get() = if (kind == AccountType.Cash) Institution.Cash
        else Institution.find(issuer ?: name.substringBefore(" · "))?.takeIf { it.kind == kind }

val Account.nickname: String
    get() = when {
        issuer == null -> name
        name == issuer -> ""
        else -> name.removePrefix("$issuer · ")
    }

fun accountName(kind: AccountType, issuer: String, nickname: String): String =
    composeName(kind, issuer, nickname, Institution::find)

/** Reuse the exact stored issuer when renaming an older custom account. */
fun Account.renamed(nickname: String): String {
    val stored = issuer ?: return nickname.trim()
    checkNickname(Institution.find(stored), Institution.find(nickname))
    return composeName(kind, stored, nickname, Institution::originalIssuer)
}

private fun checkNickname(issuer: Institution?, nickname: Institution?) {
    require(nickname == null || nickname == issuer) { "Use a nickname such as Savings or Payroll." }
}

private fun composeName(
    kind: AccountType, issuer: String, nickname: String,
    lookup: (String) -> Institution?,
): String {
    require(issuer.isNotBlank() && issuer == issuer.trim()) { "Enter an institution." }
    val institution = lookup(issuer)
    require(institution == null || institution.kind == kind && issuer == institution.title) {
        "Choose ${institution?.title} from the institution list."
    }
    require(kind != AccountType.Cash || institution == Institution.Cash) { "Choose a cash wallet." }
    val alias = nickname.trim()
    checkNickname(institution, lookup(alias))
    return when {
        alias.isBlank() || alias.equals(issuer, true) -> issuer
        kind == AccountType.Cash -> alias
        else -> "$issuer · $alias"
    }
}

fun Position.requireDistinctAccount(name: String, except: String? = null) {
    require(accounts.none { (id, account) -> id != except && account.name.equals(name, true) }) {
        "Use a different nickname to distinguish this account."
    }
}

fun Account.removalBlocker(hasActivity: Boolean): String? = when {
    balance != 0L -> "Move the remaining ${money(balance)} before closing this account. Archive it to keep its statement."
    hasActivity -> "This account has recorded activity. Archive it to keep its statement and receipts."
    interest != null -> "Interest settings refer to this account. Archive it to keep its history."
    else -> null
}

internal fun Account.validateIdentity() {
    if (issuer == null) return
    val canonical = composeName(kind, issuer, nickname, Institution::originalIssuer)
    require(name == canonical) {
        "Keep the original institution when changing a nickname."
    }
}

data class StatementLine(val posted: Posted, val delta: Long, val balanceAfter: Long)

/** Input is newest first. Always compute balances before filtering by direction. */
fun statementLines(account: String, balance: Long, rows: List<Posted>): List<StatementLine> {
    var next = balance
    return rows.map { row ->
        val change = row.effect.changes[account] ?: 0L
        val line = StatementLine(row, change, next)
        next = Math.subtractExact(next, change)
        line
    }
}
