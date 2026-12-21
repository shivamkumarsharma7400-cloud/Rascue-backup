package com.rescuebackup.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F4C5C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE7EE),
    onPrimaryContainer = Color(0xFF072A33),
    secondary = Color(0xFFE36414),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE0CC),
    onSecondaryContainer = Color(0xFF3E1900),
    tertiary = Color(0xFF1B7A4B),
    onTertiary = Color.White,
    background = Color(0xFFF6F8F9),
    onBackground = Color(0xFF141C1F),
    surface = Color.White,
    onSurface = Color(0xFF141C1F),
    surfaceVariant = Color(0xFFE7EEF0),
    onSurfaceVariant = Color(0xFF3B4A4F),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF410E0B)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CD0E3),
    onPrimary = Color(0xFF003642),
    primaryContainer = Color(0xFF0F4C5C),
    onPrimaryContainer = Color(0xFFCDE7EE),
    secondary = Color(0xFFFFB68B),
    onSecondary = Color(0xFF532200),
    secondaryContainer = Color(0xFF7A3406),
    onSecondaryContainer = Color(0xFFFFE0CC),
    tertiary = Color(0xFF7DD8A4),
    onTertiary = Color(0xFF00391E),
    background = Color(0xFF0F1416),
    onBackground = Color(0xFFE6ECEE),
    surface = Color(0xFF161D20),
    onSurface = Color(0xFFE6ECEE),
    surfaceVariant = Color(0xFF232F34),
    onSurfaceVariant = Color(0xFFC0CDD2),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

private val RescueTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 20.sp
    )
)

@Composable
fun RescueBackupTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = RescueTypography,
        content = content
    )
}
