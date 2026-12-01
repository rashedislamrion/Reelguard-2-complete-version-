package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.AccentPalette
import com.example.domain.AppLanguage
import com.example.domain.ThemeMode

@Immutable
data class ReelGuardExtendedColors(
    val accent: Color,
    val mint: Color,
    val warning: Color,
    val danger: Color,
    val sky: Color,
    val cardBorder: Color,
    val isDark: Boolean,
)

val LocalReelGuardColors = staticCompositionLocalOf {
    ReelGuardExtendedColors(
        accent = accentFor(AccentPalette.MINT, isDark = false),
        mint = MintSuccess,
        warning = WarningAmber,
        danger = DangerRed,
        sky = Color(0xFF38BDF8),
        cardBorder = LightBorder,
        isDark = false,
    )
}

private val ReelGuardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ReelGuardTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPalette: AccentPalette = AccentPalette.MINT,
    language: AppLanguage = AppLanguage.BENGALI,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val palette = paletteFor(themeMode, accentPalette, systemDark)
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
    }

    val onPrimaryColor = onPrimaryFor(palette.accent)
    val primaryContainerColor = blend(palette.accent, palette.card, 0.14f)

    val colorScheme: ColorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = onPrimaryColor,
            primaryContainer = primaryContainerColor,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accent,
            onSecondary = onPrimaryColor,
            tertiary = palette.warning,
            onTertiary = Color.Black,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.background,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.card,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainer = palette.card,
            surfaceContainerLow = palette.card,
            surfaceContainerHigh = Color(0xFF242427),
            surfaceContainerHighest = Color(0xFF2E2E32),
            outline = palette.cardBorder,
            outlineVariant = palette.cardBorder,
            error = palette.danger,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = onPrimaryColor,
            primaryContainer = primaryContainerColor,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accent,
            onSecondary = onPrimaryColor,
            tertiary = palette.warning,
            onTertiary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.background,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.card,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainer = palette.card,
            surfaceContainerLow = palette.card,
            surfaceContainerHigh = Color(0xFFEDEDEA),
            surfaceContainerHighest = Color(0xFFE2E2DE),
            outline = palette.cardBorder,
            outlineVariant = palette.cardBorder,
            error = palette.danger,
            onError = Color.White,
        )
    }

    val extended = ReelGuardExtendedColors(
        accent = palette.accent,
        mint = palette.mint,
        warning = palette.warning,
        danger = palette.danger,
        sky = if (useDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
        cardBorder = palette.cardBorder,
        isDark = useDark,
    )

    val useBengaliFont = language == AppLanguage.BENGALI ||
        (language == AppLanguage.AUTO && java.util.Locale.getDefault().language == "bn")

    CompositionLocalProvider(LocalReelGuardColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildReelGuardTypography(useBengaliFont),
            shapes = ReelGuardShapes,
            content = content,
        )
    }
}
