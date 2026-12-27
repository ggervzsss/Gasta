package com.ggervzsss.gasta.app.guide

import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.design.BirdAction

internal enum class GuideSpot { Budget, Bird, Dock, Tabs, Add, Calendar, Actions, Organize, Switch, Backup }

internal data class Hint(
    val target: GuideSpot,
    val title: String,
    val text: String,
    val pose: BirdAction = BirdAction.Listen,
)

internal enum class Tour(vararg val hints: Hint) {
    Start(
        Hint(GuideSpot.Budget, "Your day starts here",
            "Set aside what you can spend today. Whatever’s left carries over when you start your next budget.", BirdAction.Greet),
        Hint(GuideSpot.Bird, "Add an expense",
            "Tap the bird for Manual Entry. Swipe to Quick Add for expenses you record often.", BirdAction.LookDown),
        Hint(GuideSpot.Dock, "Two more shortcuts",
            "The wallet opens Accounts. Tap the grid for the app menu, or hold it and slide to a page.", BirdAction.Survey),
    ),
    Entry(Hint(GuideSpot.Tabs, "Two ways to record",
        "Type an amount and choose Payment to split it or change the source. Quick Add uses your saved presets.")),
    Wallet(Hint(GuideSpot.Add, "Add an account",
        "Use the plus for cash, a bank or an e-wallet. Enter its current balance, then tap the card to see activity.", BirdAction.Greet)),
    Account(Hint(GuideSpot.Actions, "Move money",
        "Deposit or withdraw when money comes in or goes out. Use Transfer to move it between your own balances.")),
    Activity(Hint(GuideSpot.Calendar, "Find a day",
        "Choose a date to see that day’s activity. Use the magnifying glass to search across dates.", BirdAction.Survey)),
    Insights(Hint(GuideSpot.Tabs, "See where it went",
        "Start with Summary, then explore Spending, Budget, Cash flow or People. The info button explains the terms.", BirdAction.Survey)),
    Dues(Hint(GuideSpot.Add, "Plan a payment",
        "Add a one-time or recurring bill here. Mark it paid when the money actually leaves your balance.")),
    Debt(Hint(GuideSpot.Add, "Keep track of loans",
        "Add money you borrowed or lent. Open a loan to see installments and record repayments.")),
    Shared(Hint(GuideSpot.Add, "Split a bill",
        "Create a group, then choose who paid and who shared each expense. I’ll keep track of who owes whom.", BirdAction.Chirrup)),
    Notes(Hint(GuideSpot.Add, "Plan in a note",
        "Start with a target. Keep purchases in the note, use real money or link a payment you already recorded.", BirdAction.Greet)),
    Options(Hint(GuideSpot.Organize, "Make Gasta yours",
        "Organize categories and pin frequent expenses here. You can replay my introduction in About Gasta.")),
    Types(Hint(GuideSpot.Add, "Organize expenses",
        "Add a category here. Open an existing one to rename or archive it while keeping your history.")),
    Shortcuts(Hint(GuideSpot.Add, "Save a shortcut",
        "Create a preset for a regular purchase, then pin it to reach it faster in Quick Add.")),
    Alerts(Hint(GuideSpot.Switch, "Choose your reminders",
        "Turn reminders on to choose what to hear about. Save your choices to schedule them on this phone.")),
    Copies(Hint(GuideSpot.Backup, "Keep a copy",
        "Save a portable backup somewhere private. Anyone with the file can read your records.")),
    Reserve(Hint(GuideSpot.Add, "Save room in today’s budget",
        "Reserve money for a purpose. Spend it from Quick Add or release it back to your available budget.")),
}

internal fun tourFor(route: NavKey, editor: Boolean): Tour? = when (route) {
    Home -> if (editor) Tour.Entry else Tour.Start
    Accounts -> Tour.Wallet
    is Statement -> Tour.Account
    History -> if (editor) null else Tour.Activity
    Reports -> Tour.Insights
    Bills -> Tour.Dues
    Loans -> Tour.Debt
    Groups -> Tour.Shared
    Sheets -> Tour.Notes
    Settings -> Tour.Options
    is Presets -> when {
        route.categories -> Tour.Types
        route.edit == null && route.slot == null -> Tour.Shortcuts
        else -> null
    }
    Reminders -> Tour.Alerts
    Recovery -> Tour.Copies
    SetAside -> Tour.Reserve
    else -> null
}
