package com.example.ui

import com.example.domain.AccentPalette
import com.example.domain.ThemeMode
import com.example.ui.theme.accentFor
import com.example.ui.theme.contrastRatio
import com.example.ui.theme.paletteFor
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {

    @Test
    fun testAccentContrastRatiosAcrossAllPalettesAndThemes() {
        val accents = AccentPalette.entries
        val modes = listOf(ThemeMode.LIGHT, ThemeMode.DARK)

        for (mode in modes) {
            val isDark = mode != ThemeMode.LIGHT
            for (acc in accents) {
                val palette = paletteFor(mode, acc, systemDark = isDark)
                val accentColor = accentFor(acc, isDark)
                val ratioWithCard = contrastRatio(accentColor, palette.card)

                // Large numerals require >= 3.0 contrast
                assertTrue(
                    "Contrast ratio for $acc in $mode with card background is $ratioWithCard, expected >= 3.0",
                    ratioWithCard >= 3.0,
                )

                if (!isDark) {
                    // Light mode text usage of accent requires >= 4.5 contrast
                    assertTrue(
                        "Light mode contrast ratio for $acc with white card is $ratioWithCard, expected >= 4.5",
                        ratioWithCard >= 4.5,
                    )
                }
            }
        }
    }
}
