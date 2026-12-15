package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

internal val AtomStrikeColorScheme =
    darkColorScheme(
        primary = OrdnanceAmber,
        onPrimary = ObsidianBackdrop,
        primaryContainer = WarheadOrange,
        onPrimaryContainer = ObsidianBackdrop,
        secondary = AegisCyan,
        onSecondary = ObsidianBackdrop,
        secondaryContainer = CarbonElevated,
        onSecondaryContainer = AegisCyan,
        tertiary = SupplyEmerald,
        onTertiary = ObsidianBackdrop,
        error = SignalCrimson,
        onError = ObsidianBackdrop,
        background = ObsidianBackdrop,
        onBackground = HudTextPrimary,
        surface = CarbonSurface,
        onSurface = HudTextPrimary,
        surfaceVariant = CarbonElevated,
        onSurfaceVariant = HudTextSecondary,
        outline = CarbonBorder,
    )

@Composable
fun AtomStrikeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AtomStrikeColorScheme,
        typography = AtomStrikeTypography,
        content = content,
    )
}
