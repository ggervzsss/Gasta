package com.ggervzsss.gasta.app

import android.app.UiAutomation
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.home.HomeScreen
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

/** Exercise the Android accessibility bridge as well as Compose semantics.
 * Only read or act on the foreground window belonging to the disposable fixture. */
class AndroidAccessibilityTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = requireFixtureDevice()
    }

    @get:Rule val ui = createComposeRule()

    @Test fun amountsDisappearFromSpokenLabelsAndMenuWorksWithoutDragging() {
        val test = InstrumentationRegistry.getInstrumentation()
        val automation = checkNotNull(test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES))
        val day = "2027-01-01"
        val position = Position(cashDay = day, cash = 12345L)
        val home = Dashboard(Cursor(newId(), position = position), day, emptyList())
        ui.setContent {
            var masked by remember { mutableStateOf(false) }
            var menu by remember { mutableStateOf(false) }
            GastaTheme(false, false) {
                HomeScreen(home, masked, { masked = !masked }, onSettings = {}, budgetForm = {}, onAccounts = {},
                    onAdd = {}, onDecrease = {}, onTransfer = {},
                    onHistory = {}, onReceipt = {}, onBudget = {}, onEntry = {},
                    onMenu = { menu = true }, menuOpen = menu, onDismissMenu = { menu = false })
            }
        }
        // Android can expose the icon label and its button on different nodes.
        // Follow only the containing control, never a sibling with a different action.
        data class Node(val info: AccessibilityNodeInfo, val button: AccessibilityNodeInfo?) {
            val labels = with(info) { listOfNotNull(text, contentDescription, stateDescription, hintText) }
        }
        fun nodes(): List<Node> {
            val root = automation.rootInActiveWindow ?: return emptyList()
            if (root.packageName != test.targetContext.packageName) return emptyList()
            val found = mutableListOf<Node>()
            fun visit(node: AccessibilityNodeInfo, parent: AccessibilityNodeInfo?) {
                val button = if (node.isClickable) node else parent
                found.add(Node(node, button))
                repeat(node.childCount) { i -> node.getChild(i)?.let { visit(it, button) } }
            }
            visit(root, null)
            return found
        }
        fun await(label: String, clickable: Boolean = false): AccessibilityNodeInfo {
            var match: AccessibilityNodeInfo? = null
            runCatching {
                ui.waitUntil(15000) {
                    match = nodes().firstNotNullOfOrNull { n ->
                        if (!n.info.isVisibleToUser || n.labels.none { label in it }) null
                        else if (clickable) n.button?.takeIf { it.isVisibleToUser && it.isEnabled }
                        else n.info
                    }
                    match != null
                }
            }.getOrElse { failure ->
                val visible = nodes().filter { it.info.isVisibleToUser }
                val actions = visible.filter { it.button != null }.flatMap { it.labels }
                throw AssertionError("Missing $label in ${visible.size} visible nodes. Actions $actions", failure)
            }
            return checkNotNull(match)
        }
        val spoken = InstrumentationRegistry.getArguments().getString("talkback") == "enabled"
        val manager = test.targetContext.getSystemService(AccessibilityManager::class.java)
        if (spoken) {
            // A device operator enables and restores the service outside this test.
            // Do not request or change any Android settings from the app.
            ui.waitUntil(60000) { manager.isTouchExplorationEnabled && nodes().isNotEmpty() }
        }
        fun click(label: String) {
            val control = await(label, true)
            if (spoken) {
                assertTrue(manager.isTouchExplorationEnabled)
                if (!control.isAccessibilityFocused) {
                    assertTrue(control.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS))
                }
                ui.waitUntil(5000) {
                    nodes().any { it.button?.isAccessibilityFocused == true && it.labels.any { text -> label in text } }
                }
            }
            assertTrue(control.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            ui.waitForIdle()
        }
        await("₱123.45")
        for (label in listOf("Settings", "Accounts", "Manual Expense", "App Menu", "Budget Options")) {
            await(label, true)
        }
        click("Hide budget amounts")
        await("Show budget amounts")
        val masked = nodes()
        assertTrue(masked.isNotEmpty())
        assertFalse(masked.any { node -> node.labels.any { "₱" in it || "123.45" in it } })
        click("App Menu")
        for (label in listOf("History", "Analytics", "Loans", "Payments", "Groups", "Money Notes")) await(label)
        click("Close App Menu")
        click("Show budget amounts")
        await("₱123.45")
    }
}
