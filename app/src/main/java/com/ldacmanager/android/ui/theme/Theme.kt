package com.ldacmanager.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import android.view.WindowInsetsController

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

internal fun Color.contrastWith(other: Color): Float {
    val a = luminance()
    val b = other.luminance()
    return (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
}

private fun ColorScheme.selectionInk(): Color {
    val paired = maxOf(onSecondaryContainer, onSurface, compareBy { it.contrastWith(secondaryContainer) })
    if (paired.contrastWith(secondaryContainer) >= 7f) return paired
    return maxOf(paired, Color.Black, Color.White, compareBy { it.contrastWith(secondaryContainer) })
}

internal fun resolveScheme(
    dark: Boolean, dynamic: Boolean, pureBlack: Boolean,
    system: () -> ColorScheme
): ColorScheme {
    val mono = if (dark) nightScheme else dayScheme
    val palette = if (dynamic) runCatching { system() }.getOrNull() else null
    // Reserve tertiary for positive status, even with wallpaper-derived accents.
    val scheme = palette?.copy(tertiary = mono.tertiary, onSecondaryContainer = palette.selectionInk()) ?: mono
    return if (dark && pureBlack) scheme.copy(background = Color.Black, surface = Color.Black) else scheme
}

@Composable
fun LDACManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamic: Boolean = false,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colors = remember(context, darkTheme, dynamic, pureBlack) {
        resolveScheme(darkTheme, dynamic, pureBlack) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
    }
    val view = LocalView.current
    SideEffect {
        val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        view.windowInsetsController?.setSystemBarsAppearance(if (darkTheme) 0 else bars, bars)
    }
    MaterialTheme(colorScheme = colors, typography = Typography, content = content)
}
