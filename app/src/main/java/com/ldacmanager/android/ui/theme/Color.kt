package com.ldacmanager.android.ui.theme

import androidx.compose.ui.graphics.Color

internal data class Palette(
    val background: Color, val card: Color, val inset: Color, val selected: Color,
    val ink: Color, val muted: Color, val success: Color
)

internal val Night = Palette(
    Color(0xFF0C0C0D), Color(0xFF171719), Color(0xFF202022), Color(0xFFE2E4E1),
    Color(0xFFF4F4F4), Color(0xFFA8A8AD), Color(0xFF8BD5AA)
)

internal val Day = Palette(
    Color(0xFFF5F5F5), Color(0xFFEAEAEA), Color(0xFFE0E0E0), Color(0xFFCDD4D0),
    Color(0xFF111111), Color(0xFF56565B), Color(0xFF236541)
)
