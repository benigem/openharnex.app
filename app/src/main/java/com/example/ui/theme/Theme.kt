package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.model.AccentMode
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode

@Immutable
data class OpenHarnexColors(
    val isDark: Boolean,
    val accent: AccentMode,
    val background: Color,
    val backgroundDeep: Color,
    val surface1: Color,
    val surface2: Color,
    val surface3: Color,
    val surfaceGlass: Color,
    val foreground: Color,
    val foregroundSoft: Color,
    val muted: Color,
    val faint: Color,
    val border: Color,
    val borderStrong: Color,
    val primary: Color,
    val primarySoft: Color,
    val primaryForeground: Color,
    val accentCyan: Color,
    val accentFrom: Color,
    val accentTo: Color,
    val codeBg: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val destructive: Color,
    val destructiveSoft: Color,
    val glassEdgeTop: Color,
    val glassEdgeBottom: Color
)

val LocalOpenHarnexColors = staticCompositionLocalOf {
    buildOpenHarnexColors(isDark = true, accent = AccentMode.VIOLET)
}

fun buildOpenHarnexColors(isDark: Boolean, accent: AccentMode): OpenHarnexColors {
    val primary = when {
        isDark && accent == AccentMode.VIOLET -> OpenHarnexPalette.VioletDark
        !isDark && accent == AccentMode.VIOLET -> OpenHarnexPalette.VioletLight
        isDark && accent == AccentMode.EMBER -> OpenHarnexPalette.EmberDark
        else -> OpenHarnexPalette.EmberLight
    }
    val accentFrom = if (accent == AccentMode.VIOLET) OpenHarnexPalette.VioletFrom else OpenHarnexPalette.EmberFrom
    val accentTo = if (accent == AccentMode.VIOLET) OpenHarnexPalette.VioletGlow else OpenHarnexPalette.EmberGlow

    return if (isDark) {
        OpenHarnexColors(
            isDark = true,
            accent = accent,
            background = OpenHarnexPalette.DarkBackground,
            backgroundDeep = OpenHarnexPalette.DarkBackgroundDeep,
            surface1 = OpenHarnexPalette.DarkSurface1,
            surface2 = OpenHarnexPalette.DarkSurface2,
            surface3 = OpenHarnexPalette.DarkSurface3,
            surfaceGlass = OpenHarnexPalette.DarkSurfaceGlass,
            foreground = OpenHarnexPalette.DarkForeground,
            foregroundSoft = OpenHarnexPalette.DarkForegroundSoft,
            muted = OpenHarnexPalette.DarkMuted,
            faint = OpenHarnexPalette.DarkFaint,
            border = OpenHarnexPalette.DarkBorder,
            borderStrong = OpenHarnexPalette.DarkBorderStrong,
            primary = primary,
            primarySoft = primary.copy(alpha = 0.14f),
            primaryForeground = if (accent == AccentMode.EMBER) Color(0xFF1A0902) else OpenHarnexPalette.DarkBackground,
            accentCyan = OpenHarnexPalette.CyanDark,
            accentFrom = accentFrom,
            accentTo = accentTo,
            codeBg = OpenHarnexPalette.DarkCodeBg,
            success = OpenHarnexPalette.SuccessDark,
            successSoft = OpenHarnexPalette.SuccessDark.copy(alpha = 0.13f),
            warning = OpenHarnexPalette.WarningDark,
            warningSoft = OpenHarnexPalette.WarningDark.copy(alpha = 0.13f),
            destructive = OpenHarnexPalette.DestructiveDark,
            destructiveSoft = OpenHarnexPalette.DestructiveDark.copy(alpha = 0.13f),
            glassEdgeTop = Color.White.copy(alpha = 0.22f),
            glassEdgeBottom = Color.White.copy(alpha = 0.06f)
        )
    } else {
        OpenHarnexColors(
            isDark = false,
            accent = accent,
            background = OpenHarnexPalette.LightBackground,
            backgroundDeep = OpenHarnexPalette.LightBackgroundDeep,
            surface1 = OpenHarnexPalette.LightSurface1,
            surface2 = OpenHarnexPalette.LightSurface2,
            surface3 = OpenHarnexPalette.LightSurface3,
            surfaceGlass = OpenHarnexPalette.LightSurfaceGlass,
            foreground = OpenHarnexPalette.LightForeground,
            foregroundSoft = OpenHarnexPalette.LightForegroundSoft,
            muted = OpenHarnexPalette.LightMuted,
            faint = OpenHarnexPalette.LightFaint,
            border = OpenHarnexPalette.LightBorder,
            borderStrong = OpenHarnexPalette.LightBorderStrong,
            primary = primary,
            primarySoft = primary.copy(alpha = 0.10f),
            primaryForeground = Color.White,
            accentCyan = OpenHarnexPalette.CyanLight,
            accentFrom = accentFrom,
            accentTo = accentTo,
            codeBg = OpenHarnexPalette.LightCodeBg,
            success = OpenHarnexPalette.SuccessLight,
            successSoft = OpenHarnexPalette.SuccessLight.copy(alpha = 0.12f),
            warning = OpenHarnexPalette.WarningLight,
            warningSoft = OpenHarnexPalette.WarningLight.copy(alpha = 0.12f),
            destructive = OpenHarnexPalette.DestructiveLight,
            destructiveSoft = OpenHarnexPalette.DestructiveLight.copy(alpha = 0.10f),
            glassEdgeTop = Color.White.copy(alpha = 0.90f),
            glassEdgeBottom = Color(0xFF0B1020).copy(alpha = 0.08f)
        )
    }
}

private val OpenHarnexShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(11.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun OpenHarnexTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentMode: AccentMode = AccentMode.VIOLET,
    language: AppLanguage = AppLanguage.EN,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val tokens = buildOpenHarnexColors(isDark = isDark, accent = accentMode)
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.primaryForeground,
            secondary = tokens.accentCyan,
            onSecondary = OpenHarnexPalette.DarkBackground,
            background = tokens.background,
            onBackground = tokens.foreground,
            surface = tokens.surface1,
            onSurface = tokens.foreground,
            surfaceVariant = tokens.surface2,
            onSurfaceVariant = tokens.muted,
            outline = tokens.border,
            outlineVariant = tokens.borderStrong,
            error = tokens.destructive
        )
    } else {
        lightColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.primaryForeground,
            secondary = tokens.accentCyan,
            onSecondary = Color.White,
            background = tokens.background,
            onBackground = tokens.foreground,
            surface = tokens.surface1,
            onSurface = tokens.foreground,
            surfaceVariant = tokens.surface2,
            onSurfaceVariant = tokens.muted,
            outline = tokens.border,
            outlineVariant = tokens.borderStrong,
            error = tokens.destructive
        )
    }

    val layoutDir = if (language == AppLanguage.FA) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalOpenHarnexColors provides tokens,
        LocalLayoutDirection provides layoutDir
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = openHarnexTypography(language == AppLanguage.FA),
            shapes = OpenHarnexShapes,
            content = content
        )
    }
}
