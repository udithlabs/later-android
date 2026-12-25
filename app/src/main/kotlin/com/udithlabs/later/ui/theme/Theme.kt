package com.udithlabs.later.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

val LocalLaterPalette = staticCompositionLocalOf { DayLaterPalette }

private val LaterLightColorScheme = lightColorScheme(
    primary = DayLaterPalette.accent,
    onPrimary = DayLaterPalette.accentInk,
    primaryContainer = DayLaterPalette.accentSoft,
    onPrimaryContainer = DayLaterPalette.ink,
    secondary = DayLaterPalette.warm,
    onSecondary = DayLaterPalette.ink,
    background = DayLaterPalette.bg,
    onBackground = DayLaterPalette.ink,
    surface = DayLaterPalette.surface,
    onSurface = DayLaterPalette.ink,
    surfaceVariant = DayLaterPalette.recess,
    onSurfaceVariant = DayLaterPalette.inkMuted,
    outline = DayLaterPalette.hairlineStrong,
    outlineVariant = DayLaterPalette.hairline,
)

private val LaterDarkColorScheme = darkColorScheme(
    primary = NightLaterPalette.accent,
    onPrimary = NightLaterPalette.accentInk,
    primaryContainer = NightLaterPalette.accentSoft,
    onPrimaryContainer = NightLaterPalette.ink,
    secondary = NightLaterPalette.warm,
    onSecondary = NightLaterPalette.accentInk,
    background = NightLaterPalette.bg,
    onBackground = NightLaterPalette.ink,
    surface = NightLaterPalette.surface,
    onSurface = NightLaterPalette.ink,
    surfaceVariant = NightLaterPalette.recess,
    onSurfaceVariant = NightLaterPalette.inkMuted,
    outline = NightLaterPalette.hairlineStrong,
    outlineVariant = NightLaterPalette.hairline,
)

@Composable
fun LaterTheme(
    isNight: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = if (isNight) NightLaterPalette else DayLaterPalette
    val colorScheme = if (isNight) LaterDarkColorScheme else LaterLightColorScheme

    CompositionLocalProvider(LocalLaterPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LaterTypography,
            content = content,
        )
    }
}
