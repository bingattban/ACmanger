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

/** Unified Cairo typography for Arabic text and financial data. */
private val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_medium, FontWeight.Medium),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_extrabold, FontWeight.ExtraBold)
)

private fun cairo(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(
        fontFamily = Cairo,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = 0.sp
    )

fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")

private val NajimTypography = Typography(
    displayLarge = cairo(32, 44, FontWeight.ExtraBold),
    displayMedium = cairo(28, 38, FontWeight.Bold),
    displaySmall = cairo(24, 34, FontWeight.Bold),
    headlineLarge = cairo(22, 32, FontWeight.Bold),
    headlineMedium = cairo(20, 28, FontWeight.Bold),
    headlineSmall = cairo(18, 26, FontWeight.Bold),
    titleLarge = cairo(17, 25, FontWeight.Bold),
    titleMedium = cairo(15, 22, FontWeight.SemiBold),
    titleSmall = cairo(14, 20, FontWeight.SemiBold),
    bodyLarge = cairo(15, 24, FontWeight.Normal),
    bodyMedium = cairo(14, 22, FontWeight.Normal),
    bodySmall = cairo(12, 18, FontWeight.Normal),
    labelLarge = cairo(14, 20, FontWeight.SemiBold),
    labelMedium = cairo(12, 17, FontWeight.Medium),
    labelSmall = cairo(11, 15, FontWeight.Medium)
)

private val NajimShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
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
