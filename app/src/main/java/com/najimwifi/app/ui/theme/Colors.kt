package com.najimwifi.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Emerald and petrol palette for financial screens; launcher assets remain independent. */
internal val NajimLightColorScheme = lightColorScheme(
    primary = Color(0xFF0F5C4D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6EFE9),
    onPrimaryContainer = Color(0xFF07332A),
    secondary = Color(0xFF0E4D64),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5ECF4),
    onSecondaryContainer = Color(0xFF062B38),
    tertiary = Color(0xFF3A5A63),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE1ECEF),
    onTertiaryContainer = Color(0xFF1B3138),
    background = Color(0xFFF5F6F4),
    onBackground = Color(0xFF141D1B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141D1B),
    surfaceVariant = Color(0xFFEBEEEC),
    onSurfaceVariant = Color(0xFF556360),
    surfaceContainerLow = Color(0xFFF9FAF9),
    surfaceContainer = Color(0xFFF1F3F2),
    surfaceContainerHigh = Color(0xFFE7ECEA),
    surfaceContainerHighest = Color(0xFFDCE3E0),
    outline = Color(0xFFBFC9C6),
    outlineVariant = Color(0xFFDDE4E2),
    error = Color(0xFFB91C1C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE8E8),
    onErrorContainer = Color(0xFF7F1D1D),
    scrim = Color(0xFF0A1412).copy(alpha = 0.32f)
)

internal val NajimDarkColorScheme = darkColorScheme(
    primary = Color(0xFF4FD1B8),
    onPrimary = Color(0xFF042B23),
    primaryContainer = Color(0xFF12483E),
    onPrimaryContainer = Color(0xFFC7F2E8),
    secondary = Color(0xFF6BBED9),
    onSecondary = Color(0xFF062733),
    secondaryContainer = Color(0xFF144052),
    onSecondaryContainer = Color(0xFFCFEBF5),
    tertiary = Color(0xFF9CB6BD),
    onTertiary = Color(0xFF18292E),
    tertiaryContainer = Color(0xFF263B42),
    onTertiaryContainer = Color(0xFFD6E5E9),
    background = Color(0xFF0D1416),
    onBackground = Color(0xFFEDF2F1),
    surface = Color(0xFF141E21),
    onSurface = Color(0xFFEDF2F1),
    surfaceVariant = Color(0xFF202E32),
    onSurfaceVariant = Color(0xFF95A6A3),
    surfaceContainerLow = Color(0xFF111A1D),
    surfaceContainer = Color(0xFF182327),
    surfaceContainerHigh = Color(0xFF1F2D32),
    surfaceContainerHighest = Color(0xFF27373D),
    outline = Color(0xFF415358),
    outlineVariant = Color(0xFF28373C),
    error = Color(0xFFF87171),
    onError = Color(0xFF4A0A0A),
    errorContainer = Color(0xFF5C1B1B),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color(0xFF000000).copy(alpha = 0.60f)
)

object NajimBrandColors {
    val PrimaryGradientStart = Color(0xFF0F5C4D)
    val PrimaryGradientEnd = Color(0xFF0E4D64)
    val EmeraldAccent = Color(0xFF0F5C4D)
    val PetrolAccent = Color(0xFF0E4D64)
}
