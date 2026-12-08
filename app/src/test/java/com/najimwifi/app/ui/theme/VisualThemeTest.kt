package com.najimwifi.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualThemeTest {
    private fun contrast(foreground: Color, background: Color): Float {
        val a = foreground.luminance()
        val b = background.luminance()
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }

    @Test fun pairedTextColorsRemainReadableInBothModes() {
        for (scheme in listOf(NajimLightColorScheme, NajimDarkColorScheme)) {
            val pairs = listOf(
                scheme.onPrimary to scheme.primary,
                scheme.onSecondary to scheme.secondary,
                scheme.onTertiary to scheme.tertiary,
                scheme.onError to scheme.error,
                scheme.onBackground to scheme.background,
                scheme.onSurface to scheme.surface,
                scheme.onSurfaceVariant to scheme.surface,
                scheme.onPrimaryContainer to scheme.primaryContainer,
                scheme.onSecondaryContainer to scheme.secondaryContainer,
                scheme.onTertiaryContainer to scheme.tertiaryContainer,
                scheme.onErrorContainer to scheme.errorContainer
            )
            pairs.forEach { (foreground, background) ->
                assertTrue("Contrast below 4.5:1", contrast(foreground, background) >= 4.5f)
            }
        }
    }

    @Test fun standardTagsUseMatchingContainerForegrounds() {
        for (scheme in listOf(NajimLightColorScheme, NajimDarkColorScheme)) {
            assertEquals(scheme.onPrimaryContainer, tagForeground(scheme, scheme.primary, scheme.primaryContainer))
            assertEquals(scheme.onSecondaryContainer, tagForeground(scheme, scheme.secondary, scheme.secondaryContainer))
            assertEquals(scheme.onTertiaryContainer, tagForeground(scheme, scheme.tertiary, scheme.tertiaryContainer))
            assertEquals(scheme.onErrorContainer, tagForeground(scheme, scheme.error, scheme.errorContainer))
            assertEquals(scheme.primary, tagForeground(scheme, scheme.primary, null))
            assertEquals(Color.Magenta, tagForeground(scheme, Color.Magenta, scheme.primaryContainer))
        }
    }

    @Test fun numericDisplayKeepsWesternDigitsAndExactLongValues() {
        assertEquals("0123456789", westernDigits("٠١٢٣٤۵۶۷۸۹"))
        assertEquals("1,234,567", formatGroupedNumber(1234567L))
        assertEquals("-1,234", formatGroupedNumber(-1234L))
        assertEquals("9,223,372,036,854,775,807", formatGroupedNumber(Long.MAX_VALUE))
        assertEquals("-9,223,372,036,854,775,808", formatGroupedNumber(Long.MIN_VALUE))
    }
}
