package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val UsbDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = DeepNavyBg,
    primaryContainer = CyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = AzureBlue,
    onSecondary = TextPrimary,
    secondaryContainer = AzureContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldAccent,
    onTertiary = DeepNavyBg,
    background = DeepNavyBg,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = TextSecondary,
    outline = CardBorderSlate,
    error = CoralAlert,
    onError = TextPrimary,
)

@Composable
fun UsbManagerProTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = UsbDarkColorScheme,
        typography = AppTypography,
        content = content,
    )
}
