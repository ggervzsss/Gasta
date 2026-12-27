package com.ggervzsss.gasta.app.widget

import kotlinx.serialization.Serializable

internal enum class Kind(val title: String, vararg val formats: String) {
    Budget("Daily Budget", "2×2", "4×2", "4×3"),
    Actions("Quick Actions", "2×1", "4×1", "4×2"),
    Presets("Quick Add Presets", "2×2", "4×2", "4×3"),
    Balance("Account Balance", "2×2", "4×2", "4×3"),
    Payments("Upcoming Payments", "2×2", "4×2", "4×4"),
    Analytics("Spending Analytics", "2×2", "4×2", "4×3"),
    Recent("Recent Transactions", "4×2", "4×3", "4×4"),
    Mascot("Mascot", "1×1", "2×2", "4×2");

    fun format(width: Int, height: Int) = when (this) {
        Actions -> if (width < 220) 0 else if (height < 115) 1 else 2
        Mascot -> if (width < 110 || height < 100) 0 else if (width < 220) 1 else 2
        Recent -> if (height < 195) 0 else if (height < 270) 1 else 2
        else -> if (width < 220) 0 else if (height < if (this == Payments) 265 else 195) 1 else 2
    }
}

internal enum class Link(val label: String) {
    Expense("Expense"), Quick("Quick Add"), Transfer("Transfer"), History("History"),
    Accounts("Accounts"), Bills("Payments"), Loans("Loans"), Reports("Analytics"),
    Add("Add budget"), Decrease("Decrease"), Reserve("Set aside"), Groups("Groups"),
    Notes("Money Notes"), Home("Home"), Statement("Statement"), Deposit("Deposit"),
    Withdraw("Withdraw"), Receipt("Receipt"), Presets("Presets")
}

internal val shortcuts = Link.entries.takeWhile { it != Link.Home }

@Serializable
internal data class WidgetOptions(
    val style: String = "Gasta",
    val mode: String = "Automatic",
    val amounts: Boolean = false,
    val bird: Boolean = true,
    val meter: Boolean = true,
    val buttons: Boolean = true,
    val labels: Boolean = true,
    val actions: List<Link> = shortcuts.take(8),
    val followPins: Boolean = true,
    val presets: List<String> = emptyList(),
    val reserves: Boolean = true,
    val accounts: List<String> = emptyList(),
    val includeLoans: Boolean = true,
    val horizon: String = "Next 7 days",
    val metric: String = "Spending",
    val period: String = "This week",
    val chart: String = "Trend",
    val comparison: Boolean = true,
    val filter: String = "All",
    val source: String? = null,
    val subtitle: String = "Source",
    val pose: String = "Follow budget",
    val tap: Link = Link.Home,
    val generation: String? = null,
) {
    fun forLedger(active: String) = if (generation == null || generation == active) this
        else copy(accounts = emptyList(), presets = emptyList(), source = null, amounts = false, subtitle = "Hidden")
}
