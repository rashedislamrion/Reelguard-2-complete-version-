package com.example.ui

import androidx.compose.ui.graphics.Color
import com.example.domain.AccentPalette
import com.example.domain.ThemeMode
import com.example.ui.theme.AmoledBg
import com.example.ui.theme.DarkBg
import com.example.ui.theme.LightBg
import com.example.ui.theme.contrastRatio
import com.example.ui.theme.onPrimaryFor
import com.example.ui.theme.paletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeResolutionTest {

    @Test
    fun testPaletteResolutionForModes() {
        for (accent in AccentPalette.entries) {
            // paletteFor(LIGHT, any accent, systemDark=true).background == white
            val lightPalette = paletteFor(ThemeMode.LIGHT, accent, systemDark = true)
            assertEquals("LIGHT background must be white", LightBg, lightPalette.background)
            assertEquals(Color(0xFFFFFFFF), lightPalette.background)

            // paletteFor(SYSTEM, ..., systemDark=true) is dark
            val systemDarkPalette = paletteFor(ThemeMode.SYSTEM, accent, systemDark = true)
            assertEquals("SYSTEM with systemDark=true must be dark", DarkBg, systemDarkPalette.background)
            assertEquals(Color(0xFF0F0F10), systemDarkPalette.background)

            // paletteFor(SYSTEM, ..., systemDark=false) is light
            val systemLightPalette = paletteFor(ThemeMode.SYSTEM, accent, systemDark = false)
            assertEquals("SYSTEM with systemDark=false must be light", LightBg, systemLightPalette.background)

            // paletteFor(AMOLED).background == black
            val amoledPalette = paletteFor(ThemeMode.AMOLED, accent, systemDark = false)
            assertEquals("AMOLED background must be black", AmoledBg, amoledPalette.background)
            assertEquals(Color(0xFF000000), amoledPalette.background)
        }
    }

    @Test
    fun testOnPrimaryContrastAcrossAllAccents() {
        // for every accent in LIGHT and DARK, contrast(onPrimary, accent) >= 4.5
        for (palette in AccentPalette.entries) {
            for (isDark in listOf(true, false)) {
                val themeMode = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT
                val resolvedPalette = paletteFor(themeMode, palette, systemDark = isDark)
                val accent = resolvedPalette.accent
                val onPrimary = onPrimaryFor(accent)
                val ratio = contrastRatio(onPrimary, accent)
                assertTrue(
                    "Contrast between onPrimary and accent for $palette (isDark=$isDark) must be >= 4.5, was $ratio",
                    ratio >= 4.5,
                )
            }
        }
    }
}
