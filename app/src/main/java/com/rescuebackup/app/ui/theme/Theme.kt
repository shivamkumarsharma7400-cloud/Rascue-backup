package com.rescuebackup.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object CoderColors {
    val Background = Color(0xFF0A0F14)
    val Surface = Color(0xFF111922)
    val SurfaceElevated = Color(0xFF16212C)
    val Border = Color(0xFF223344)
    val BorderActive = Color(0xFF2EE6A6)
    val TerminalGreen = Color(0xFF2EE6A6)
    val TerminalGreenDim = Color(0xFF163D32)
    val Amber = Color(0xFFFF9F1C)
    val AmberDim = Color(0xFF3A2609)
    val Cyan = Color(0xFF57C7FF)
    val Danger = Color(0xFFFF5E73)
    val DangerDim = Color(0xFF3B151D)
    val TextPrimary = Color(0xFFE9F2F7)
    val TextSecondary = Color(0xFF8FA7B8)
    val TextMuted = Color(0xFF5D7688)
}

private val CoderDarkColorScheme = darkColorScheme(
    primary = CoderColors.TerminalGreen,
    onPrimary = Color(0xFF042018),
    primaryContainer = CoderColors.TerminalGreenDim,
    onPrimaryContainer = CoderColors.TerminalGreen,
    secondary = CoderColors.Amber,
    onSecondary = Color(0xFF1F1100),
    secondaryContainer = CoderColors.AmberDim,
    onSecondaryContainer = Color(0xFFFFD38C),
    tertiary = CoderColors.Cyan,
    onTertiary = Color(0xFF002133),
    background = CoderColors.Background,
    onBackground = CoderColors.TextPrimary,
    surface = CoderColors.Surface,
    onSurface = CoderColors.TextPrimary,
    surfaceVariant = CoderColors.SurfaceElevated,
    onSurfaceVariant = CoderColors.TextSecondary,
    error = CoderColors.Danger,
    onError = Color(0xFF2E050B),
    errorContainer = CoderColors.DangerDim,
    onErrorContainer = Color(0xFFFFC1C9),
    outline = CoderColors.Border
)

private val RescueTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 29.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun RescueBackupTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CoderDarkColorScheme,
        typography = RescueTypography,
        content = content
    )
}
