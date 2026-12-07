package com.najimwifi.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.najimwifi.app.R
import com.najimwifi.app.data.settings.AppearanceMode

/**
 * NajimWifi Typography System
 *
 * Typography Hierarchy:
 * - Tajawal: Used for headers, titles, and display text.
 * - Cairo: Used for body text and content.
 */

private val Tajawal = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_extrabold, FontWeight.ExtraBold),
    Font(R.font.tajawal_black, FontWeight.Black)
)

private val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_medium, FontWeight.Medium),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_extrabold, FontWeight.ExtraBold)
)

private fun tajawal(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, letterSpacing: Float = 0f) =
    TextStyle(
        fontFamily = Tajawal,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = letterSpacing.sp
    )

private fun cairo(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, letterSpacing: Float = 0f) =
    TextStyle(
        fontFamily = Cairo,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = letterSpacing.sp
    )

private val NajimTypography = Typography(
    // Display styles - Tajawal Bold/ExtraBold
    displayLarge = tajawal(34, 46, FontWeight.ExtraBold, letterSpacing = 0.2f),
    displayMedium = tajawal(30, 42, FontWeight.ExtraBold, letterSpacing = 0.2f),
    displaySmall = tajawal(26, 38, FontWeight.Bold, letterSpacing = 0.2f),

    // Headline styles - Tajawal Bold (for main screen titles)
    headlineLarge = tajawal(24, 36, FontWeight.Bold, letterSpacing = 0.15f),
    headlineMedium = tajawal(20, 30, FontWeight.Bold, letterSpacing = 0.15f),
    headlineSmall = tajawal(18, 28, FontWeight.Bold, letterSpacing = 0.1f),

    // Title styles - Tajawal Bold/Medium (for section headers)
    titleLarge = tajawal(18, 28, FontWeight.Bold, letterSpacing = 0.1f),
    titleMedium = tajawal(16, 24, FontWeight.Bold, letterSpacing = 0.1f),
    titleSmall = tajawal(14, 22, FontWeight.Medium, letterSpacing = 0.1f),

    // Body styles - Cairo Regular (for content text)
    bodyLarge = cairo(16, 26, FontWeight.Normal, letterSpacing = 0.3f),
    bodyMedium = cairo(14, 22, FontWeight.Normal, letterSpacing = 0.3f),
    bodySmall = cairo(12, 19, FontWeight.Normal, letterSpacing = 0.3f),

    // Label styles - Cairo Medium/SemiBold (for buttons, tags, small text)
    labelLarge = cairo(14, 21, FontWeight.SemiBold, letterSpacing = 0.1f),
    labelMedium = cairo(12, 18, FontWeight.Medium, letterSpacing = 0.1f),
    labelSmall = cairo(10, 16, FontWeight.Medium, letterSpacing = 0.1f)
)

/**
 * Standardized shapes across the app:
 * - Cards: 16dp (medium)
 * - Buttons/TextFields: 12dp (small)
 * - Pills/Chips: fully rounded (CircleShape)
 * - Large containers: 20dp (large)
 */
private val NajimShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),      // Buttons, TextFields
    medium = RoundedCornerShape(16.dp),     // Cards
    large = RoundedCornerShape(20.dp),      // Large containers
    extraLarge = RoundedCornerShape(28.dp)  // Bottom navigation
)

@Composable
fun NajimWifiTheme(appearance: AppearanceMode = AppearanceMode.SYSTEM, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (when (appearance) {
            AppearanceMode.SYSTEM -> isSystemInDarkTheme()
            AppearanceMode.DARK -> true
            AppearanceMode.LIGHT -> false
        }) NajimDarkColorScheme else NajimLightColorScheme,
        typography = NajimTypography,
        shapes = NajimShapes,
        content = content
    )
}