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
import androidx.compose.ui.unit.dp

@Immutable
data class StatusColors(
    val ok: Color,
    val okBg: Color,
    val warn: Color,
    val warnBg: Color,
    val bad: Color,
    val badBg: Color
)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(
        ok = StatusOkLight,
        okBg = StatusOkBgLight,
        warn = StatusWarnLight,
        warnBg = StatusWarnBgLight,
        bad = StatusBadLight,
        badBg = StatusBadBgLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = SecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    background = SlateBgLight,
    onBackground = SlateInkLight,
    surface = SlateSurfaceLight,
    onSurface = SlateInkLight,
    surfaceVariant = SlateSurfaceVariantLight,
    onSurfaceVariant = SlateMutedLight,
    outline = SlateOutlineLight,
    outlineVariant = Color(0xFFDDE5EA),
    error = StatusBadLight,
    onError = Color.White,
    errorContainer = StatusBadBgLight,
    onErrorContainer = StatusBadLight
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = OnEmeraldPrimaryDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = SecondaryDark,
    onSecondary = Color(0xFF002739),
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    background = SlateBgDark,
    onBackground = SlateInkDark,
    surface = SlateSurfaceDark,
    onSurface = SlateInkDark,
    surfaceVariant = SlateSurfaceVariantDark,
    onSurfaceVariant = SlateMutedDark,
    outline = SlateOutlineDark,
    outlineVariant = Color(0xFF233544),
    error = StatusBadDark,
    onError = Color(0xFF470B08),
    errorContainer = StatusBadBgDark,
    onErrorContainer = StatusBadDark
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun OkulFotoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        StatusColors(
            ok = StatusOkDark,
            okBg = StatusOkBgDark,
            warn = StatusWarnDark,
            warnBg = StatusWarnBgDark,
            bad = StatusBadDark,
            badBg = StatusBadBgDark
        )
    } else {
        StatusColors(
            ok = StatusOkLight,
            okBg = StatusOkBgLight,
            warn = StatusWarnLight,
            warnBg = StatusWarnBgLight,
            bad = StatusBadLight,
            badBg = StatusBadBgLight
        )
    }

    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

object OkulFotoThemeTokens {
    val status: StatusColors
        @Composable get() = LocalStatusColors.current
}
