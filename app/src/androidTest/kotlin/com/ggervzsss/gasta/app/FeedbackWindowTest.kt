package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FeedbackWindowTest {
    @get:Rule val ui = createComposeRule()

    @Test fun confirmAndDismissInLightMode() = checkActions(false)
    @Test fun confirmAndDismissInDarkMode() = checkActions(true)

    private fun checkActions(dark: Boolean) {
        val host = FeedbackHost()
        val actions = mutableListOf<SnackbarResult>()
        val message = "Reminder waiting. Return Home."
        ui.setContent {
            GastaTheme(dark, false) {
                Surface {
                    CompositionLocalProvider(LocalFeedbackHost provides host,
                        LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                        Box(Modifier.width(320.dp).height(300.dp), contentAlignment = Alignment.Center) {
                            FeedbackWindow()
                        }
                        LaunchedEffect(host) {
                            actions += host.state.showSnackbar(SaveNotice("Transaction removed") {})
                            actions += host.state.showSnackbar(message, "Dismiss", duration = SnackbarDuration.Indefinite)
                        }
                    }
                }
            }
        }
        val theme = if (dark) "dark" else "light"
        for ((label, text) in listOf("Undo" to "Transaction removed", "Dismiss" to message)) {
            ui.onNodeWithText(text).assertIsDisplayed()
            ui.onRoot().captureFixture("large-$label-$theme")
            ui.onNode(hasText(label) or hasContentDescription(label)).assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        }
        ui.runOnIdle { assertEquals(List(2) { SnackbarResult.ActionPerformed }, actions) }
    }
}
