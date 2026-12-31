package com.ggervzsss.gasta.app.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    @Test fun dockTintLeavesBothBackgroundsVisibleAndIconsReadable() {
        for ((dark, scheme) in listOf(false to Day, true to Night)) {
            val tint = dockTint(dark)
            assertEquals(.15f, tint.alpha, .002f)
            val plain = tint.compositeOver(scheme.surface)
            contrast(scheme.onSurface, plain, 3f)
            // Model a blurred row where text covers half the sample area.
            val row = scheme.onSurface.copy(alpha = .5f).compositeOver(scheme.surface)
            contrast(scheme.onSurface, tint.compositeOver(row), 3f)
        }
    }

    @Test fun nightAmountsAndActionsRemainLegibleOnCardsAndSheets() {
        for (background in listOf(Night.surface, Night.surfaceContainerLowest, Night.surfaceContainer)) {
            for (text in listOf(Night.primary, Night.onSurfaceVariant, DarkDetails.amount, DarkDetails.debit)) {
                contrast(text, background, 4.5f)
            }
        }
        contrast(Night.onPrimary, Night.primary, 4.5f)
        contrast(Color.White, DarkDetails.button, 4.5f)
    }

    private fun contrast(foreground: Color, background: Color, minimum: Float) {
        val a = foreground.luminance()
        val b = background.luminance()
        val ratio = (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
        assertTrue("$foreground on $background has contrast $ratio", ratio >= minimum)
    }
}
