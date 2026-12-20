package com.railguard.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val OliveNativeColorScheme = lightColorScheme(
    primary = OlivePrimary,
    onPrimary = PureWhiteText,
    primaryContainer = SoftSage,
    onPrimaryContainer = OliveDark,
    secondary = MutedTerracotta,
    onSecondary = PureWhiteText,
    secondaryContainer = TerracottaSoft,
    onSecondaryContainer = OliveInk,
    background = SageCream,
    onBackground = OliveInk,
    surface = CardWhite,
    onSurface = OliveInk,
    surfaceVariant = SoftSage,
    onSurfaceVariant = SageMuted,
    outline = SageBorder,
    outlineVariant = SageBorder,
    error = CriticalInk,
    onError = PureWhiteText,
    errorContainer = CriticalSurface,
    onErrorContainer = CriticalInk
)

@Composable
fun RailGuardTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OliveNativeColorScheme,
        typography = RailGuardTypography,
        content = content
    )
}
