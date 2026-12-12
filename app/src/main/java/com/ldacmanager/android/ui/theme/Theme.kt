package com.ldacmanager.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private fun Palette.scheme(dark: Boolean) =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink, onPrimary = background, secondary = ink, onSecondary = background,
        tertiary = success, background = background, onBackground = ink,
        surface = background, onSurface = ink, surfaceTint = ink,
        surfaceContainer = card, surfaceContainerLow = card, surfaceContainerHigh = inset,
        surfaceContainerHighest = inset, surfaceVariant = inset, onSurfaceVariant = muted,
        secondaryContainer = selected, onSecondaryContainer = Day.ink,
        outline = muted, outlineVariant = ink.copy(alpha = 0.13f),
        inverseSurface = ink, inverseOnSurface = background, inversePrimary = background
    )

private val nightScheme = Night.scheme(true)
private val dayScheme = Day.scheme(false)

@Composable
fun LDACManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) nightScheme else dayScheme,
        typography = Typography,
        content = content
    )
}
