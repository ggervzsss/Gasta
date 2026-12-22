package com.ggervzsss.gasta.app.entry

import org.junit.Assert.assertEquals
import org.junit.Test

class AmountEditorTest {
    private fun edit(keys: String) = keys.fold(AmountEditor("")) { state, char -> state.press(char) }

    @Test fun useTheLedgerForPrecedenceRoundingAndErrors() {
        assertEquals("85", edit("50+7×5=").text)
        assertEquals("0.67", edit("2÷3=").text)
        assertEquals("10÷0", edit("10÷0=").text)
        assertEquals("50+", edit("50+=").text)
        assertEquals("3", edit("15+−12=").text)
        assertEquals("", edit("125C").text)
    }

    @Test fun editInPlaceWithoutCorruptingFractionalDigits() {
        assertEquals(AmountEditor("850+30", 2), edit("80+30⇤→5"))
        assertEquals(AmountEditor("85+30"), edit("850+30⇤→→→⌫⇥"))
        assertEquals("1.25", edit("1.25←9").text)
        assertEquals("2.10", edit("2.10⇤→.").text)
        assertEquals("35−10", edit("35+10⇤→→−").text)
        assertEquals("0.50", edit(".509").text)
        assertEquals(0, edit("13⇤←⌫").offset)
        assertEquals(128, edit("1".repeat(140)).text.length)
        assertEquals(31, edit("1+".repeat(40)).text.count { it == '+' })
    }
}
