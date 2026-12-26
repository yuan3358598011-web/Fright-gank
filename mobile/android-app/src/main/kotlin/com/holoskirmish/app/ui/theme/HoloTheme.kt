package com.holoskirmish.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object HoloColors {
    val BgCanvas = Color(0xFF0B0F14)
    val SurfaceCard = Color(0xFF141A22)
    val SurfaceElevated = Color(0xFF1C2430)
    val BorderSubtle = Color(0xFF283344)
    val TacticalGreen = Color(0xFF00E676)
    val TacticalCyan = Color(0xFF38BDF8)
    val AlertAmber = Color(0xFFFFB300)
    val DangerCrimson = Color(0xFFFF3B30)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
    val WaveguideGreen = Color(0xFF00FF66)
}

private val DarkTacticalColorScheme = darkColorScheme(
    primary = HoloColors.TacticalGreen,
    onPrimary = HoloColors.BgCanvas,
    primaryContainer = HoloColors.SurfaceElevated,
    onPrimaryContainer = HoloColors.TextPrimary,
    secondary = HoloColors.TacticalCyan,
    onSecondary = HoloColors.BgCanvas,
    secondaryContainer = HoloColors.SurfaceElevated,
    onSecondaryContainer = HoloColors.TextPrimary,
    background = HoloColors.BgCanvas,
    onBackground = HoloColors.TextPrimary,
    surface = HoloColors.SurfaceCard,
    onSurface = HoloColors.TextPrimary,
    surfaceVariant = HoloColors.SurfaceElevated,
    onSurfaceVariant = HoloColors.TextSecondary,
    error = HoloColors.DangerCrimson,
    onError = HoloColors.TextPrimary,
    outline = HoloColors.BorderSubtle
)

@Composable
fun HoloTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkTacticalColorScheme,
        content = content
    )
}
