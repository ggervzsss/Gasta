package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.activity.ActivityRow
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ActivityRowTest {
    @get:Rule val ui = createComposeRule()

    @Test fun longNotesStayBelowTheCategoryWithoutGrowingTheRow() {
        val position = Position()
        val longNote = "Jeep to the station and then the bus to the market for the weekly shopping trip"
        fun purchase(category: String?, note: String) = Posted(
            Entry(Purchase(4500, category = category), 0, "Asia/Manila", note = note),
            0, Effect(changes = mapOf(CASH to -4500L)),
        )
        val fare = purchase("transport", longNote)
        var opened: Posted? = null
        ui.setContent {
            GastaTheme(false, false) {
                Surface {
                    Column(Modifier.widthIn(max = 320.dp)) {
                        for (row in listOf(fare, purchase("food", "Lunch"), purchase(null, ""))) {
                            ActivityRow(row, position) { opened = row }
                        }
                    }
                }
            }
        }
        fun bounds(label: String, unmerged: Boolean = false) =
            ui.onNodeWithText(label, useUnmergedTree = unmerged).fetchSemanticsNode().boundsInRoot
        assertEquals(bounds("Food").height, bounds("Transportation").height, 0f)
        assertEquals(bounds("General").height, bounds("Transportation").height, 0f)
        assertTrue(bounds("Transportation", true).bottom <= bounds(longNote, true).top)
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(longNote, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        assertEquals(1, layouts.single().lineCount)
        assertTrue(layouts.single().hasVisualOverflow)
        ui.onRoot().captureFixture("compact-rows")
        ui.onNodeWithText(longNote).performClick()
        ui.runOnIdle { assertEquals(fare, opened) }
    }
}
