package com.holoar.spatial.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val HoloCyan = Color(0xFF00E5FF)
val HoloViolet = Color(0xFF7C4DFF)
val HoloEmerald = Color(0xFF00E676)
val HoloAmber = Color(0xFFFFB300)
val HoloDanger = Color(0xFFFF5252)
val HoloGlassBg = Color(0xCC091324)
val HoloGlassBorder = Color(0x5500E5FF)
val HoloPanelBg = Color(0xE00C182D)

private val HoloColorScheme = darkColorScheme(
    primary = HoloCyan,
    onPrimary = Color(0xFF001824),
    secondary = HoloViolet,
    onSecondary = Color.White,
    tertiary = HoloEmerald,
    background = Color(0xFF050A14),
    surface = HoloPanelBg,
    surfaceVariant = Color(0xFF13223D),
    onBackground = Color(0xFFE6F4FA),
    onSurface = Color(0xFFE6F4FA),
    onSurfaceVariant = Color(0xFF9FB7CE),
    error = HoloDanger
)

@Composable
fun HoloArTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HoloColorScheme,
        content = content
    )
}
