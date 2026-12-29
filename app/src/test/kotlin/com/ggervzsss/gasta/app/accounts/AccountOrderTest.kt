package com.ggervzsss.gasta.app.accounts

import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountOrderTest {
    @Test fun stableAcrossKindsNewArchivedDuplicateAndMissingAccounts() {
        val position = Position(accounts = mapOf(
            "a" to Account("Savings", AccountType.Bank, 0),
            "old" to Account("Old", AccountType.Cash, 0, archived = true),
            "b" to Account("Wallet", AccountType.Wallet, 0),
            "new" to Account("New", AccountType.Bank, 0),
        ))
        assertEquals(listOf("b", "a", "new", "old"),
            position.inDisplayOrder(listOf("old", "b", "removed", "a", "b")).keys.toList())
        assertEquals(listOf("a", "b", "new", "old"), position.inDisplayOrder(emptyList()).keys.toList())
    }
}
