package com.example.paintracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.paintracker.domain.SeverityBand
import com.example.paintracker.domain.severityBand

// Palette matched to the web version of Pain Tracker.
val Primary = Color(0xFF0B7AA6)
val OnPrimary = Color(0xFFFCFCFC)
val Background = Color(0xFFF1F4F7)
val Foreground = Color(0xFF1E2733)
val CardColor = Color(0xFFFFFFFF)
val Muted = Color(0xFFEDF0F4)
val MutedForeground = Color(0xFF66717F)
val Accent = Color(0xFFDCEEF8)
val AccentForeground = Color(0xFF1F4F66)
val Border = Color(0xFFDCE1E7)

val Mild = Color(0xFF4CB574)
val Moderate = Color(0xFFDDAF3A)
val High = Color(0xFFEA8A3C)
val Severe = Color(0xFFD5453F)

fun severityColor(v: Int): Color = when (severityBand(v)) {
    SeverityBand.Mild -> Mild
    SeverityBand.Moderate -> Moderate
    SeverityBand.High -> High
    SeverityBand.Severe -> Severe
}

private val Colors = lightColorScheme(
    primary = Primary,
    onPrimary = OnPrimary,
    primaryContainer = Accent,
    onPrimaryContainer = AccentForeground,
    secondary = Primary,
    onSecondary = OnPrimary,
    secondaryContainer = Accent,
    onSecondaryContainer = AccentForeground,
    background = Background,
    onBackground = Foreground,
    surface = CardColor,
    onSurface = Foreground,
    surfaceVariant = Muted,
    onSurfaceVariant = MutedForeground,
    surfaceContainer = CardColor,
    surfaceContainerHigh = CardColor,
    surfaceContainerHighest = Muted,
    outline = Border,
    outlineVariant = Border,
    error = Severe,
    onError = OnPrimary,
)

@Composable
fun PainTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
