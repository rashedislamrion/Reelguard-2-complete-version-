package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.domain.AccentPalette
import com.example.domain.ThemeMode

// Light Theme Tokens (Pure White #FFFFFF theme per Phase 2 spec)
val LightBg = Color(0xFFFFFFFF)
val LightCard = Color(0xFFFFFFFF)
val LightBorder = Color(0xFFE6E6E6)
val LightTextPrimary = Color(0xFF111111)
val LightTextSecondary = Color(0xFF6B6B6B)
val LightPrimaryButton = Color(0xFF111111)
val LightPrimaryButtonText = Color(0xFFFFFFFF)

// Status / Indicator Colors
val MintSuccess = Color(0xFF1F9D6B)
val WarningAmber = Color(0xFFE8A317)
val DangerRed = Color(0xFFD92D20)

// Dark Theme Tokens
val DarkBg = Color(0xFF0F0F10)
val DarkCard = Color(0xFF1A1A1C)
val DarkBorder = Color(0xFF2A2A2D)
val DarkTextPrimary = Color(0xFFF1F1F1)
val DarkTextSecondary = Color(0xFF8E8E93)
val DarkPrimaryButton = Color(0xFFFFFFFF)
val DarkPrimaryButtonText = Color(0xFF111111)

val DarkMintSuccess = Color(0xFF22C55E)
val DarkWarningAmber = Color(0xFFF59E0B)
val DarkDangerRed = Color(0xFFEF4444)

// AMOLED Tokens
val AmoledBg = Color(0xFF000000)
val AmoledCard = Color(0xFF121212)
val AmoledBorder = Color(0xFF222222)

// Brand Colors
val BrandFacebook = Color(0xFF1877F2)
val BrandInstagram = Color(0xFFE4405F)
val BrandTikTok = Color(0xFF2EE6A6)
val BrandYouTube = Color(0xFFFF4D4D)

data class ReelPalette(
    val background: Color,
    val card: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentOnDark: Color,
    val mint: Color,
    val warning: Color,
    val danger: Color,
    val buttonFill: Color,
    val buttonText: Color,
)

/**
 * Returns the exact accent Color for the specified AccentPalette in light or dark theme.
 * Light mode variants are darker/more saturated to guarantee WCAG contrast >= 4.5:1.
 */
fun accentFor(palette: AccentPalette, isDark: Boolean): Color {
    return if (isDark) {
        when (palette) {
            AccentPalette.MINT -> Color(0xFF2EE6A6)
            AccentPalette.SKY -> Color(0xFF38BDF8)
            AccentPalette.VIOLET -> Color(0xFFC084FC)
            AccentPalette.AMBER -> Color(0xFFF59E0B)
            AccentPalette.ROSE -> Color(0xFFFB7185)
            AccentPalette.LIME -> Color(0xFFA3E635)
        }
    } else {
        when (palette) {
            AccentPalette.MINT -> Color(0xFF047857)
            AccentPalette.SKY -> Color(0xFF0369A1)
            AccentPalette.VIOLET -> Color(0xFF6D28D9)
            AccentPalette.AMBER -> Color(0xFFB45309)
            AccentPalette.ROSE -> Color(0xFFBE123C)
            AccentPalette.LIME -> Color(0xFF4D7C0F)
        }
    }
}

fun onPrimaryFor(accent: Color): Color {
    return if (contrastRatio(accent, Color.White) >= 4.5) {
        Color.White
    } else {
        Color(0xFF111111)
    }
}

fun blend(top: Color, bottom: Color, alpha: Float): Color {
    val r = top.red * alpha + bottom.red * (1f - alpha)
    val g = top.green * alpha + bottom.green * (1f - alpha)
    val b = top.blue * alpha + bottom.blue * (1f - alpha)
    return Color(r, g, b, 1f)
}

fun paletteFor(
    themeMode: ThemeMode,
    accent: AccentPalette,
    systemDark: Boolean,
): ReelPalette {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
    }
    val isAmoled = themeMode == ThemeMode.AMOLED
    val accentColor = accentFor(accent, isDark)
    val accentDarkColor = accentFor(accent, isDark = true)
    val onPrimaryColor = onPrimaryFor(accentColor)

    return if (isDark) {
        ReelPalette(
            background = if (isAmoled) AmoledBg else DarkBg,
            card = if (isAmoled) AmoledCard else DarkCard,
            cardBorder = if (isAmoled) AmoledBorder else DarkBorder,
            textPrimary = DarkTextPrimary,
            textSecondary = DarkTextSecondary,
            accent = accentColor,
            accentOnDark = accentDarkColor,
            mint = DarkMintSuccess,
            warning = DarkWarningAmber,
            danger = DarkDangerRed,
            buttonFill = accentColor,
            buttonText = onPrimaryColor,
        )
    } else {
        ReelPalette(
            background = LightBg,
            card = LightCard,
            cardBorder = LightBorder,
            textPrimary = LightTextPrimary,
            textSecondary = LightTextSecondary,
            accent = accentColor,
            accentOnDark = accentDarkColor,
            mint = MintSuccess,
            warning = WarningAmber,
            danger = DangerRed,
            buttonFill = accentColor,
            buttonText = onPrimaryColor,
        )
    }
}

fun relativeLuminance(color: Color): Double {
    fun convert(c: Float): Double {
        return if (c <= 0.03928f) {
            c.toDouble() / 12.92
        } else {
            Math.pow((c.toDouble() + 0.055) / 1.055, 2.4)
        }
    }
    val r = convert(color.red)
    val g = convert(color.green)
    val b = convert(color.blue)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

fun contrastRatio(c1: Color, c2: Color): Double {
    val l1 = relativeLuminance(c1)
    val l2 = relativeLuminance(c2)
    val maxL = Math.max(l1, l2)
    val minL = Math.min(l1, l2)
    return (maxL + 0.05) / (minL + 0.05)
}
