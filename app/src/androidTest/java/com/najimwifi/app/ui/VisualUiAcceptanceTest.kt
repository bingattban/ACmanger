package com.najimwifi.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.data.settings.AppearanceMode
import com.najimwifi.app.ui.home.PackageBalanceCard
import com.najimwifi.app.ui.theme.NajimWifiTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VisualUiAcceptanceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun packageCardsKeepDimensionsRtlOrderAndSelectionAcrossModes() {
        val appearance = mutableStateOf(AppearanceMode.LIGHT)
        val selected = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NajimWifiTheme(appearance.value) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PackageBalanceCard(
                            packageName = "فئة 200",
                            displayValue = "1,250",
                            colorArgb = 0xFFEF5350.toInt(),
                            modifier = Modifier.testTag("visual-package-first"),
                            selected = selected.value,
                            onClick = { selected.value = !selected.value }
                        )
                        PackageBalanceCard(
                            packageName = "فئة 500",
                            displayValue = "80",
                            colorArgb = 0xFF29B6F6.toInt(),
                            modifier = Modifier.testTag("visual-package-second")
                        )
                    }
                }
            }
        }

        val first = compose.onNodeWithTag("visual-package-first")
        val second = compose.onNodeWithTag("visual-package-second")
        fun verifyLayout() {
            first.assertIsDisplayed().assertWidthIsEqualTo(90.dp).assertHeightIsEqualTo(115.dp)
            second.assertIsDisplayed().assertWidthIsEqualTo(90.dp).assertHeightIsEqualTo(115.dp)
            assertTrue(
                "First package must be to the right of the second in RTL",
                first.fetchSemanticsNode().boundsInRoot.left > second.fetchSemanticsNode().boundsInRoot.left
            )
            compose.onNodeWithText("1,250").assertIsDisplayed()
        }

        verifyLayout()
        first.performClick()
        compose.onNodeWithText("✓ محددة").assertIsDisplayed()

        compose.runOnIdle { appearance.value = AppearanceMode.DARK }
        verifyLayout()
        compose.onNodeWithText("✓ محددة").assertIsDisplayed()
        first.performClick()
        compose.onNodeWithText("✓ محددة").assertDoesNotExist()

        compose.runOnIdle { appearance.value = AppearanceMode.LIGHT }
        verifyLayout()
    }
}
