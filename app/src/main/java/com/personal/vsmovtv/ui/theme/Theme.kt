package com.personal.vsmovtv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF11131B)
val SurfaceDark = Color(0xFF1B1E2B)
val SurfaceElevated = Color(0xFF252A3B)
val AccentGold = Color(0xFFFFD875)
val AccentOrange = Color(0xFFF97316)
val AccentOrangeLight = Color(0xFFFB923C)
val AccentTeal = Color(0xFF2DD4BF)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF9CA3AF)
val FocusBorder = Color(0xFFFFD875)

private val DarkColors = darkColorScheme(
    primary = AccentGold,
    onPrimary = Color(0xFF11131B),
    secondary = AccentOrange,
    background = BgDark,
    surface = SurfaceDark,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary
)

@Composable
fun VSMovTVTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
