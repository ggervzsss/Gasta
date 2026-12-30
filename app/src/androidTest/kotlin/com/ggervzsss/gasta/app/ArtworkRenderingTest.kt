package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.accounts.AccountCard
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.design.Illustration
import com.ggervzsss.gasta.ledger.Account
import com.ggervzsss.gasta.ledger.Institution
import org.junit.Rule
import org.junit.Test

class ArtworkRenderingTest {
    @get:Rule val ui = createComposeRule()

    @Test fun compareCardPrintAndMascotInBothThemes() {
        var dark by mutableStateOf(false)
        ui.setContent {
            GastaTheme(dark, false) {
                Column {
                    for (bank in listOf(Institution.MariBank, Institution.GCash)) {
                        AccountCard(Account(bank.title, bank.kind, 0L, issuer = bank.title), Modifier.width(300.dp))
                    }
                    val art = if (dark) R.drawable.art_mascot_dark else R.drawable.art_mascot_light
                    Illustration(art, size = 36.dp)
                    Illustration(art, size = 120.dp)
                }
            }
        }
        for (night in listOf(false, true)) {
            ui.runOnIdle { dark = night }
            ui.waitForIdle()
            ui.onRoot().captureFixture(if (night) "prints-night" else "prints-day")
        }
    }
}
